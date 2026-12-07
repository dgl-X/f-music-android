package org.familymusic.client;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.FutureTask;
import java.util.function.Consumer;
import java.util.HashMap;
import java.util.Map;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicLong;

final class ApiClient implements ConnectApi {
    static volatile String ORIGIN = BuildConfig.SERVER_ORIGIN;
    static volatile String BASE = ORIGIN + "/api/v1";
    private final SharedPreferences preferences;
    private final Context context;
    private final String deviceName;
    private final String clientName;
    private final ExecutorService executor;
    interface ConnectionFactory { HttpURLConnection open(String url) throws Exception; }
    private final ConnectionFactory connections;
    private final Consumer<HttpURLConnection> disconnect;
    private volatile boolean closed;
    private boolean accepting = true;
    private final Map<ApiRequest, Boolean> pending = new HashMap<>();
    private static final AtomicLong requestIds = new AtomicLong();
    private static final Object SESSION_LOCK = new Object();
    private static long sessionRevision;

    interface Callback {
        void success(JSONObject json);
        default void success(JSONObject json, String responseOrigin, String responseCookie) { success(json); }
        void failure(String message);
        default void failure(int status, String message) { failure(message); }
    }

    ApiClient(Context context) {
        this(context, Executors.newFixedThreadPool(3), url -> (HttpURLConnection) new URL(url).openConnection(), connection -> {
            if (!AsyncDisconnect.close(connection)) DiagnosticLog.add(context,"api disconnect queue full; waiting for network timeout");
        });
    }

    ApiClient(Context context, ExecutorService executor, ConnectionFactory connections) {
        this(context,executor,connections,HttpURLConnection::disconnect);
    }
    ApiClient(Context context, ExecutorService executor, ConnectionFactory connections, Consumer<HttpURLConnection> disconnect) {
        this.executor = executor;
        this.connections = connections;
        this.disconnect = disconnect;
        this.context=context.getApplicationContext();
        preferences = context.getSharedPreferences("session", Context.MODE_PRIVATE);
        deviceName = android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL;
        String version;
        try { version = context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName; }
        catch (Exception ignored) { version = ""; }
        clientName = "Family Music Android " + version;
        initialize(context);
    }

    static void initialize(Context context) {
        synchronized (SESSION_LOCK) {
            SharedPreferences saved = context.getSharedPreferences("session", Context.MODE_PRIVATE);
            try { applyOrigin(normalizeOrigin(saved.getString("server_origin", BuildConfig.SERVER_ORIGIN))); }
            catch (Exception ignored) { applyOrigin(BuildConfig.SERVER_ORIGIN); }
            ServerStorageScope.initialize(context, ORIGIN);
        }
    }

    public String origin() { return ORIGIN; }

    void setOrigin(String value) throws Exception {
        String normalized = normalizeOrigin(value);
        synchronized (SESSION_LOCK) {
            if (!normalized.equals(ORIGIN)) {
                sessionRevision++;
                preferences.edit().putString("server_origin", normalized).remove("cookie").apply();
                applyOrigin(normalized);
            }
        }
    }

    private static synchronized void applyOrigin(String value) {
        ORIGIN = value;
        BASE = value + "/api/v1";
    }

    static String normalizeOrigin(String value) throws Exception {
        String candidate = value == null ? "" : value.trim();
        if (candidate.isEmpty()) throw new Exception("Укажите адрес сервера");
        if (!candidate.contains("://")) candidate = "https://" + candidate;
        URI uri = new URI(candidate);
        if (!"https".equalsIgnoreCase(uri.getScheme())) throw new Exception("Сервер должен использовать HTTPS");
        if (uri.getHost() == null || uri.getHost().isEmpty()) throw new Exception("Некорректный адрес сервера");
        if (uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null ||
                uri.getPort() != -1 || uri.getPath() != null && !uri.getPath().isEmpty() && !"/".equals(uri.getPath())) {
            throw new Exception("Укажите только адрес сервера без пути и параметров");
        }
        return "https://" + uri.getHost().toLowerCase(java.util.Locale.ROOT);
    }

