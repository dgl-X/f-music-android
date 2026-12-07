package org.familymusic.client;

import android.os.Handler;
import android.os.Looper;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.common.PlaybackException;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import org.json.JSONArray;
import org.json.JSONObject;

/** External discovery queue owned by the audio service, including screen-off playback. */
final class DiscoveryPlayback implements AutoCloseable {
    private final Player player;
    private final WavePlayback.Transport transport;
    private final Function<Track, MediaItem> media;
    private final BooleanSupplier owner;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final LinkedHashMap<String, Track> tracks = new LinkedHashMap<>();
    private final LinkedHashSet<String> seen = new LinkedHashSet<>();
    private int batch, generation;
    private boolean loading, active, closed;
    private String status = "";
    private final Player.Listener listener = new Player.Listener() {
        @Override public void onMediaItemTransition(MediaItem item, int reason) {
            if (!active) {
                if (loading) stop();
                return;
            }
            if (item == null || !tracks.containsKey(item.mediaId)) { stop(); return; }
            if (player.getMediaItemCount() - player.getCurrentMediaItemIndex() <= 3) fetch(false, 3);
        }
        @Override public void onPlaybackStateChanged(int state) {
            if (active && state == Player.STATE_ENDED) fetch(false, 3);
        }
        @Override public void onPlayerError(PlaybackException error) {
            if (!active) return;
            if (player.hasNextMediaItem()) {
                player.seekToNextMediaItem(); player.prepare(); player.play();
            } else fetch(false, 3);
        }
    };

    DiscoveryPlayback(Player player, WavePlayback.Transport transport, Function<Track, MediaItem> media,
            BooleanSupplier owner) {
        this.player = player; this.transport = transport; this.media = media; this.owner = owner;
        player.addListener(listener);
    }
    boolean active() { return active; }
    boolean loading() { return loading; }
    boolean playing() { return active && player.getPlayWhenReady(); }
    Track current() {
        MediaItem item = player.getCurrentMediaItem();
        return active && item != null ? tracks.get(item.mediaId) : null;
    }
    String status() { return status; }
    Track track(String id) { return tracks.get(id); }
    List<Track> queue() {
        List<Track> result = new ArrayList<>();
        if (!active || closed || !owner.getAsBoolean()) return result;
        for (int i = 0; i < player.getMediaItemCount(); i++) {
            Track track = tracks.get(player.getMediaItemAt(i).mediaId);
            if (track != null) result.add(track);
        }
        return result;
    }

    void select(String id) {
        if (!active || closed || !owner.getAsBoolean() || !tracks.containsKey(id)) return;
        for (int i = 0; i < player.getMediaItemCount(); i++) {
            if (!id.equals(player.getMediaItemAt(i).mediaId)) continue;
            player.seekTo(i, 0);
            if (player.getPlaybackState() == Player.STATE_IDLE || player.getPlayerError() != null) player.prepare();
            player.play();
            return;
        }
    }

    void feedback(Track track, boolean blocked, java.util.function.Consumer<String> completed) {
        if (closed || !owner.getAsBoolean()) { completed.accept("Плеер недоступен"); return; }
        int token = generation;
        JSONObject body = new JSONObject(java.util.Map.of("source_id",track.sourceId,"artist",track.artist,"title",track.title));
        transport.request(blocked ? "POST" : "DELETE", "/discovery-wave/dislike", body, new ApiClient.Callback() {
            public void success(JSONObject result) { handler.post(() -> {
                if (closed || !owner.getAsBoolean()) return;
                if (blocked && active && token == generation) {
                    boolean playing = player.getPlayWhenReady();
                    stop();
                    java.util.Set<String> remove = new java.util.HashSet<>();
                    for (Track item : tracks.values()) if (item.id.equals(track.id) ||
                            item.artist.equalsIgnoreCase(track.artist) && item.title.equalsIgnoreCase(track.title)) remove.add(item.id);
                    for (int i = player.getMediaItemCount()-1; i >= 0; i--) {
                        if (remove.contains(player.getMediaItemAt(i).mediaId)) player.removeMediaItem(i);
                    }
                    tracks.keySet().removeAll(remove);
                    if (player.getMediaItemCount() > 0) {
                        active = true;
                        if (player.getPlaybackState() == Player.STATE_IDLE || player.getPlaybackState() == Player.STATE_ENDED) player.prepare();
                        player.setPlayWhenReady(playing);
                    } else if (playing) fetch(true,8);
                }
                completed.accept("");
            }); }
            public void failure(String message) { handler.post(() -> { if (!closed && owner.getAsBoolean()) completed.accept(message); }); }
        });
    }

