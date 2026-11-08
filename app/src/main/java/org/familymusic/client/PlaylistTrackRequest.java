package org.familymusic.client;

import android.net.Uri;
import org.json.JSONObject;

/** Shared wire format for playlist membership; sends nothing and owns no session. */
final class PlaylistTrackRequest {
    final String path;
    private final String addedTrackId;

    private PlaylistTrackRequest(String playlistId, Track track, boolean remove) {
        String base = "/playlists/" + playlistId;
        path = track.remote ? base + "/remote?ref=" + Uri.encode(track.remoteRef)
                : base + "/tracks" + (remove ? "/" + track.id : "");
        addedTrackId = !remove && !track.remote ? track.id : null;
    }

    static PlaylistTrackRequest add(String playlistId, Track track) {
        return new PlaylistTrackRequest(playlistId, track, false);
    }

    static PlaylistTrackRequest remove(String playlistId, Track track) {
        return new PlaylistTrackRequest(playlistId, track, true);
    }

    JSONObject body() {
        JSONObject body = new JSONObject();
        try {
            if (addedTrackId != null) body.put("track_id", addedTrackId);
        } catch (org.json.JSONException impossible) { throw new IllegalStateException(impossible); }
        return body;
    }
}
