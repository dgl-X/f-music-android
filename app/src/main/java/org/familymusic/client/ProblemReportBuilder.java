package org.familymusic.client;

import android.content.Context;
import android.os.Build;
import androidx.media3.common.MediaItem;
import org.json.JSONObject;

/** Builds the existing diagnostic payload; does not send it or retain player state. */
final class ProblemReportBuilder {
    private final Context context;
    private final AppSettings settings;
    private final OfflineStore offline;
    private final SmartCacheCatalog smartCacheCatalog;

    ProblemReportBuilder(Context context, AppSettings settings, OfflineStore offline, SmartCacheCatalog smartCacheCatalog) {
        this.context = context;
        this.settings = settings;
        this.offline = offline;
        this.smartCacheCatalog = smartCacheCatalog;
    }

    JSONObject build(String description, androidx.media3.common.Player controller, Track track,
            String queueSource, boolean wifi, ConnectManager connectManager) {
        return build(description, controller, track, queueSource, wifi, connectManager, null);
    }

    JSONObject build(String description, androidx.media3.common.Player controller, Track track,
            String queueSource, boolean wifi, ConnectManager connectManager, JSONObject remoteState) {
        JSONObject report = new JSONObject(), details = new JSONObject();
        try {
            String version = context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName;
            report.put("description", description); report.put("app_version", version);
            report.put("device", Build.MANUFACTURER + " " + Build.MODEL); report.put("android_version", "Android " + Build.VERSION.RELEASE + " (SDK " + Build.VERSION.SDK_INT + ")");
            MediaItem currentItem = controller == null ? null : controller.getCurrentMediaItem();
            details.put("track", trackState(currentItem, track));
            JSONObject player = new JSONObject();
            if (controller != null) player.put("state", controller.getPlaybackState()).put("playing", controller.isPlaying()).put("play_when_ready", controller.getPlayWhenReady())
                    .put("position_ms", controller.getCurrentPosition()).put("duration_ms", controller.getDuration()).put("buffered_ms", controller.getBufferedPosition());
            details.put("player", player);
            details.put("session",DiagnosticLog.session());
            details.put("media",PlaybackService.diagnostics());
            JSONObject queue = new JSONObject();
            if (controller != null) queue.put("source", queueSource).put("count", controller.getMediaItemCount()).put("index", controller.getCurrentMediaItemIndex())
                    .put("shuffle", controller.getShuffleModeEnabled()).put("repeat", controller.getRepeatMode()).put("has_next", controller.hasNextMediaItem());
            details.put("playback_scope", "local");
            details.put("queue", queue);
            if (remoteState != null) applyRemoteState(details, remoteState, track);
            details.put("network", new JSONObject().put("transport", wifi ? "wifi" : "mobile_or_other"));
            PlaybackCache playbackCache = PlaybackCache.get(context);
            SmartCacheStats cacheStats = new SmartCacheStats(context);
            JSONObject smartCache = new JSONObject()
                    .put("enabled", settings.smartCacheEnabled())
                    .put("wifi_only", settings.smartCacheWifiOnly())
                    .put("depth", settings.smartCacheDepth())
                    .put("limit_bytes", settings.cacheBytes())
                    .put("used_bytes", playbackCache.sizeBytes())
                    .put("complete_versions", playbackCache.completeTrackCount())
                    .put("catalog_available", smartCacheCatalog.lastAvailableCount())
                    .put("meaningful_listens", cacheStats.meaningfulListens())
                    .put("cache_hits", cacheStats.cacheHits())
                    .put("offline_skips", cacheStats.offlineSkips())
                    .put("offline_stops", cacheStats.offlineStops())
                    .put("current_fully_cached", currentItem != null && playbackCache.isFullyAvailable(currentItem));
            details.put("smart_cache", smartCache);
            details.put("storage", new JSONObject().put("cache_bytes", playbackCache.sizeBytes()).put("offline_bytes", offline.sizeBytes()));
            if(connectManager!=null)details.put("connect",connectManager.diagnostics());
            details.put("events", DiagnosticLog.snapshot(context)); report.put("details", details);
        } catch (Exception error) { DiagnosticLog.add(context, "report build error=" + error.getMessage()); }
        return report;
    }

    /** Remote presentation is authoritative; keep the phone's queue separately for diagnosis. */
    static void applyRemoteState(JSONObject details, JSONObject remote, Track track) throws org.json.JSONException {
        details.put("playback_scope", "connect_remote");
        details.put("local_player", details.optJSONObject("player"));
        details.put("local_queue", details.optJSONObject("queue"));
        String id = remote.optString("track_id", "");
        JSONObject remoteTrack = new JSONObject().put("id", id);
        if (track != null && id.equals(track.id)) remoteTrack.put("title", track.title).put("artist", track.artist)
                .put("server_duration_seconds", track.durationSeconds);
        details.put("track", remoteTrack);
        details.put("player", new JSONObject().put("playing", remote.optBoolean("is_playing", remote.optBoolean("playing")))
                .put("play_when_ready", remote.optBoolean("playing")).put("buffering", remote.optBoolean("buffering"))
                .put("position_ms", Math.round(Math.max(0, remote.optDouble("position_seconds", 0)) * 1000))
                .put("duration_ms", Math.round(Math.max(0, remote.optDouble("duration_seconds", 0)) * 1000))
                .put("playback_status", remote.optString("playback_status", "unknown")));
        org.json.JSONArray ids = remote.optJSONArray("queue"), order = remote.optJSONArray("shuffle_order");
        int index = -1;
        if (ids != null) for (int i = 0; i < ids.length(); i++) if (id.equals(ids.optString(i))) { index = i; break; }
        details.put("queue", new JSONObject().put("source", remote.optString("queue_source", ""))
                .put("count", ids == null ? 0 : ids.length()).put("index", index)
                .put("shuffle", remote.optBoolean("shuffle"))
                .put("repeat", "one".equals(remote.optString("repeat_mode")) ? 1 : "all".equals(remote.optString("repeat_mode")) ? 2 : 0)
                .put("repeat_mode", remote.optString("repeat_mode", "off"))
                .put("shuffle_order_count", order == null ? 0 : order.length())
                .put("playback_epoch", remote.optLong("playback_epoch")));
    }

    static JSONObject trackState(MediaItem item, Track track) throws org.json.JSONException {
        JSONObject state = new JSONObject();
        if (item != null) {
            state.put("id", item.mediaId);
            state.put("title", String.valueOf(item.mediaMetadata.title == null ? "" : item.mediaMetadata.title));
            state.put("artist", String.valueOf(item.mediaMetadata.artist == null ? "" : item.mediaMetadata.artist));
        }
        if (track != null) state.put("server_duration_seconds", track.durationSeconds);
        else if (item != null && item.mediaMetadata.extras != null)
            state.put("server_duration_seconds", item.mediaMetadata.extras.getLong("server_duration_ms", 0) / 1000.0);
        return state;
    }
}
