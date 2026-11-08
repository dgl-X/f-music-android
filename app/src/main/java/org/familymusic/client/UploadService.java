package org.familymusic.client;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.IBinder;
import android.provider.OpenableColumns;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public final class UploadService extends Service {
    static final String ACTION_STATUS = BuildConfig.APPLICATION_ID + ".UPLOAD_STATUS";
    static final String EXTRA_MESSAGE = "message";
    static final String EXTRA_DONE = "done";
    static final String EXTRA_OWNER = "upload_owner";
    static final String ACTION_PAUSE = BuildConfig.APPLICATION_ID + ".UPLOAD_PAUSE";
    static final String ACTION_RESUME = BuildConfig.APPLICATION_ID + ".UPLOAD_RESUME";
    static final String ACTION_CANCEL = BuildConfig.APPLICATION_ID + ".UPLOAD_CANCEL";
    static final String ACTION_CANCEL_ALL = BuildConfig.APPLICATION_ID + ".UPLOAD_CANCEL_ALL";
    private static final String CHANNEL = "music_uploads";
    private static final int NOTIFICATION = 72;
    private static final int CHUNK = 1024 * 1024;
    private final ConcurrentLinkedQueue<Uri> queue = new ConcurrentLinkedQueue<>();
    private final AtomicBoolean working = new AtomicBoolean(false);
    private final AtomicBoolean paused = new AtomicBoolean(false);
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private SharedPreferences state;
    private UploadOwner owner;
    private UploadTransport transport;
    private final AtomicBoolean destroyed = new AtomicBoolean(false);
    private volatile Uri activeUri;
    private final java.util.concurrent.atomic.AtomicInteger pauseEpoch = new java.util.concurrent.atomic.AtomicInteger();
    private volatile int attemptEpoch;
    private final java.util.Set<Uri> removals = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private boolean removeAll;

    static void cancel(Context context, Uri uri) {
        Intent intent = new Intent(context, UploadService.class)
                .setAction(uri == null ? ACTION_CANCEL_ALL : ACTION_CANCEL).setData(uri)
                .putExtra(EXTRA_OWNER, UploadOwner.capture(context).fingerprint);
        context.startForegroundService(intent);
    }

    static SharedPreferences stateForSession(Context context) { return UploadOwner.capture(context).state(context); }

    static void enqueue(Context context, Uri uri) {
        Intent intent = new Intent(context, UploadService.class).setData(uri).putExtra(EXTRA_OWNER, UploadOwner.capture(context).fingerprint);
        context.startForegroundService(intent);
    }

    static void resume(Context context) {
        SharedPreferences saved = stateForSession(context);
        java.util.List<Uri> batch = UploadBatch.read(saved);
        String uri = batch.isEmpty() ? "" : batch.get(0).toString();
        if (!uri.isEmpty()) context.startForegroundService(new Intent(context, UploadService.class).setAction(ACTION_RESUME).setData(Uri.parse(uri)).putExtra(EXTRA_OWNER, UploadOwner.capture(context).fingerprint));
    }

    static void resumePending(Context context) {
        String status = stateForSession(context).getString("status", "");
        if (status.equals("active") || status.equals("uploading") || status.equals("processing")) resume(context);
    }

    @Override public void onCreate() {
        super.onCreate(); ApiClient.initialize(this);
        owner = UploadOwner.capture(this); state = owner.state(this);
        queue.addAll(UploadBatch.read(state));
        paused.set(state.getString("status", "").equals("paused") || state.getString("status", "").equals("failed"));
        transport = new UploadTransport(owner, () -> !destroyed.get() && owner.matches(UploadOwner.capture(this)));
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL, "Загрузка музыки", NotificationManager.IMPORTANCE_LOW));
    }

    @Override public synchronized int onStartCommand(Intent intent, int flags, int startId) {
        if (!owner.matches(UploadOwner.capture(this)) || intent != null && intent.hasExtra(EXTRA_OWNER) && !owner.fingerprint.equals(intent.getStringExtra(EXTRA_OWNER))) {
            stopSelf(startId); return START_NOT_STICKY;
        }
        if (intent == null && !state.getString("status", "").equals("active") && !state.getString("status", "").equals("uploading") && !state.getString("status", "").equals("processing")) {
            stopSelf(startId); return START_NOT_STICKY;
        }
        if (intent != null && (ACTION_CANCEL.equals(intent.getAction()) || ACTION_CANCEL_ALL.equals(intent.getAction()))) {
            if (ACTION_CANCEL_ALL.equals(intent.getAction())) removeAll = true;
            else if (intent.getData() != null) removals.add(intent.getData());
            pauseEpoch.incrementAndGet();
            startForeground(NOTIFICATION, notification("Изменение очереди…", 0, true));
            startQueue(); return START_NOT_STICKY;
        }
        if(intent!=null&&ACTION_PAUSE.equals(intent.getAction())){pauseEpoch.incrementAndGet();paused.set(true);state.edit().putString("status","paused").apply();publish("Загрузка приостановлена",state.getInt("progress",0),false,false);if(!working.get())stopSelf(startId);return START_NOT_STICKY;}
        if(intent!=null&&ACTION_RESUME.equals(intent.getAction())) {
            paused.set(false);
            if (!working.get() || pauseEpoch.get() != attemptEpoch) {
                queue.clear(); queue.addAll(UploadBatch.read(state));
            }
        }
        startForeground(NOTIFICATION, notification("Подготовка загрузки…", 0, true));
        Uri uri = intent == null ? null : intent.getData();
        if (uri == null) { String saved = state.getString("uri", ""); if (!saved.isEmpty()) uri = Uri.parse(saved); }
        if (uri != null && (!uri.equals(activeUri) || pauseEpoch.get() != attemptEpoch) && !queue.contains(uri)) {
            java.util.List<Uri> batch = UploadBatch.read(state);
            SharedPreferences.Editor edit = state.edit();
            if (!batch.contains(uri)) {
                if (batch.isEmpty()) edit.putInt("batch_done", 0).putInt("batch_removed", 0).putInt("batch_total", 1);
                else edit.putInt("batch_total", UploadBatch.total(state) + 1);
                batch.add(uri);
            }
            UploadBatch.write(edit, batch);
            edit.apply();
            queue.add(uri);
        }
        if (paused.get()) { stopForeground(STOP_FOREGROUND_REMOVE); if(!working.get())stopSelf(startId); return START_NOT_STICKY; }
        state.edit().putString("status", "active").apply();
        startQueue();
        return START_STICKY;
    }

    private void startQueue() {
        if (!working.compareAndSet(false, true)) return;
        executor.execute(() -> {
            while (true) {
                Uri uri;
                synchronized (this) {
                    try { applyRemovals(); }
                    catch (Exception error) {
                        removeAll = false; removals.clear(); paused.set(true);
                        state.edit().putString("status", "failed").putString("error", "Не удалось изменить очередь").apply();
                    }
                    if (paused.get() || destroyed.get() || !owner.matches(UploadOwner.capture(this))) break;
                    uri = queue.poll();
                    if (uri == null) break;
                    activeUri = uri;
                }
                try { upload(uri); }
                catch (UploadPaused stopped) { if(paused.get())state.edit().putString("status","paused").apply(); }
                catch (Exception error) {
                    if(destroyed.get() || !owner.matches(UploadOwner.capture(this))) break;
                    synchronized (this) { if (removeAll || !removals.isEmpty()) continue; }
                    String message=error.getMessage()==null?"Ошибка загрузки":error.getMessage();
                    publish(message,state.getInt("progress",0),false,false);paused.set(true);
                    state.edit().putString("status","failed").putString("error",message).apply();
                }
                finally { activeUri = null; }
            }
            synchronized (this) {
                working.set(false);
                if ((!queue.isEmpty() && !paused.get() || removeAll || !removals.isEmpty()) && !destroyed.get()
                        && owner.matches(UploadOwner.capture(this))) { startQueue(); return; }
                stopForeground(STOP_FOREGROUND_REMOVE); stopSelf();
            }
        });
    }

    /** Called by the upload worker only, after the in-flight request has returned. */
    private synchronized void applyRemovals() throws Exception {
        if (!removeAll && removals.isEmpty()) return;
        java.util.List<Uri> batch = UploadBatch.read(state);
        int before = batch.size();
        Uri current = Uri.parse(state.getString("uri", ""));
        boolean removingActive = removeAll || removals.contains(current);
        if (removeAll) batch.clear(); else batch.removeAll(removals);
        SharedPreferences.Editor edit = state.edit()
                .putInt("batch_total", UploadBatch.total(state))
                .putInt("batch_removed", state.getInt("batch_removed", 0) + before - batch.size());
        if (removingActive) edit.remove("uri").remove("upload_id").remove("error").putInt("progress", 0).remove("name");
        if (batch.isEmpty()) edit.putString("status", "cancelled").putString("last_message", "Очередь загрузки очищена");
        else if (removingActive && state.getString("status", "").equals("failed")) {
            paused.set(false); edit.putString("status", "active");
        }
        UploadBatch.write(edit, batch);
        if (!edit.commit()) throw new Exception("Не удалось сохранить очередь");
        removeAll = false; removals.clear(); queue.clear(); queue.addAll(batch);
    }

    private void upload(Uri uri) throws Exception {
        attemptEpoch = pauseEpoch.get();
        checkActive();
        String savedUri = state.getString("uri", "");
        String uploadId = uri.toString().equals(savedUri) ? state.getString("upload_id", "") : "";
        if (!state.edit().putString("uri", uri.toString()).putString("upload_id", uploadId).commit()) throw new Exception("Не удалось сохранить очередь загрузки");
        FileInfo file = fileInfo(uri);
        checkActive();
        state.edit().putString("name",file.name).putString("status","uploading").putInt("progress",0).putString("error","").apply();
        JSONObject status;
        if (uploadId.isEmpty()) {
            JSONObject body = new JSONObject().put("filename", file.name).put("size", file.size).put("mime_type", file.mime);
            checkActive();
            status = transport.request("POST", "/uploads", body.toString().getBytes(StandardCharsets.UTF_8), "application/json; charset=utf-8", null);
            uploadId = status.getString("id");
            if (!state.edit().putString("uri", uri.toString()).putString("upload_id", uploadId).commit()) throw new Exception("Не удалось сохранить задание загрузки");
            checkActive();
        } else status = requestJson("GET", "/uploads/" + uploadId, null, null, null);
        String uploadStatus = status.optString("status", "uploading");
        if (uploadStatus.equals("failed")) throw new Exception(status.optString("error", "Не удалось обработать файл"));
        if (uploadStatus.equals("ready") || uploadStatus.equals("duplicate")) { complete(file.name); return; }
        if (uploadStatus.equals("processing")) { waitUntilProcessed(uploadId, file.name); return; }
        long offset = UploadProgress.start(status, file.size);
        try (InputStream input = openSource(uri)) {
            skipFully(input, offset);
            byte[] buffer = new byte[CHUNK];
            while (offset < file.size) {
                checkActive();
                int wanted = (int) Math.min(buffer.length, file.size - offset);
                int count = readChunk(input, buffer, wanted);
                if (count != wanted) throw new Exception("Файл закончился раньше заявленного размера");
                long end = offset + count - 1;
                JSONObject result = requestJson("PUT", "/uploads/" + uploadId, copy(buffer, count), "application/octet-stream", "bytes " + offset + "-" + end + "/" + file.size);
                offset = UploadProgress.acknowledged(result, end + 1, file.size);
                int percent = file.size == 0 ? 100 : (int) Math.min(100, offset * 100 / file.size);
                publish(file.name + " — " + percent + "%", percent, false, false);
                if (result.optBoolean("processing")) { waitUntilProcessed(uploadId, file.name); return; }
            }
        }
        waitUntilProcessed(uploadId, file.name);
    }

    private void waitUntilProcessed(String id, String name) throws Exception {
        long deadline = android.os.SystemClock.elapsedRealtime() + 15 * 60_000L;
        publish(name + " — обработка…", 100, true, false);
        while (true) {
            checkActive();
            if (android.os.SystemClock.elapsedRealtime() >= deadline) throw new Exception("Обработка ещё не завершена: продолжите проверку позднее");
            JSONObject result = requestJson("GET", "/uploads/" + id, null, null, null);
            String status = result.optString("status");
            if (status.equals("ready") || status.equals("duplicate")) { complete(name); return; }
            if (status.equals("failed")) throw new Exception(result.optString("error", "Не удалось обработать файл"));
            if (!status.equals("processing")) throw new Exception("Сервер вернул неожиданное состояние загрузки");
            Thread.sleep(2000);
        }
    }

    private synchronized void complete(String name) throws Exception {
        checkActive();
        java.util.List<Uri> batch = UploadBatch.read(state);
        batch.remove(Uri.parse(state.getString("uri", "")));
        SharedPreferences.Editor edit = state.edit().remove("uri").remove("upload_id").remove("error");
        edit.putInt("batch_total", UploadBatch.total(state)).putInt("batch_done", state.getInt("batch_done", 0) + 1);
        UploadBatch.write(edit, batch);
        if (!edit.commit()) throw new Exception("Не удалось сохранить завершение загрузки");
        publish(name + " — готово", 100, false, true);
    }

    private void checkActive() throws Exception {
        if (paused.get() || pauseEpoch.get() != attemptEpoch) throw new UploadPaused();
        synchronized (this) { if (removeAll || !removals.isEmpty()) throw new UploadPaused(); }
        transport.requireCurrent();
    }

    private JSONObject requestJson(String method, String path, byte[] body, String contentType, String range) throws Exception {
        checkActive();
        JSONObject result = transport.request(method, path, body, contentType, range);
        checkActive();
        return result;
    }

    private FileInfo fileInfo(Uri uri) throws Exception {
        String name = "track"; long size = -1;
        try (Cursor cursor = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) { name = cursor.getString(0); size = cursor.getLong(1); }
        } catch (SecurityException | java.io.UncheckedIOException error) { throw sourceUnavailable(error); }
        if (size < 0) throw sourceUnavailable(null);
        String mime;
        try { mime = getContentResolver().getType(uri); }
        catch (SecurityException error) { throw sourceUnavailable(error); }
        if (mime == null) mime = "audio/*";
        return new FileInfo(name, size, mime);
    }

    private InputStream openSource(Uri uri) throws Exception {
        try {
            InputStream input = getContentResolver().openInputStream(uri);
            if (input == null) throw sourceUnavailable(null);
            return input;
        } catch (SecurityException | java.io.FileNotFoundException error) { throw sourceUnavailable(error); }
    }

    private static Exception sourceUnavailable(Exception cause) {
        return new Exception("Исходный файл недоступен: он удалён или нет разрешения. Выберите файл заново либо пропустите его в очереди.", cause);
    }

    private void publish(String message, int progress, boolean indeterminate, boolean done) {
        if (destroyed.get() || !owner.matches(UploadOwner.capture(this))) return;
        state.edit().putString("last_message",message).putInt("progress",progress).putString("status",paused.get()?"paused":done && UploadBatch.read(state).isEmpty()?"done":"active").apply();
        getSystemService(NotificationManager.class).notify(NOTIFICATION, notification(UploadBatch.summary(state) + " · " + message, UploadBatch.progress(state), indeterminate));
        sendBroadcast(new Intent(ACTION_STATUS).setPackage(getPackageName()).putExtra(EXTRA_OWNER, owner.fingerprint).putExtra(EXTRA_MESSAGE, message).putExtra(EXTRA_DONE, done));
    }

    private android.app.Notification notification(String message, int progress, boolean indeterminate) {
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_music_note).setContentTitle("Family Music")
                .setContentText(message).setOnlyAlertOnce(true).setOngoing(progress < 100 || indeterminate).setProgress(100, progress, indeterminate).setContentIntent(open).build();
    }

    private static void skipFully(InputStream input, long bytes) throws Exception { while (bytes > 0) { long skipped = input.skip(bytes); if (skipped <= 0) { if (input.read() == -1) throw new Exception("Не удалось продолжить чтение файла"); skipped = 1; } bytes -= skipped; } }
    private static int readChunk(InputStream input, byte[] buffer, int wanted) throws Exception { int total = 0; while (total < wanted) { int read = input.read(buffer, total, wanted - total); if (read < 0) break; total += read; } return total; }
    private static byte[] copy(byte[] source, int count) { if (count == source.length) return source; ByteArrayOutputStream output = new ByteArrayOutputStream(count); output.write(source, 0, count); return output.toByteArray(); }
    @Nullable @Override public IBinder onBind(Intent intent) { return null; }
    @Override public void onDestroy() { destroyed.set(true); queue.clear(); if(transport!=null)transport.cancel(); executor.shutdownNow(); super.onDestroy(); }
    private static final class UploadPaused extends Exception {}
    private static final class FileInfo {
        final String name; final long size; final String mime;
        FileInfo(String name, long size, String mime) { this.name = name; this.size = size; this.mime = mime; }
    }
}
