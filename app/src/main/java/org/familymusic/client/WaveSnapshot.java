package org.familymusic.client;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/** Validated, bounded server snapshot. The library order never reaches Android. */
final class WaveSnapshot {
    final JSONObject json;
    final String id;
    final int revision;
    final Track current;
    final List<Track> tracks = new ArrayList<>();

    WaveSnapshot(JSONObject json) throws Exception {
        if (json == null || !json.has("revision") || json.optInt("revision", -1) < 0
                || !"all".equals(json.optString("source"))) throw new Exception("Некорректная сессия волны");
        id = java.util.UUID.fromString(json.getString("id")).toString();
        revision = json.getInt("revision");
        this.json = new JSONObject(json.toString());
        current = json.optJSONObject("current") == null ? null : new Track(json.getJSONObject("current"));
        if (current != null) add(current);
        JSONArray next = json.optJSONArray("next");
        if (next != null && next.length() > 4) throw new Exception("Слишком большое окно волны");
        if (next != null) for (int index = 0; index < next.length(); index++) add(new Track(next.getJSONObject(index)));
    }

    private void add(Track track) throws Exception {
        if (track.id.isEmpty() || track.remote) throw new Exception("Некорректный трек волны");
        for (Track existing : tracks) if (existing.id.equals(track.id)) return;
        tracks.add(track);
    }
}
