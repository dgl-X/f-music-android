package org.familymusic.client;

import android.app.Application;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.ProviderInfo;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.InvocationTargetException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowContentResolver;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class UploadServiceResumeTest {
    private static final byte[] FILE={10,20,30,40,50,60,70,80};
    private static final Uri URI=Uri.parse("content://upload-fixture/audio");
    public static class Provider extends ContentProvider {
        boolean blocked;
        public boolean onCreate(){return true;}
        public String getType(Uri uri){return "audio/mpeg";}
        public Cursor query(Uri uri,String[] projection,String selection,String[] args,String sort){
            if (blocked) throw new SecurityException("Fixture permission revoked");
            MatrixCursor cursor=new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE});
            cursor.addRow(new Object[]{"fixture.mp3",FILE.length});return cursor;
        }
        public Uri insert(Uri uri,ContentValues values){return null;}
        public int delete(Uri uri,String where,String[] args){return 0;}
        public int update(Uri uri,ContentValues values,String where,String[] args){return 0;}
    }
    private static final class Fixture implements AutoCloseable {
        final org.robolectric.android.controller.ServiceController<UploadService> lifecycle;
        final UploadService service;
        final Provider provider;
        final List<String> methods=new ArrayList<>();
        final List<byte[]> parts=new ArrayList<>();
        boolean loseResponse;boolean accepted;boolean lostAcceptedResponse;boolean pauseAndResume;boolean pauseAfterPost;int processingReads;
        Fixture(boolean loseResponse)throws Exception {
            this.loseResponse=loseResponse;
            Context context=RuntimeEnvironment.getApplication();
            context.getSharedPreferences("session",0).edit().clear().putString("server_origin","https://music.example.com").putString("cookie","session-a").commit();
            ApiClient.initialize(context);
            provider=new Provider();ProviderInfo info=new ProviderInfo();info.authority="upload-fixture";
            provider.attachInfo(context,info);ShadowContentResolver.registerProviderInternal(info.authority,provider);
            Shadows.shadowOf(context.getContentResolver()).registerInputStreamSupplier(URI,()->new ByteArrayInputStream(FILE));
            UploadService.stateForSession(context).edit().clear().putString("uri",URI.toString()).putString("upload_id","abc-def").commit();
            lifecycle=Robolectric.buildService(UploadService.class).create();service=lifecycle.get();
            var field=UploadService.class.getDeclaredField("transport");field.setAccessible(true);
            field.set(service,new UploadTransport(UploadOwner.capture(context),()->true,url->new Connection(url,this)));
        }
        void upload()throws Exception {
            var method=UploadService.class.getDeclaredMethod("upload",Uri.class);method.setAccessible(true);
            try{method.invoke(service,URI);}catch(InvocationTargetException error){throw (Exception)error.getCause();}
        }
        public void close(){lifecycle.destroy();}
    }
    private static final class Connection extends HttpURLConnection {
        final Fixture fixture;final ByteArrayOutputStream output=new ByteArrayOutputStream();String body;
        Connection(URL url,Fixture fixture){super(url);this.fixture=fixture;}
        public int getResponseCode()throws IOException {
            fixture.methods.add(getRequestMethod());
            if (getRequestMethod().equals("POST") && fixture.pauseAfterPost) {
                fixture.service.onStartCommand(new android.content.Intent().setAction(UploadService.ACTION_PAUSE),0,1);
                body="{\"id\":\"abc-def\",\"status\":\"uploading\",\"offset\":0,\"size\":8}"; return 201;
            }
            if(getRequestMethod().equals("PUT")) {
                fixture.accepted=true;fixture.parts.add(output.toByteArray());
                assertEquals("bytes 4-7/8",getRequestProperty("Content-Range"));
                if(fixture.pauseAndResume) {
                    fixture.pauseAndResume=false;
                    fixture.service.onStartCommand(new android.content.Intent().setAction(UploadService.ACTION_PAUSE),0,1);
                    fixture.service.onStartCommand(new android.content.Intent().setAction(UploadService.ACTION_RESUME).setData(URI),0,2);
                }
                if(fixture.loseResponse){fixture.loseResponse=false;fixture.lostAcceptedResponse=true;throw new IOException("Fixture lost response");}
                body="{\"offset\":8,\"processing\":true}";return 202;
            }
            assertEquals("GET",getRequestMethod());
            body=fixture.accepted ? (fixture.lostAcceptedResponse&&fixture.processingReads++==0
                    ? "{\"status\":\"processing\",\"offset\":8,\"size\":8}"
                    : "{\"status\":\"ready\",\"offset\":8,\"size\":8}")
                    : "{\"status\":\"uploading\",\"offset\":4,\"size\":8}";
            return 200;
        }
        public InputStream getInputStream(){return new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8));}
        public OutputStream getOutputStream(){return output;}
        public void connect(){}public boolean usingProxy(){return false;}public void disconnect(){}
    }
    @Test public void resumeReadsTheServerOffsetAndSendsOnlyTheMissingBytes()throws Exception {
        try(Fixture fixture=new Fixture(false)) {
            fixture.upload();
            assertEquals(Arrays.asList("GET","PUT","GET"),fixture.methods);
            assertArrayEquals(Arrays.copyOfRange(FILE,4,8),fixture.parts.get(0));
            assertEquals("",UploadService.stateForSession(fixture.service).getString("upload_id",""));
        }
    }
    @Test public void lostPutResponseDoesNotCauseBlindResendOrANewPost()throws Exception {
        try(Fixture fixture=new Fixture(true)) {
            assertThrows(IOException.class,fixture::upload);
            assertEquals("abc-def",UploadService.stateForSession(fixture.service).getString("upload_id",""));
            fixture.upload();
            assertEquals(Arrays.asList("GET","PUT","GET","GET"),fixture.methods);
            assertEquals(1,fixture.parts.size());assertFalse(fixture.methods.contains("POST"));
        }
    }
    @Test public void quickPauseResumeKeepsAQueuedContinuationInsteadOfLosingIt()throws Exception {
        try(Fixture fixture=new Fixture(false)) {
            var working=UploadService.class.getDeclaredField("working");working.setAccessible(true);
            ((java.util.concurrent.atomic.AtomicBoolean)working.get(fixture.service)).set(true);
            var active=UploadService.class.getDeclaredField("activeUri");active.setAccessible(true);active.set(fixture.service,URI);
            fixture.pauseAndResume=true;
            Exception paused=assertThrows(Exception.class,fixture::upload);
            assertEquals("UploadPaused",paused.getClass().getSimpleName());
            var queueField=UploadService.class.getDeclaredField("queue");queueField.setAccessible(true);
            @SuppressWarnings("unchecked") java.util.Queue<Uri> queue=(java.util.Queue<Uri>)queueField.get(fixture.service);
            assertEquals(URI,queue.poll());assertTrue(queue.isEmpty());
            fixture.upload();
            assertEquals(Arrays.asList("GET","PUT","GET"),fixture.methods);assertEquals(1,fixture.parts.size());
        }
    }
    @Test public void serviceRecreationRestoresEntireBatchAndCompletionKeepsPending()throws Exception {
        try(Fixture fixture=new Fixture(false)) {
            Uri second=Uri.parse("content://upload-fixture/second");
            var state=UploadService.stateForSession(fixture.service);
            var edit=state.edit();UploadBatch.write(edit,Arrays.asList(URI,second));edit.commit();
            fixture.upload();
            assertEquals(Arrays.asList(second),UploadBatch.read(state));
            assertEquals("active",state.getString("status",""));
            var restored=Robolectric.buildService(UploadService.class).create();
            try {
                var field=UploadService.class.getDeclaredField("queue");field.setAccessible(true);
                @SuppressWarnings("unchecked") java.util.Queue<Uri> queue=(java.util.Queue<Uri>)field.get(restored.get());
                assertEquals(second,queue.poll());assertTrue(queue.isEmpty());
            } finally {restored.destroy();}
        }
    }

    private void control(Fixture fixture, String action, Uri uri) throws Exception {
        var field=UploadService.class.getDeclaredField("working");field.setAccessible(true);
        ((java.util.concurrent.atomic.AtomicBoolean)field.get(fixture.service)).set(true);
        fixture.service.onStartCommand(new android.content.Intent().setAction(action).setData(uri),0,1);
        var method=UploadService.class.getDeclaredMethod("applyRemovals");method.setAccessible(true);method.invoke(fixture.service);
    }

    @Test public void cancellingPendingFilePreservesActiveUploadIdAndOrder()throws Exception {
        try(Fixture fixture=new Fixture(false)) {
            Uri second=Uri.parse("content://upload-fixture/second"), third=Uri.parse("content://upload-fixture/third");
            var state=UploadService.stateForSession(fixture.service);
            var edit=state.edit();UploadBatch.write(edit,Arrays.asList(URI,second,third));edit.commit();
            control(fixture,UploadService.ACTION_CANCEL,second);
            assertEquals(Arrays.asList(URI,third),UploadBatch.read(state));
            assertEquals("abc-def",state.getString("upload_id",""));
            assertEquals(1,state.getInt("batch_removed",0));assertEquals(3,UploadBatch.total(state));
            assertTrue(fixture.methods.isEmpty());
        }
    }

    @Test public void skippingFailedActiveClearsOnlyItsPointerAndContinuesRest()throws Exception {
        try(Fixture fixture=new Fixture(false)) {
            Uri second=Uri.parse("content://upload-fixture/second");var state=UploadService.stateForSession(fixture.service);
            var edit=state.edit().putString("status","failed").putString("error","File unavailable");
            UploadBatch.write(edit,Arrays.asList(URI,second));edit.commit();
            control(fixture,UploadService.ACTION_CANCEL,URI);
            assertEquals(Arrays.asList(second),UploadBatch.read(state));
            assertEquals("",state.getString("upload_id",""));assertEquals("",state.getString("error",""));
            assertEquals("active",state.getString("status",""));assertEquals(50,UploadBatch.progress(state));
        }
    }

    @Test public void cancelAllPersistsEmptyQueueWithoutRemoteDelete()throws Exception {
        try(Fixture fixture=new Fixture(false)) {
            var state=UploadService.stateForSession(fixture.service);
            var edit=state.edit().putInt("batch_done",2).putInt("batch_total",4);
            UploadBatch.write(edit,Arrays.asList(URI,Uri.parse("content://upload-fixture/second")));edit.commit();
            control(fixture,UploadService.ACTION_CANCEL_ALL,null);
            assertTrue(UploadBatch.read(state).isEmpty());assertEquals("cancelled",state.getString("status",""));
            assertEquals(2,state.getInt("batch_done",0));assertEquals(2,state.getInt("batch_removed",0));
            assertEquals(100,UploadBatch.progress(state));assertTrue(fixture.methods.isEmpty());
            UploadService.resumePending(fixture.service);
            assertNull(Shadows.shadowOf((Application)fixture.service.getApplication()).getNextStartedService());
        }
    }

    @Test public void inaccessibleSourceExplainsRecoveryAndDoesNotStartNetworkRequest()throws Exception {
        try(Fixture fixture=new Fixture(false)) {
            fixture.provider.blocked=true;
            Exception error=assertThrows(Exception.class,fixture::upload);
            assertTrue(error.getMessage().contains("нет разрешения"));assertTrue(error.getMessage().contains("пропустите"));
            assertTrue(fixture.methods.isEmpty());
            assertEquals("abc-def",UploadService.stateForSession(fixture.service).getString("upload_id",""));
        }
    }

    @Test public void pausingDuringPostStillPersistsReturnedUploadId()throws Exception {
        try(Fixture fixture=new Fixture(false)) {
            var state=UploadService.stateForSession(fixture.service);state.edit().remove("upload_id").commit();
            var field=UploadService.class.getDeclaredField("working");field.setAccessible(true);
            ((java.util.concurrent.atomic.AtomicBoolean)field.get(fixture.service)).set(true);
            fixture.pauseAfterPost=true;
            Exception error=assertThrows(Exception.class,fixture::upload);
            assertEquals("UploadPaused",error.getClass().getSimpleName());
            assertEquals("abc-def",state.getString("upload_id",""));assertEquals(Arrays.asList("POST"),fixture.methods);
        }
    }

    @Test public void removingActiveFromExplicitlyPausedBatchDoesNotResumeIt()throws Exception {
        try(Fixture fixture=new Fixture(false)) {
            var state=UploadService.stateForSession(fixture.service);
            var edit=state.edit().putString("status","paused");
            Uri second=Uri.parse("content://upload-fixture/second");UploadBatch.write(edit,Arrays.asList(URI,second));edit.commit();
            var paused=UploadService.class.getDeclaredField("paused");paused.setAccessible(true);
            ((java.util.concurrent.atomic.AtomicBoolean)paused.get(fixture.service)).set(true);
            control(fixture,UploadService.ACTION_CANCEL,URI);
            assertEquals(Arrays.asList(second),UploadBatch.read(state));assertEquals("paused",state.getString("status",""));
            assertTrue(((java.util.concurrent.atomic.AtomicBoolean)paused.get(fixture.service)).get());
        }
    }

    @Test public void cancellationFromAnotherOwnerCannotModifyBatch()throws Exception {
        try(Fixture fixture=new Fixture(false)) {
            var state=UploadService.stateForSession(fixture.service);
            var edit=state.edit();UploadBatch.write(edit,Arrays.asList(URI));edit.commit();
            int result=fixture.service.onStartCommand(new android.content.Intent().setAction(UploadService.ACTION_CANCEL_ALL)
                    .putExtra(UploadService.EXTRA_OWNER,"another-owner"),0,1);
            assertEquals(android.app.Service.START_NOT_STICKY,result);
            assertEquals(Arrays.asList(URI),UploadBatch.read(state));assertEquals("abc-def",state.getString("upload_id",""));
        }
    }
}
