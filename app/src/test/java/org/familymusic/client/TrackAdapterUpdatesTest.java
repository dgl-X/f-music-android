package org.familymusic.client;

import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = android.app.Application.class)
public class TrackAdapterUpdatesTest {
    private Track track(String id, boolean remote, String ref) throws Exception {
        return new Track(new JSONObject().put("id", id).put("remote", remote).put("remote_ref", ref));
    }

    @Test public void missingTrackDoesNotUpdateUnrelatedRow() throws Exception {
        TrackAdapter adapter = new TrackAdapter(null, null, null);
        Track other = track("other", false, "");
        adapter.setTracks(List.of(other));
        List<Integer> changed = observe(adapter);
        adapter.updateTrack(track("missing", false, ""), visible -> fail("Missing row updated"));
        assertTrue(changed.isEmpty());
    }

    @Test public void remoteReferenceAndLocalOriginRemainDistinct() throws Exception {
        TrackAdapter adapter = new TrackAdapter(null, null, null);
        Track local = track("same", false, "");
        adapter.setTracks(List.of(local));
        List<Integer> changed = observe(adapter);
        adapter.updateTrack(track("same", true, "node-a/song"), visible -> fail("Local row mistaken for remote"));
        Track remote = track("same", true, "node-b/song");
        adapter.setTracks(List.of(remote));
        adapter.updateTrack(track("same", true, "node-a/song"), visible -> fail("Different node updated"));
        assertTrue(changed.isEmpty());
        adapter.updateTrack(track("same", true, "node-b/song"), visible -> visible.liked = true);
        assertTrue(remote.liked);
        assertEquals(List.of(0), changed);
    }

    @Test public void playingTrackUpdatesRowsOnlyWhenStateChanges() throws Exception {
        TrackAdapter adapter = new TrackAdapter(null, null, null);
        adapter.setTracks(List.of(track("one", false, ""), track("two", false, "")));
        List<Integer> changed = observe(adapter);
        adapter.setPlaying("one", true);
        assertEquals(List.of(0), changed);
        adapter.setPlaying("one", true);
        assertEquals(List.of(0), changed);
        adapter.setPlaying("two", false);
        assertEquals(List.of(0, 0, 1), changed);
    }

    private List<Integer> observe(TrackAdapter adapter) {
        List<Integer> changed = new ArrayList<>();
        adapter.registerAdapterDataObserver(new RecyclerView.AdapterDataObserver() {
            @Override public void onItemRangeChanged(int start, int count, Object payload) { changed.add(start); }
        });
        return changed;
    }
}