    boolean hasSession() { return !preferences.getString("cookie", "").isEmpty(); }
    void close() {
        ArrayList<ApiRequest> requests;
        synchronized (SESSION_LOCK) { accepting = false; closed = true; requests = new ArrayList<>(pending.keySet()); }
        for (ApiRequest request : requests) request.cancel(ApiRequest.Reason.CLIENT_CLOSED);
        executor.shutdownNow();
    }
    /** Finish writes already submitted by this owner, but cancel its obsolete reads. */
    void finish() {
        ArrayList<ApiRequest> reads = new ArrayList<>();
        synchronized (SESSION_LOCK) {
            accepting = false;
            for (Map.Entry<ApiRequest, Boolean> entry : pending.entrySet()) if (entry.getValue()) reads.add(entry.getKey());
            if (pending.isEmpty()) closed = true;
        }
        for (ApiRequest request : reads) request.cancel(ApiRequest.Reason.OWNER_CLOSED);
        executor.shutdown();
    }
    private void completed(ApiRequest request) {
        synchronized (SESSION_LOCK) { pending.remove(request); if (!accepting && pending.isEmpty()) closed = true; }
    }
    int pendingRequests() { synchronized (SESSION_LOCK) { return pending.size(); } }
    public String cookie() { return preferences.getString("cookie", ""); }
    void clearSession() { synchronized (SESSION_LOCK) { sessionRevision++; preferences.edit().remove("cookie").apply(); } }
    static boolean isAuthenticationFailure(int status) { return status == 401; }

    public void get(String path, Callback callback) { request("GET", path, null, callback); }
    public void post(String path, JSONObject body, Callback callback) { request("POST", path, body, callback); }
    void patch(String path, JSONObject body, Callback callback) { request("PATCH", path, body, callback); }
    public void put(String path, JSONObject body, Callback callback) { request("PUT", path, body, callback); }
    ApiRequest sessionRequest(String method, String path, JSONObject body, String origin, String session, Callback callback) {
        return request(method,path,body,callback,origin,session);
    }
    void delete(String path, Callback callback) { request("DELETE", path, null, callback); }
    void putBytes(String path, byte[] body, String mimeType, Callback callback) {
        request("PUT", path, body, mimeType, callback, null, null);
    }

    private void request(String method, String path, JSONObject body, Callback callback) {
        request(method,path,body,callback,null,null);
    }

    private ApiRequest request(String method, String path, JSONObject body, Callback callback, String expectedOrigin, String expectedCookie) {
        byte[] bytes = body == null ? null : body.toString().getBytes(StandardCharsets.UTF_8);
        return request(method, path, bytes, "application/json; charset=utf-8", callback, expectedOrigin, expectedCookie);
    }

