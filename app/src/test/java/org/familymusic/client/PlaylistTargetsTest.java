package org.familymusic.client;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class PlaylistTargetsTest {
    @Test public void preservesOrderAndIdentityWhenTitlesMatch() throws Exception {
        PlaylistTargets targets = new PlaylistTargets(new JSONArray()
                .put(new JSONObject().put("id", "one").put("title", "Избранное"))
                .put(new JSONObject().put("id", "two").put("title", "Избранное")));
        assertArrayEquals(new String[]{"Избранное", "Избранное"}, targets.labels());
        assertEquals("one", targets.get(0).id);
        assertEquals("two", targets.get(1).id);
    }

    @Test public void snapshotDoesNotRetainMutableSourceOrExposeMutableList() throws Exception {
        JSONObject item = new JSONObject().put("id", "one").put("title", "Первый");
        JSONArray source = new JSONArray().put(item);
        PlaylistTargets targets = new PlaylistTargets(source);
        item.put("id", "different").put("title", "Другой");
        source.put(new JSONObject().put("id", "two"));
        targets.labels()[0] = "Изменено";
        assertEquals("one", targets.get(0).id);
        assertArrayEquals(new String[]{"Первый"}, targets.labels());
        assertThrows(UnsupportedOperationException.class, () -> targets.items.clear());
    }

    @Test public void handlesMissingAndMalformedEntriesWithoutShiftingIdentities() throws Exception {
        assertTrue(new PlaylistTargets(null).isEmpty());
        assertTrue(new PlaylistTargets(new JSONArray().put(JSONObject.NULL).put("invalid")).isEmpty());
        PlaylistTargets targets = new PlaylistTargets(new JSONArray().put(JSONObject.NULL)
                .put(new JSONObject().put("id", "valid").put("title", "Цель")));
        assertEquals("valid", targets.get(0).id);
        assertArrayEquals(new String[]{"Цель"}, targets.labels());
    }
}
