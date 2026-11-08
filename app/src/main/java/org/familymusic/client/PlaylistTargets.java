package org.familymusic.client;

import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/** Immutable playlist identities shared by single-track and batch selection. */
final class PlaylistTargets {
    static final class Target {
        final String id, title;
        Target(String id, String title) { this.id = id; this.title = title; }
    }

    final List<Target> items;

    PlaylistTargets(JSONArray playlists) {
        List<Target> snapshot = new ArrayList<>();
        if (playlists != null) for (int index = 0; index < playlists.length(); index++) {
            JSONObject item = playlists.optJSONObject(index);
            if (item != null) snapshot.add(new Target(item.optString("id"), item.optString("title")));
        }
        items = List.copyOf(snapshot);
    }

    boolean isEmpty() { return items.isEmpty(); }
    Target get(int index) { return items.get(index); }

    String[] labels() {
        String[] labels = new String[items.size()];
        for (int index = 0; index < labels.length; index++) labels[index] = items.get(index).title;
        return labels;
    }
}