    private ApiRequest request(String method, String path, byte[] body, String mimeType, Callback target, String expectedOrigin, String expectedCookie) {
        long requestId = requestIds.incrementAndGet(), queuedAt = SystemClock.elapsedRealtime();
        ApiRequest request = new ApiRequest(this::completed, reason -> DiagnosticLog.add(context,
                "api cancelled id=" + requestId + " category=" + diagnosticCategory(path)
                + " reason=" + reason.name() + " elapsed_ms=" + (SystemClock.elapsedRealtime() - queuedAt)),disconnect);
        Callback callback = new Callback() {
            public void success(JSONObject json) { if (request.complete()) target.success(json); }
            public void success(JSONObject json, String origin, String cookie) { if (request.complete()) target.success(json, origin, cookie); }
            public void failure(String message) { failure(0, message); }
            public void failure(int status, String message) { if (request.complete()) target.failure(status, message); }
        };
        final String requestOrigin, requestCookie;
        final long revision;
        final boolean login = method.equals("POST") && path.equals("/login");
        synchronized (SESSION_LOCK) {
            if (!accepting || closed) { callback.failure(0, "Клиент закрыт"); return request; }
            pending.put(request, method.equals("GET") || method.equals("HEAD"));
            if (login) sessionRevision++;
            revision = sessionRevision;
            requestOrigin = expectedOrigin == null ? ORIGIN : expectedOrigin;
            requestCookie = expectedCookie == null ? cookie() : expectedCookie;
        }
        FutureTask<Void> work = new FutureTask<>(() -> {
            HttpURLConnection connection = null;
            long started=SystemClock.elapsedRealtime();
            try {
                if (request.isCancelled()) return;
                if (!current(revision, requestOrigin, requestCookie)) {
                    callback.failure(0,"Сессия изменена"); return;
                }
                connection = connections.open(requestOrigin + "/api/v1" + path);
                request.attach(connection);
                if (request.isCancelled()) return;
                if (closed || request.isCancelled()) return;
                connection.setInstanceFollowRedirects(false);
                connection.setRequestMethod(method);
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(30000);
                connection.setRequestProperty("Accept", "application/json");
                addClientHeaders(connection);
                String cookie = login ? "" : requestCookie;
                if (!cookie.isEmpty()) connection.setRequestProperty("Cookie", cookie);
                if (!method.equals("GET") && !method.equals("HEAD") && !cookie.isEmpty()) connection.setRequestProperty("Origin", requestOrigin);
                if (body != null) {
                    connection.setDoOutput(true);
                    connection.setRequestProperty("Content-Type", mimeType);
                    connection.setFixedLengthStreamingMode(body.length);
                    try (OutputStream output = connection.getOutputStream()) { output.write(body); }
                }
                int status = connection.getResponseCode();
                if(status>=400||SystemClock.elapsedRealtime()-started>=2000)DiagnosticLog.add(context,"api id="+requestId+" method="+method+" category="+diagnosticCategory(path)+" status="+status+" elapsed_ms="+(SystemClock.elapsedRealtime()-started));
                String sessionCookie = responseSessionCookie(connection);
                InputStream stream = status >= 400 ? connection.getErrorStream() : connection.getInputStream();
                String text = read(stream);
                JSONObject json = text.isEmpty() ? new JSONObject() : new JSONObject(text);
                final String validatedCookie;
                synchronized (SESSION_LOCK) {
                    synchronized (request) {
                        if (request.isCancelled()) return;
                        if (!current(revision, requestOrigin, requestCookie)) { callback.failure(0,"Сессия изменена"); return; }
                        if (login && status >= 200 && status < 300 &&
                                (sessionCookie == null || sessionCookie.equals("music_session="))) {
                            callback.failure(0, "Сервер не передал сессию. Попробуй войти ещё раз");
                            return;
                        }
                        if (expectedOrigin == null && sessionCookie != null && status >= 200 && status < 300) {
                            String value = sessionCookie;
                            if (!value.equals(requestCookie)) sessionRevision++;
                            if (value.endsWith("=")) preferences.edit().remove("cookie").apply();
                            else preferences.edit().putString("cookie", value).apply();
                        }
                        validatedCookie = cookie();
                    }
                }
                if (status >= 200 && status < 300) callback.success(json, requestOrigin, validatedCookie);
                else callback.failure(status, json.optString("error", "Ошибка сервера: " + status));
            } catch (Exception error) {
                if (!request.isCancelled()) DiagnosticLog.add(context,"api failed id="+requestId+" category="+diagnosticCategory(path)+" type="+error.getClass().getSimpleName()+" elapsed_ms="+(SystemClock.elapsedRealtime()-started));
                callback.failure(error.getMessage() == null ? "Ошибка соединения" : error.getMessage());
            } finally {
                request.release();
                if (connection != null) connection.disconnect();
            }
        }, null);
        request.attach(work);
        try { executor.execute(work); }
        catch (java.util.concurrent.RejectedExecutionException error) { request.release(); callback.failure(0,"Клиент закрыт"); }
        return request;
    }

    private static String responseSessionCookie(HttpURLConnection connection) {
        String first = sessionCookiePair(connection.getHeaderField("Set-Cookie"));
        if (first != null && !first.equals("music_session=")) return first;
        for (Map.Entry<String, java.util.List<String>> field : connection.getHeaderFields().entrySet()) {
            if (!"Set-Cookie".equalsIgnoreCase(field.getKey())) continue;
            for (String header : field.getValue()) {
                String value = sessionCookiePair(header);
                if (value != null) return value;
            }
        }
        return first;
    }

    private static String sessionCookiePair(String header) {
        if (header == null) return null;
        String pair = header.split(";", 2)[0].trim();
        return pair.startsWith("music_session=") ? pair : null;
    }

    private boolean current(long revision, String origin, String cookie) {
        synchronized (SESSION_LOCK) {
            return !closed && revision == sessionRevision && origin.equals(ORIGIN) && cookie.equals(cookie());
        }
    }

    private static String diagnosticCategory(String path){
        if(path.startsWith("/connect"))return "connect";
        if(path.startsWith("/login")||path.startsWith("/logout")||path.startsWith("/me")||path.startsWith("/register"))return "account";
        if(path.startsWith("/reports"))return "report";
        if(path.startsWith("/uploads"))return "upload";
        if(path.startsWith("/federation"))return "federation";
        return "library";
    }

    private void addClientHeaders(HttpURLConnection connection) {
        connection.setRequestProperty("X-Device-Name", deviceName);
        connection.setRequestProperty("X-Client-Name", clientName);
    }

    private static String read(InputStream stream) throws Exception {
        if (stream == null) return "";
        StringBuilder result = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) result.append(line);
        }
        return result.toString();
    }
}
