package org.familymusic.client;

import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/** Restoring a snapshot never implies starting playback. */
final class PlaybackRestorePlan {
    final List<Track> tracks;
    final int index;
    final long positionMs;
    final String source;

    PlaybackRestorePlan(JSONObject saved, List<Track> resolved) {
        JSONArray queue = saved.optJSONArray("queue");
        List<String> ids = new ArrayList<>();
        if (queue != null) for (int i = 0; i < queue.length(); i++) ids.add(queue.optString(i));
        tracks = ConnectQueueOrder.restore(ids, resolved);
        String current = saved.optString("track_id", "");
        int selected = -1;
        for (int i = 0; i < tracks.size(); i++) if (tracks.get(i).id.equals(current)) { selected = i; break; }
        index = Math.max(0, selected);
        double seconds = saved.optDouble("position_seconds", 0);
        double milliseconds = selected < 0 || !Double.isFinite(seconds) ? 0 : Math.max(0, seconds) * 1000;
        if (selected >= 0 && tracks.get(selected).durationSeconds > 0)
            milliseconds = Math.min(milliseconds, tracks.get(selected).durationSeconds * 1000);
        positionMs = Math.round(Math.min(Long.MAX_VALUE, milliseconds));
        source = saved.optString("queue_source", "Очередь");
    }
}
