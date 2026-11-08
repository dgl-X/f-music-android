package org.familymusic.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.json.JSONObject;

/** Serial, non-retrying mutations. The caller supplies session-guarded UI callbacks. */
final class TrackBatchActions {
    interface Transport {
        void post(String path, JSONObject body, ApiClient.Callback callback);
        void delete(String path, ApiClient.Callback callback);
    }
    interface Completion { void finish(int succeeded, int failed); }
    private interface Submit { void send(Track track, ApiClient.Callback callback); }
    private final Transport transport;

    TrackBatchActions(Transport transport) { this.transport = transport; }

    void addToPlaylist(String playlistId, List<Track> tracks, Completion completion) {
        new Batch(tracks, (track, callback) -> {
            PlaylistTrackRequest request = PlaylistTrackRequest.add(playlistId, track);
            transport.post(request.path, request.body(), callback);
        }, track -> {}, completion).drain();
    }

    void delete(List<Track> tracks, Consumer<Track> deleted, Completion completion) {
        new Batch(tracks, (track, callback) -> transport.delete("/tracks/" + track.id, callback),
                deleted, completion).drain();
    }

    private static final class Batch {
        private final List<Track> tracks;
        private final Submit submit;
        private final Consumer<Track> success;
        private final Completion completion;
        private int index, succeeded, failed;
        private boolean draining, pending, finished;

        Batch(List<Track> tracks, Submit submit, Consumer<Track> success, Completion completion) {
            this.tracks = new ArrayList<>(tracks);
            this.submit = submit;
            this.success = success;
            this.completion = completion;
        }

        void drain() {
            if (draining || finished) return;
            draining = true;
            try {
                while (!pending && index < tracks.size()) {
                    Track track = tracks.get(index++);
                    pending = true;
                    submit.send(track, new ApiClient.Callback() {
                        private boolean delivered;
                        public void success(JSONObject result) { done(true); }
                        public void failure(String message) { done(false); }
                        private void done(boolean ok) {
                            if (delivered) return;
                            delivered = true;
                            if (ok) { succeeded++; success.accept(track); } else failed++;
                            pending = false;
                            drain();
                        }
                    });
                }
                if (!pending && index == tracks.size()) {
                    finished = true;
                    completion.finish(succeeded, failed);
                }
            } finally { draining = false; }
        }
    }
}
