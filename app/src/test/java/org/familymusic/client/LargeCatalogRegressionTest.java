package org.familymusic.client;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

/** Functional/complexity guard, deliberately not a device timing benchmark. */
public class LargeCatalogRegressionTest {
    @Test public void tenThousandTracksStayPaged() throws Exception { catalog(10_000); }
    @Test public void thirtyThousandTracksStayPaged() throws Exception { catalog(30_000); }

    private void catalog(int total) throws Exception {
        ListControllerTest.Harness h = new ListControllerTest.Harness();
        h.load("all");
        assertEquals(1, h.paths.size());
        for (int offset = 0; offset < total; offset += 100) {
            int page = offset / 100;
            if (offset > 0) h.list.next();
            for (int scroll = 0; scroll < 10; scroll++) h.list.next();
            assertEquals(page + 1, h.paths.size());
            assertEquals("/all?offset=" + offset + "&limit=100", h.paths.get(page));
            String[] ids = new String[Math.min(100, total - offset)];
            for (int i = 0; i < ids.length; i++) ids[i] = "track-" + (offset + i);
            h.page(page, total, ids);
            assertEquals(offset + ids.length, h.visible.size());
        }
        h.list.next();
        assertEquals(total / 100, h.paths.size());
        assertEquals(total, new HashSet<>(h.visible).size());
        assertEquals("track-0", h.visible.get(0));
        assertEquals("track-" + (total - 1), h.visible.get(total - 1));
        assertFalse(h.list.hasMore());assertEquals(0, h.errors);
        h.list.close();
    }

    private static final class Counted<T> extends AbstractList<T> {
        final List<T> values; int reads;
        Counted(List<T> values) { this.values = values; }
        public int size() { return values.size(); }
        public T get(int index) { reads++; return values.get(index); }
    }

    @Test public void thirtyThousandQueueIdsRestoreAndShuffleWithoutQuadraticListReads() throws Exception {
        int count = 30_000;
        List<String> original = new ArrayList<>(), reversed = new ArrayList<>();
        List<Track> tracks = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            original.add("track-" + i);reversed.add("track-" + (count - i - 1));
            tracks.add(new Track(new JSONObject().put("id", "track-" + i).put("title", "Тест " + i)));
        }
        Counted<String> ids = new Counted<>(original), requested = new Counted<>(reversed);
        int[] permutation = ConnectQueueOrder.permutation(ids, requested);
        assertEquals(count, permutation.length);
        for (int i = 0; i < count; i++) assertEquals(count - i - 1, permutation[i]);
        assertTrue("Permutation list reads must remain linear", ids.reads + requested.reads <= count * 3);
        Counted<Track> resolved = new Counted<>(tracks);requested.reads = 0;
        List<Track> restored = ConnectQueueOrder.restore(requested, resolved);
        assertEquals(count, restored.size());
        for (int i = 0; i < count; i++) assertEquals(reversed.get(i), restored.get(i).id);
        assertTrue("Restore list reads must remain linear", resolved.reads + requested.reads <= count * 3);
    }
}
