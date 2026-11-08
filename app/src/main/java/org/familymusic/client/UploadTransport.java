package org.familymusic.client;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.function.BooleanSupplier;
import org.json.JSONObject;

final class UploadTransport {
    interface Connections { HttpURLConnection open(URL url) throws IOException; }
    private final UploadOwner owner;
    private final BooleanSupplier current;
    private final Connections connections;
    private volatile HttpURLConnection active;
    UploadTransport(UploadOwner owner, BooleanSupplier current) {
        this(owner, current, url -> (HttpURLConnection)url.openConnection());
    }
    UploadTransport(UploadOwner owner, BooleanSupplier current, Connections connections) {
        this.owner = owner; this.current = current; this.connections = connections;
    }
    JSONObject request(String method, String path, byte[] body, String contentType, String range) throws Exception {
        requireCurrent();
        if (!path.matches("/uploads(?:/[0-9a-f-]+)?")) throw new IOException("Некорректный путь загрузки");
        HttpURLConnection connection = connections.open(new URL(owner.origin + "/api/v1" + path));
        active = connection;
        try {
            requireCurrent();
            connection.setInstanceFollowRedirects(false);
            connection.setRequestMethod(method); connection.setConnectTimeout(15000); connection.setReadTimeout(60000);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("Cookie", owner.cookie);
            if (!method.equals("GET")) connection.setRequestProperty("Origin", owner.origin);
            if (range != null) connection.setRequestProperty("Content-Range", range);
            if (body != null) {
                connection.setDoOutput(true); connection.setRequestProperty("Content-Type", contentType);
                connection.setFixedLengthStreamingMode(body.length);
                requireCurrent();
                try (OutputStream output = connection.getOutputStream()) { output.write(body); }
            }
            int code = connection.getResponseCode();
            String text = readText(code >= 400 ? connection.getErrorStream() : connection.getInputStream());
            requireCurrent();
            if (code >= 300 && code < 400) throw new IOException("Перенаправление загрузки запрещено");
            JSONObject json;
            try { json = text.isEmpty() ? new JSONObject() : new JSONObject(text); }
            catch (Exception invalid) { throw new IOException("Некорректный ответ сервера загрузки"); }
            if (code < 200 || code >= 300) throw new IOException(json.optString("error", "Ошибка сервера: " + code));
            return json;
        } finally { active = null; connection.disconnect(); }
    }
    void cancel() { HttpURLConnection connection = active; if (connection != null) AsyncDisconnect.close(connection); }
    void requireCurrent() throws IOException {
        if (Thread.currentThread().isInterrupted() || !current.getAsBoolean()) throw new IOException("Загрузка остановлена или сессия изменилась");
    }
    private String readText(InputStream input) throws IOException {
        if (input == null) return "";
        try (InputStream stream = input; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096]; int read;
            while ((read = stream.read(buffer)) != -1) {
                requireCurrent();
                if (output.size() + read > 256 * 1024) throw new IOException("Слишком большой ответ сервера загрузки");
                output.write(buffer, 0, read);
            }
            return output.toString(StandardCharsets.UTF_8.name());
        }
    }
}
