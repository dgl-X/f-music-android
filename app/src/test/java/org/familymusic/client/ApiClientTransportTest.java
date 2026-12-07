package org.familymusic.client;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.TimeUnit;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class ApiClientTransportTest {
    private final Queue executor = new Queue();
    private final List<FakeConnection> opened = new ArrayList<>();
    private SharedPreferences prefs;
    private ApiClient api;
    private Runnable responseHook = () -> {};
    private int status = 200;
    private String responseCookie;
    private String responseBody = "{}";

    @Before public void setup() {
        Context context = RuntimeEnvironment.getApplication();
        prefs = context.getSharedPreferences("session", Context.MODE_PRIVATE);
        prefs.edit().clear().putString("server_origin", "https://music.example.com")
                .putString("cookie", "music_session=first").commit();
        api = new ApiClient(context, executor, url -> {
            FakeConnection connection = new FakeConnection(url, status, responseCookie, responseHook, responseBody);
            opened.add(connection);
            return connection;
        });
    }

    @Test public void queuedRequestDoesNotMoveToNewServer() throws Exception {
        Result result = new Result(); api.get("/library", result);
        api.setOrigin("https://other.example.com"); executor.runNext();
        assertTrue(opened.isEmpty()); assertEquals(0, result.status); assertEquals(1, result.calls);
    }

    @Test public void queuedMutationDoesNotUseNewAccount() {
        Result result = new Result(); api.post("/favorites", new JSONObject(), result);
        prefs.edit().putString("cookie", "music_session=second").commit(); executor.runNext();
        assertTrue(opened.isEmpty()); assertEquals(0, result.status);
    }

    @Test public void returningToSameOriginDoesNotReviveOldRequests() throws Exception {
        Result result = new Result(); api.get("/library", result);
        api.setOrigin("https://other.example.com"); api.setOrigin("https://music.example.com");
        prefs.edit().putString("cookie", "music_session=first").commit(); executor.runNext();
        assertTrue(opened.isEmpty()); assertEquals(0, result.status);
    }

    @Test public void logoutFromAnotherClientInvalidatesPendingLogin() {
        ApiClient another = new ApiClient(RuntimeEnvironment.getApplication(), new Queue(), url -> {
            throw new AssertionError("No network expected");
        });
        responseCookie = "music_session=late"; responseHook = another::clearSession;
        Result result = new Result(); api.post("/login", new JSONObject(), result); executor.runNext();
        assertEquals("", another.cookie()); assertFalse(result.success); assertEquals(0, result.status);
        another.close();
    }

    @Test public void logoutInvalidatesEvenAnEmptySessionSnapshot() {
        api.clearSession(); Result result = new Result(); api.get("/me", result);
        api.clearSession(); executor.runNext();
        assertTrue(opened.isEmpty()); assertEquals(0, result.status);
    }

    @Test public void lateLoginCannotRestoreSessionAfterLogout() {
        responseCookie = "music_session=late"; responseHook = () -> api.clearSession();
        Result result = new Result(); api.post("/login", new JSONObject(), result); executor.runNext();
        assertEquals("", api.cookie()); assertEquals(0, result.status); assertEquals(1, result.calls);
    }

    @Test public void newerLoginWinsEvenIfOlderResponseArrivesLast() {
        responseCookie = "music_session=older";
        Result newer = new Result();
        responseHook = () -> {
            responseHook = () -> {}; responseCookie = "music_session=newer";
            api.post("/login", new JSONObject(), newer); executor.runNext();
        };
        Result older = new Result(); api.post("/login", new JSONObject(), older); executor.runNext();
        assertEquals("music_session=newer", api.cookie()); assertTrue(newer.success);
        assertFalse(older.success); assertEquals(0, older.status);
    }

    @Test public void successfulLoginStoresCookieOnlyAfterValidJson() {
        responseCookie = "music_session=accepted";
        Result result = new Result(); api.post("/login", new JSONObject(), result); executor.runNext();
        assertTrue(result.success); assertEquals("music_session=accepted", api.cookie());
        assertFalse(opened.get(0).getInstanceFollowRedirects()); assertTrue(opened.get(0).disconnected);
    }

    @Test public void loginDoesNotSendOldCookieAndRequiresNewSession() {
        Result result = new Result();
        api.post("/login", new JSONObject(), result);
        executor.runNext();
        assertNull(opened.get(0).getRequestProperty("Cookie"));
        assertFalse(result.success);
        assertEquals(1, result.calls);
    }

    @Test public void rejectedLoginCannotInstallResponseCookie() {
        status = 401; responseCookie = "music_session=rejected";
        Result result = new Result(); api.post("/login", new JSONObject(), result); executor.runNext();
        assertEquals(401, result.status); assertEquals("music_session=first", api.cookie());
    }

    @Test public void malformedLoginResponseCannotInstallCookie() {
        responseCookie = "music_session=invalid"; responseBody = "not json";
        Result result = new Result(); api.post("/login", new JSONObject(), result); executor.runNext();
        assertFalse(result.success); assertEquals(1, result.calls);
        assertEquals("music_session=first", api.cookie()); assertTrue(opened.get(0).disconnected);
    }

    @Test public void unchangedCookieDoesNotInvalidateOtherQueuedReads() {
        responseCookie = api.cookie(); Result first = new Result(), second = new Result();
        api.get("/library", first); api.get("/me", second);
        executor.runNext(); executor.runNext();
        assertTrue(first.success); assertTrue(second.success);
    }

    @Test public void queuedBinaryUploadDoesNotUseReplacementSession() {
        Result result = new Result(); api.putBytes("/tracks/example/cover", new byte[]{1}, "image/png", result);
        prefs.edit().putString("cookie", "music_session=second").commit(); executor.runNext();
        assertTrue(opened.isEmpty()); assertEquals(0, result.status);
    }

    @Test public void pinnedReadCannotReplaceCookie() {
        responseCookie = "music_session=unexpected";
        Result result = new Result();
        api.sessionRequest("GET", "/me", null, api.origin(), api.cookie(), result); executor.runNext();
        assertTrue(result.success); assertEquals("music_session=first", api.cookie());
    }

    @Test public void lateUnauthorizedIsNotReportedAsNewSessionUnauthorized() {
        status = 401;
        responseHook = () -> prefs.edit().putString("cookie", "music_session=second").commit();
        Result result = new Result(); api.get("/me", result); executor.runNext();
        assertEquals(0, result.status); assertEquals("music_session=second", api.cookie());
    }

    @Test public void binaryUploadUsesSameSnapshotAndPreservesHttpStatus() {
        status = 403; Result result = new Result();
        api.putBytes("/tracks/example/cover", new byte[]{1, 2, 3}, "image/png", result); executor.runNext();
        assertEquals(403, result.status);
        FakeConnection connection = opened.get(0);
        assertArrayEquals(new byte[]{1, 2, 3}, connection.output.toByteArray());
        assertEquals("music_session=first", connection.getRequestProperty("Cookie"));
        assertEquals("image/png", connection.getRequestProperty("Content-Type"));
        assertFalse(connection.getInstanceFollowRedirects());
    }

    @Test public void closingDisconnectsActiveRequestAndRejectsFutureWork() {
        responseCookie = "music_session=late"; responseHook = () -> api.close();
        Result result = new Result(); api.post("/login", new JSONObject(), result); executor.runNext();
        assertTrue(opened.get(0).disconnected); assertFalse(result.success);
        assertEquals("music_session=first", api.cookie());
        Result after = new Result(); api.get("/me", after);
        assertEquals(0, after.status); assertEquals(1, after.calls); assertTrue(executor.pending.isEmpty());
    }

    @Test public void cancelledQueuedReadNeverOpensConnectionOrCallsBack() {
        Result result = new Result();
        ApiRequest request = api.sessionRequest("GET", "/library", null, api.origin(), api.cookie(), result);
        request.cancel(); request.cancel(); executor.runNext();
        assertTrue(opened.isEmpty()); assertEquals(0, result.calls);
    }

    @Test public void cancellingActiveReadDisconnectsAndSuppressesLateResult() {
        Result result = new Result(); ApiRequest[] request = new ApiRequest[1];
        responseHook = () -> request[0].cancel();
        request[0] = api.sessionRequest("GET", "/library", null, api.origin(), api.cookie(), result);
        executor.runNext();
        assertTrue(opened.get(0).disconnected); assertEquals(0, result.calls);
        assertEquals("music_session=first", api.cookie());
    }

    @Test public void cancelledMalformedResponseDoesNotBecomeNetworkError() {
        responseBody = "invalid json"; ApiRequest[] request = new ApiRequest[1]; Result result = new Result();
        responseHook = () -> request[0].cancel();
        request[0] = api.sessionRequest("GET", "/library", null, api.origin(), api.cookie(), result);
        executor.runNext(); assertEquals(0, result.calls); assertTrue(opened.get(0).disconnected);
    }

    @Test public void cancellingOneReadLeavesPlaybackRequestAndSessionAlone() {
        Result library = new Result(), playback = new Result();
        ApiRequest request = api.sessionRequest("GET", "/library", null, api.origin(), api.cookie(), library);
        api.get("/playback-state", playback); request.cancel();
        executor.runNext(); executor.runNext();
        assertEquals(0, library.calls); assertTrue(playback.success); assertEquals(1, opened.size());
        assertEquals("music_session=first", api.cookie());
    }

    @Test public void callbackExceptionCannotProduceSecondCompletion() {
        int[] calls = {0};
        api.get("/me", new ApiClient.Callback() {
            public void success(JSONObject json) { calls[0]++; throw new IllegalStateException("Fixture callback failure"); }
            public void failure(String message) { calls[0]++; }
        });
        executor.runNext(); assertEquals(1, calls[0]); assertTrue(opened.get(0).disconnected);
    }

    @Test public void gracefulFinishCancelsReadsButCompletesQueuedPositionWrite() {
        Result read=new Result(),write=new Result();api.get("/library",read);api.put("/playback-state",new JSONObject(),write);
        assertEquals(2,api.pendingRequests());api.finish();assertEquals(1,api.pendingRequests());
        executor.runNext();executor.runNext();assertEquals(0,read.calls);assertTrue(write.success);assertEquals(0,api.pendingRequests());
        assertEquals("music_session=first",api.cookie());
    }

    @Test public void closeReleasesQueuedRequestsEvenIfExecutorNeverRunsThem() {
        api.get("/library",new Result());api.put("/playback-state",new JSONObject(),new Result());
        assertEquals(2,api.pendingRequests());api.close();assertEquals(0,api.pendingRequests());assertTrue(executor.pending.isEmpty());
    }

    @Test public void gracefulFinishDoesNotCloseOtherClients() {
        ApiClient other=new ApiClient(RuntimeEnvironment.getApplication(),new Queue(),url->{throw new AssertionError("No network expected");});
        api.finish();Result result=new Result();other.get("/me",result);assertEquals(1,other.pendingRequests());other.close();
    }

    @Test public void cancellingBeforeConnectionAttachmentDisconnectsNewConnection() {
        Queue queue=new Queue();ApiRequest[] handle=new ApiRequest[1];Result result=new Result();FakeConnection[] connection=new FakeConnection[1];
        ApiClient client=new ApiClient(RuntimeEnvironment.getApplication(),queue,url->{
            handle[0].cancel();connection[0]=new FakeConnection(url,200,null,()->{},"{}");return connection[0];
        });
        handle[0]=client.sessionRequest("GET","/library",null,client.origin(),client.cookie(),result);queue.runNext();
        assertTrue(connection[0].disconnected);assertEquals(0,result.calls);assertEquals(0,client.pendingRequests());client.close();
    }

    @Test public void executorRejectionCompletesOnceAndReleasesRequest() {
        executor.shutdown();Result result=new Result();api.get("/me",result);
        assertEquals(1,result.calls);assertEquals(0,result.status);assertEquals(0,api.pendingRequests());
    }

    private static final class Result implements ApiClient.Callback {
        int calls, status = -1; boolean success;
        public void success(JSONObject json) { calls++; success = true; }
        public void failure(String message) { failure(0, message); }
        public void failure(int status, String message) { calls++; this.status = status; }
    }

    private static final class Queue extends AbstractExecutorService {
        final List<Runnable> pending = new ArrayList<>(); boolean stopped;
        public void execute(Runnable work) {
            if (stopped) throw new java.util.concurrent.RejectedExecutionException();
            pending.add(work);
        }
        void runNext() { pending.remove(0).run(); }
        public void shutdown() { stopped = true; }
        public List<Runnable> shutdownNow() { stopped = true; List<Runnable> old = new ArrayList<>(pending); pending.clear(); return old; }
        public boolean isShutdown() { return stopped; }
        public boolean isTerminated() { return stopped && pending.isEmpty(); }
        public boolean awaitTermination(long timeout, TimeUnit unit) { return isTerminated(); }
    }

    private static final class FakeConnection extends HttpURLConnection {
        final int status; final String cookie; final Runnable responseHook; final String responseBody;
        final ByteArrayOutputStream output = new ByteArrayOutputStream(); boolean disconnected;
        FakeConnection(String url, int status, String cookie, Runnable responseHook, String responseBody) throws Exception {
            super(new URL(url)); this.status = status; this.cookie = cookie; this.responseHook = responseHook; this.responseBody = responseBody;
        }
        public int getResponseCode() { responseHook.run(); return status; }
        public String getHeaderField(String name) { return "Set-Cookie".equals(name) ? cookie : null; }
        public InputStream getInputStream() { return new ByteArrayInputStream(responseBody.getBytes(StandardCharsets.UTF_8)); }
        public InputStream getErrorStream() { return getInputStream(); }
        public OutputStream getOutputStream() { return output; }
        public void connect() {}
        public void disconnect() { disconnected = true; }
        public boolean usingProxy() { return false; }
    }
}
