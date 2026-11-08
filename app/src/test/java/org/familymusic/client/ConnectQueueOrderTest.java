package org.familymusic.client;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertArrayEquals;

import java.util.Arrays;
import java.util.List;
import org.json.JSONObject;
import org.junit.Test;

public class ConnectQueueOrderTest {
    @Test public void shufflePermutationSurvivesHandoffAndMissingTracks(){
        assertArrayEquals(new int[]{2,0,1},ConnectQueueOrder.permutation(Arrays.asList("a","c","d"),Arrays.asList("d","a","missing","c","d")));
    }
    @Test public void freshShuffleIncludesEveryTrackOnceAndStartsAtSelected() {
        List<String> ids = Arrays.asList("a", "b", "c", "d", "e", "b");
        List<String> order = ConnectQueueOrder.shuffled(ids, "c", new java.util.Random(42));
        assertEquals("c", order.get(0));
        assertEquals(5, order.size());
        assertEquals(new java.util.HashSet<>(ids), new java.util.HashSet<>(order));
        assertEquals(ids, Arrays.asList("a", "b", "c", "d", "e", "b"));
    }

    private static Track track(String id) throws Exception {
        return new Track(new JSONObject().put("id", id).put("title", id));
    }

    @Test
    public void restoresAuthoritativeConnectOrder() throws Exception {
        List<Track> ordered = ConnectQueueOrder.restore(
                Arrays.asList("a", "b", "c"),
                Arrays.asList(track("c"), track("a"), track("b")));

        assertEquals(Arrays.asList("a", "b", "c"),
                Arrays.asList(ordered.get(0).id, ordered.get(1).id, ordered.get(2).id));
    }

    @Test
    public void ignoresMissingAndDuplicateIds() throws Exception {
        List<Track> ordered = ConnectQueueOrder.restore(
                Arrays.asList("a", "missing", "a", "b"),
                Arrays.asList(track("b"), track("a"), track("a")));

        assertEquals(2, ordered.size());
        assertEquals("a", ordered.get(0).id);
        assertEquals("b", ordered.get(1).id);
    }
}
