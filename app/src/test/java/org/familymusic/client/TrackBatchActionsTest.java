package org.familymusic.client;

import android.app.Application;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class TrackBatchActionsTest {
    private static final class Transport implements TrackBatchActions.Transport {
        final List<String> paths = new ArrayList<>();
        final List<JSONObject> bodies = new ArrayList<>();
        final List<ApiClient.Callback> callbacks = new ArrayList<>();
        public void post(String path, JSONObject body, ApiClient.Callback callback) {
            paths.add(path); bodies.add(body); callbacks.add(callback);
        }
        public void delete(String path, ApiClient.Callback callback) {
            paths.add(path); callbacks.add(callback);
        }
    }
    private Track track(String id) throws Exception { return new Track(new JSONObject().put("id", id)); }

    @Test public void onlyOneWriteIsInFlightAndFailuresContinueWithoutRetry() throws Exception {
        Transport transport = new Transport(); int[] result = {-1, -1};
        new TrackBatchActions(transport).addToPlaylist("list", List.of(track("a"), track("b")),
                (ok, failed) -> { result[0] = ok; result[1] = failed; });
        assertEquals(1, transport.paths.size());
        assertEquals("a", transport.bodies.get(0).getString("track_id"));
        transport.callbacks.get(0).failure("offline");
        assertEquals(2, transport.paths.size());
        assertEquals("b", transport.bodies.get(1).getString("track_id"));
        transport.callbacks.get(1).success(new JSONObject());
        assertArrayEquals(new int[]{1, 1}, result);
        assertEquals(2, transport.paths.size());
    }

    @Test public void remoteTracksUseEncodedReferenceAndEmptyBody() throws Exception {
        Transport transport = new Transport();
        Track remote = new Track(new JSONObject().put("id", "remote").put("remote", true).put("remote_ref", "fm:node/id?x=1&y=2"));
        new TrackBatchActions(transport).addToPlaylist("list", List.of(remote), (ok, failed) -> {});
        assertEquals("/playlists/list/remote?ref=fm%3Anode%2Fid%3Fx%3D1%26y%3D2", transport.paths.get(0));
        assertEquals(0, transport.bodies.get(0).length());
    }

    @Test public void selectionSnapshotSurvivesCallerClearingTheList() throws Exception {
        Transport transport = new Transport();
        List<Track> selected = new ArrayList<>(List.of(track("a"), track("b")));
        new TrackBatchActions(transport).delete(selected, track -> {}, (ok, failed) -> {});
        selected.clear();
        transport.callbacks.get(0).success(new JSONObject());
        assertEquals(List.of("/tracks/a", "/tracks/b"), transport.paths);
    }

    @Test public void duplicateCallbacksCannotAdvanceOrCompleteTwice() throws Exception {
        Transport transport = new Transport(); int[] finished = {0};
        new TrackBatchActions(transport).delete(List.of(track("a"), track("b")), track -> {}, (ok, failed) -> {
            assertEquals(2, ok); assertEquals(0, failed); finished[0]++;
        });
        transport.callbacks.get(0).success(new JSONObject());
        transport.callbacks.get(0).failure("late");
        transport.callbacks.get(1).success(new JSONObject());
        transport.callbacks.get(1).success(new JSONObject());
        assertEquals(1, finished[0]); assertEquals(2, transport.paths.size());
    }

    @Test public void offlineCleanupRunsOnlyForConfirmedDeletion() throws Exception {
        Transport transport = new Transport(); List<String> deleted = new ArrayList<>();
        new TrackBatchActions(transport).delete(List.of(track("a"), track("b")), track -> deleted.add(track.id), (ok, failed) -> {});
        transport.callbacks.get(0).failure("denied");
        transport.callbacks.get(1).success(new JSONObject());
        assertEquals(List.of("b"), deleted);
    }

    @Test public void synchronousLargeBatchDoesNotRecurseAndEmptyBatchCompletes() throws Exception {
        int[] sent = {0}, completed = {0};
        TrackBatchActions actions = new TrackBatchActions(new TrackBatchActions.Transport() {
            public void post(String path, JSONObject body, ApiClient.Callback callback) { sent[0]++; callback.success(new JSONObject()); }
            public void delete(String path, ApiClient.Callback callback) { sent[0]++; callback.success(new JSONObject()); }
        });
        List<Track> tracks = new ArrayList<>();
        for (int i = 0; i < 5000; i++) tracks.add(track("id-" + i));
        actions.delete(tracks, track -> {}, (ok, failed) -> { assertEquals(5000, ok); assertEquals(0, failed); completed[0]++; });
        actions.addToPlaylist("list", List.of(), (ok, failed) -> { assertEquals(0, ok + failed); completed[0]++; });
        assertEquals(5000, sent[0]); assertEquals(2, completed[0]);
    }
}
