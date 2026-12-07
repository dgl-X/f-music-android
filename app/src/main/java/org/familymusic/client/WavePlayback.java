package org.familymusic.client;

import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import org.json.JSONObject;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

/** Server cursor ownership follows the audio service, including screen-off transitions. */
final class WavePlayback implements AutoCloseable {
    interface Transport { void request(String method, String path, JSONObject body, ApiClient.Callback callback); }
    interface Renderer { boolean enabled(); String deviceId(); long playbackEpoch(); }
    private final Player player;
    private final Renderer renderer;
    private final Transport transport;
    private final Function<Track, MediaItem> mediaItem;
    private final SharedPreferences preferences;
    private final java.util.function.Consumer<List<Track>> remember;
    private final BooleanSupplier validOwner;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ArrayDeque<String> transitions = new ArrayDeque<>();
    private WaveSnapshot snapshot;
    private JSONObject pendingBody;
    private String pendingPath, pendingKind;
    private boolean inFlight, applying, closed, waitingEnd, bufferedCommand;
    private int generation, failures;
    private long attachPosition;
    private String attachTrackId;
    private java.util.function.Consumer<Boolean> attachCompletion;
    private java.util.function.Consumer<Boolean> navigationCompletion;
    private String status = "";
    private final Runnable retry = this::send;
    private final Runnable save = new Runnable() {
        @Override public void run() { persist(); if (!closed) handler.postDelayed(this, 5000); }
    };
    private final Player.Listener listener = new Player.Listener() {
        @Override public void onMediaItemTransition(MediaItem item, int reason) {
            if (!active() || applying || item == null || snapshot == null
                    || "create".equals(pendingKind) || "restore".equals(pendingKind) || "previous".equals(pendingKind)) return;
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) return;
            String previous = transitions.peekLast();
            if (previous == null) previous = snapshot.current == null ? "" : snapshot.current.id;
            if (!item.mediaId.equals(previous)) {
                if (transitions.size() >= 4) { player.pause(); status = "Ожидаем связь с сервером волны"; return; }
                waitingEnd = false;
                transitions.add(item.mediaId);
                drain();
            }
        }
        @Override public void onPlaybackStateChanged(int state) {
            if (!applying && active() && state == Player.STATE_ENDED && player.getPlayWhenReady()) {
                waitingEnd = true;
                drain();
            }
        }
        @Override public void onPlayWhenReadyChanged(boolean ready, int reason) { if (!applying) persist(); }
    };

    WavePlayback(Player player, Transport transport, Function<Track, MediaItem> mediaItem,
            SharedPreferences preferences, BooleanSupplier validOwner, java.util.function.Consumer<List<Track>> remember) {
        this(player, transport, mediaItem, preferences, validOwner, remember, null);
    }
    WavePlayback(Player player, Transport transport, Function<Track, MediaItem> mediaItem,
            SharedPreferences preferences, BooleanSupplier validOwner, java.util.function.Consumer<List<Track>> remember, Renderer renderer) {
        this.player = player; this.transport = transport; this.mediaItem = mediaItem;
        this.preferences = preferences; this.validOwner = validOwner; this.remember = remember; this.renderer = renderer;
        player.addListener(listener);
        handler.postDelayed(save, 5000);
    }

    boolean active() { return !closed && (snapshot != null || pendingKind != null); }
    boolean isPlaying() { return player.isPlaying(); }
    boolean playWhenReady() { return player.getPlayWhenReady(); }
    boolean busy() { return pendingKind != null; }
    String status() { return status; }
    String sessionId() { return active() && snapshot != null ? snapshot.id : null; }
    Track track(String id) {
        if (snapshot != null) for (Track track : snapshot.tracks) if (track.id.equals(id)) return track;
        return null;
    }
    Track currentTrack() {
        MediaItem current = player.getCurrentMediaItem();
        return current == null ? null : track(current.mediaId);
    }

    void start() {
        if (closed || busy() || !validOwner.getAsBoolean()) return;
        generation++;
        transitions.clear(); waitingEnd = false;
        try {
            pendingKind = "create"; pendingPath = "/wave/sessions";
            pendingBody = new JSONObject().put("source", "all").put("operation_id", UUID.randomUUID().toString());
            status = "Готовим волну…";
            send();
        } catch (Exception impossible) { stop(); }
    }

    void restore() {
        if (closed || active() || !preferences.contains("snapshot")) return;
        try {
            WaveSnapshot saved = new WaveSnapshot(new JSONObject(preferences.getString("snapshot", "")));
            pendingKind = "restore"; pendingPath = "/wave/sessions/" + saved.id; pendingBody = null;
            status = "Восстанавливаем волну…";
            send();
        } catch (Exception invalid) { preferences.edit().clear().apply(); }
    }

    void attach(String sessionId, String trackId, long position, java.util.function.Consumer<Boolean> completion) {
        if (closed || busy() || sessionId.isEmpty() || trackId.isEmpty() || !validOwner.getAsBoolean()) {
            completion.accept(false); return;
        }
        generation++;
        transitions.clear(); waitingEnd = false;
        attachTrackId = trackId; attachPosition = Math.max(0, position); attachCompletion = completion;
        pendingKind = "attach"; pendingPath = "/wave/sessions/" + sessionId; pendingBody = null;
        status = "Получаем волну…";
        send();
    }

    void next() { next((java.util.function.Consumer<Boolean>) null); }
    void next(java.util.function.Consumer<Boolean> completion) {
        if (navigationCompletion != null) { if (completion != null) completion.accept(false); return; }
        if (!active() || snapshot == null || "previous".equals(pendingKind) || "create".equals(pendingKind) || "restore".equals(pendingKind) || "attach".equals(pendingKind)) {
            if (completion != null) completion.accept(false); return;
        }
        navigationCompletion = completion;
        if (player.hasNextMediaItem()) {
            // Playback can use the bounded prefetched window while acknowledgements catch up.
            player.seekToNextMediaItem();
            if (player.getPlaybackState() == Player.STATE_IDLE) player.prepare();
        } else {
            waitingEnd = true;
            drain();
        }
    }

    void previous() { previous((java.util.function.Consumer<Boolean>) null); }
    void previous(java.util.function.Consumer<Boolean> completion) {
        if (navigationCompletion != null) { if (completion != null) completion.accept(false); return; }
        if (!active() || snapshot == null) { if (completion != null) completion.accept(false); return; }
        if (player.getCurrentPosition() > 3000) { player.seekTo(0); if (completion != null) completion.accept(true); return; }
        if (busy() || !transitions.isEmpty()) { status = "Завершаем переключение…"; if (completion != null) completion.accept(false); return; }
        if (!snapshot.json.optBoolean("has_previous")) { if (completion != null) completion.accept(false); return; }
        navigationCompletion = completion;
        move("previous");
    }

    private void drain() {
        if (closed || busy() || snapshot == null) return;
        if (!transitions.isEmpty() || waitingEnd) move("next");
    }

    private void move(String action) {
        try {
            bufferedCommand = action.equals("next") && !transitions.isEmpty();
            pendingKind = action; pendingPath = "/wave/sessions/" + snapshot.id + "/move";
            pendingBody = new JSONObject().put("action", action).put("revision", snapshot.revision)
                    .put("operation_id", UUID.randomUUID().toString());
            send();
        } catch (Exception impossible) { stop(); }
    }

    private void send() {
        if (closed || inFlight || pendingKind == null || !validOwner.getAsBoolean()) return;
        handler.removeCallbacks(retry);
        int owner = generation;
        String kind = pendingKind;
        inFlight = true;
        JSONObject requestBody = null;
        try {
            if (pendingBody != null) {
                requestBody = new JSONObject(pendingBody.toString());
                if (renderer != null && renderer.enabled()) requestBody.put("device_id", renderer.deviceId())
                        .put("playback_epoch", renderer.playbackEpoch());
            }
        } catch (Exception invalid) { inFlight = false; terminal("Не удалось подготовить команду волны"); return; }
        transport.request(requestBody == null ? "GET" : "POST", pendingPath, requestBody, new ApiClient.Callback() {
            @Override public void success(JSONObject response) { handler.post(() -> {
                if (!accepts(owner)) return;
                inFlight = false;
                try {
                    WaveSnapshot next = new WaveSnapshot(response.optJSONObject("session"));
                    boolean attaching = kind.equals("attach");
                    if (attaching && (next.current == null || !attachTrackId.equals(next.current.id))) {
                        detach(); player.pause(); status = "Волна не совпадает с передаваемым треком"; return;
                    }
                    boolean starting = kind.equals("create") || kind.equals("restore") || attaching;
                    snapshot = next;
                    remember.accept(next.tracks);
                    if (kind.equals("previous")) transitions.clear();
                    pendingKind = null; pendingBody = null; failures = 0; status = "";
                    // A retry can acknowledge a transition already played from the local window.
                    if (next.current != null && transitions.contains(next.current.id)) {
                        while (!transitions.isEmpty() && !transitions.removeFirst().equals(next.current.id)) {}
                    }
                    if (starting || transitions.isEmpty()) {
                        long position = attaching ? attachPosition : kind.equals("restore") && next.current != null
                                && next.current.id.equals(preferences.getString("track", ""))
                                ? preferences.getLong("position", 0) : 0;
                        boolean replace = starting || kind.equals("previous") || (kind.equals("next") && !bufferedCommand);
                        boolean play = kind.equals("create") || (!kind.equals("restore") && !attaching && player.getPlayWhenReady());
                        apply(replace, play, position);
                        if (attaching && attachCompletion != null) { attachCompletion.accept(true); attachCompletion = null; }
                    }
                    if (navigationCompletion != null && (kind.equals("next") || kind.equals("previous"))) {
                        java.util.function.Consumer<Boolean> complete = navigationCompletion; navigationCompletion = null; complete.accept(true);
                    }
                    persist();
                    drain();
                } catch (Exception invalid) { terminal("Сервер вернул некорректную волну"); }
            }); }
            @Override public void failure(String message) { failure(0, message); }
            @Override public void failure(int code, String message) { handler.post(() -> {
                if (!accepts(owner)) return;
                inFlight = false;
                if (code == 423) { detach(); player.pause(); status = message; return; }
                if (code == 409 && snapshot != null) {
                    pendingKind = "reconcile"; pendingPath = "/wave/sessions/" + snapshot.id; pendingBody = null;
                    send(); return;
                }
                if (kind.equals("attach")) {
                    detach(); player.pause(); status = message;
                    if (attachCompletion != null) { attachCompletion.accept(false); attachCompletion = null; }
                    return;
                }
                if (code >= 400 && code < 500) { terminal(code == 404 ? "Волна завершена. Запусти новую" : message); return; }
                if (kind.equals("restore")) {
                    try {
                        snapshot = new WaveSnapshot(new JSONObject(preferences.getString("snapshot", "")));
                        pendingKind = null;
                        apply(true, false, preferences.getLong("position", 0));
                    } catch (Exception invalid) { terminal("Не удалось восстановить волну"); return; }
                }
                status = kind.equals("create") && snapshot == null
                        ? "Не удалось запустить волну. Повторяем подключение…"
                        : "Нет связи с сервером волны. Сохранённый запас доступен";
                if (pendingKind != null) handler.postDelayed(retry, Math.min(15000, 1000L << Math.min(4, failures++)));
            }); }
        });
    }

    private boolean accepts(int owner) { return !closed && owner == generation && validOwner.getAsBoolean(); }

    private void apply(boolean starting, boolean play, long position) {
        applying = true;
        try {
            List<MediaItem> items = new ArrayList<>();
            for (Track track : snapshot.tracks) items.add(mediaItem.apply(track));
            player.setShuffleModeEnabled(false); player.setRepeatMode(Player.REPEAT_MODE_OFF);
            if (snapshot.current == null) {
                player.pause(); player.clearMediaItems(); status = "В библиотеке пока нет треков";
                waitingEnd = false; return;
            }
            boolean retain = !starting && PlaybackQueueUpdater.retainCurrent(player, items);
            if (!retain) {
                boolean resume = starting ? play : player.getPlayWhenReady();
                player.setMediaItems(items, 0, Math.max(0, position));
                player.prepare(); player.setPlayWhenReady(resume);
                waitingEnd = false;
            }
        } finally { applying = false; }
    }

    private void persist() {
        if (snapshot == null || closed || !validOwner.getAsBoolean()) return;
        MediaItem item = player.getCurrentMediaItem();
        // Save only a cursor acknowledged by the server; a late ack must not attach an old position.
        if (item == null || snapshot.current == null || !item.mediaId.equals(snapshot.current.id)) return;
        preferences.edit().putString("snapshot", snapshot.json.toString()).putString("track", item.mediaId)
                .putLong("position", Math.max(0, player.getCurrentPosition())).apply();
    }

    private void terminal(String message) {
        stop(); status = message;
    }

    void detach() {
        generation++; handler.removeCallbacks(retry);
        java.util.function.Consumer<Boolean> navigation = navigationCompletion;
        java.util.function.Consumer<Boolean> attach = attachCompletion;
        snapshot = null; pendingKind = null; pendingBody = null; inFlight = false;
        transitions.clear(); waitingEnd = false; status = "";
        navigationCompletion = null; attachCompletion = null; attachTrackId = null;
        preferences.edit().clear().apply();
        if (navigation != null) navigation.accept(false);
        if (attach != null) attach.accept(false);
    }

    void stop() {
        java.util.function.Consumer<Boolean> navigation = navigationCompletion;
        java.util.function.Consumer<Boolean> attach = attachCompletion;
        generation++; handler.removeCallbacks(retry);
        boolean owned = snapshot != null;
        snapshot = null; pendingKind = null; pendingBody = null; inFlight = false;
        transitions.clear(); waitingEnd = false; status = "";
        navigationCompletion = null; attachCompletion = null;
        preferences.edit().clear().apply();
        if (navigation != null) navigation.accept(false);
        if (attach != null) attach.accept(false);
        if (owned) { applying = true; try { player.pause(); player.clearMediaItems(); } finally { applying = false; } }
    }

    @Override public void close() {
        persist(); closed = true; generation++;
        handler.removeCallbacksAndMessages(null); player.removeListener(listener);
    }
}