    void start() {
        if (closed) return;
        if (loading) {
            if (active && player.getPlayWhenReady()) player.pause();
            return;
        }
        if (active && player.getPlaybackState() != Player.STATE_ENDED && player.getPlaybackState() != Player.STATE_IDLE) {
            if (player.getPlayWhenReady()) player.pause(); else player.play();
            return;
        }
        fetch(!active, 8);
    }
    private void fetch(boolean first, int attempts) {
        if (closed || loading || !owner.getAsBoolean()) return;
        loading = true; status = "Ищем музыку…";
        int token = generation;
        MediaItem expected = player.getCurrentMediaItem();
        JSONObject body = new JSONObject();
        try { body.put("excluded", new JSONArray(seen)); body.put("batch_number", batch++); }
        catch (Exception error) { loading = false; return; }
        transport.request("POST", "/discovery-wave/batch", body, new ApiClient.Callback() {
            public void success(JSONObject json) { handler.post(() -> {
                if (closed || token != generation) return;
                loading = false;
                if (!owner.getAsBoolean()) { stop(); return; }
                if (first && !java.util.Objects.equals(expected,player.getCurrentMediaItem())) { status = "Выбран другой трек. Повтори запуск открытий."; return; }
                List<Track> added = new ArrayList<>();
                JSONArray items = json.optJSONArray("items");
                for (int i = 0; items != null && i < items.length(); i++) {
                    JSONObject item = items.optJSONObject(i);
                    if (item == null || !item.optBoolean("discovery_external")) continue;
                    Track track = new Track(item);
                    if (!track.id.matches("hitmos:\\d+") || seen.contains(track.id)) continue;
                    tracks.put(track.id, track); seen.add(track.id); added.add(track);
                }
                while (seen.size() > 250) seen.remove(seen.iterator().next());
                if (added.isEmpty()) {
                    if (attempts > 1) { fetch(first, attempts - 1); return; }
                    status = "Пока нет новых совпадений. Нажми «Поискать ещё», чтобы продолжить.";
                    return;
                }
                List<MediaItem> queue = new ArrayList<>();
                for (Track track : added) queue.add(media.apply(track));
                if (first) {
                    PlaybackService.stopWave();
                    active = true;
                    player.setShuffleModeEnabled(false); player.setRepeatMode(Player.REPEAT_MODE_OFF);
                    player.setMediaItems(queue); player.prepare(); player.play();
                } else {
                    int size = player.getMediaItemCount();
                    boolean ended = player.getPlaybackState() == Player.STATE_ENDED || player.getPlayerError() != null;
                    player.addMediaItems(queue);
                    boolean resume = player.getPlayWhenReady();
                    if (ended) {
                        player.seekTo(size, 0);
                        player.prepare();
                        player.setPlayWhenReady(resume);
                    }
                    int remove = Math.max(0,player.getCurrentMediaItemIndex()-20);
                    if (remove > 0) player.removeMediaItems(0,remove);
                    java.util.Set<String> queued = new java.util.HashSet<>();
                    for (int i=0;i<player.getMediaItemCount();i++) queued.add(player.getMediaItemAt(i).mediaId);
                    tracks.keySet().retainAll(queued);
                }
                status = "";
            }); }
            public void failure(String message) { handler.post(() -> {
                if (closed || token != generation) return;
                loading = false; status = message;
            }); }
        });
    }
    void stop() { generation++; active = false; loading = false; }
    @Override public void close() { stop(); closed = true; handler.removeCallbacksAndMessages(null); player.removeListener(listener); }
}
