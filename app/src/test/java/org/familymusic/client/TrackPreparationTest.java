package org.familymusic.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.TimeUnit;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class TrackPreparationTest {
    @Test public void queueGuardRejectsReplacedPlayerSessionGenerationAndRemoteMode() {
        Object player = new Object();
        QueuePreparationGuard guard = new QueuePreparationGuard(player, "https://music.example.com", "session-a", 4);
        assertTrue(guard.accepts(player, "https://music.example.com", "session-a", 4, false));
        assertFalse(guard.accepts(new Object(), "https://music.example.com", "session-a", 4, false));
        assertFalse(guard.accepts(player, "https://other.example.com", "session-a", 4, false));
        assertFalse(guard.accepts(player, "https://music.example.com", "session-b", 4, false));
        assertFalse(guard.accepts(player, "https://music.example.com", "session-a", 5, false));
        assertFalse(guard.accepts(player, "https://music.example.com", "session-a", 4, true));
        assertFalse(new QueuePreparationGuard(null, "origin", "cookie", 4).accepts(null, "origin", "cookie", 4, false));
    }
    @Test public void remoteQueuePreparationAcceptsOnlyTheOriginalDeviceAndEpoch() {
        Object player = new Object();
        QueuePreparationGuard remote = new QueuePreparationGuard(player, "origin", "cookie", 4, "web", 12);
        assertTrue(remote.accepts(player, "origin", "cookie", 4, false, "web", 12));
        assertFalse(remote.accepts(player, "origin", "cookie", 4, false, "other-web", 12));
        assertFalse(remote.accepts(player, "origin", "cookie", 4, false, "web", 13));
        assertFalse(remote.accepts(player, "origin", "cookie", 4, false, "", 0));
        assertFalse(remote.accepts(player, "origin", "cookie", 5, false, "web", 12));
        assertFalse(remote.accepts(player, "origin", "cookie", 4, true, "web", 12));
        assertTrue(new QueuePreparationGuard(null, "origin", "cookie", 4, "web", 12)
                .accepts(null, "origin", "cookie", 4, false, "web", 12));
        QueuePreparationGuard local = new QueuePreparationGuard(player, "origin", "cookie", 4);
        assertFalse(local.accepts(player, "origin", "cookie", 4, false, "web", 12));
    }

    private static final class Worker extends AbstractExecutorService {
        final ArrayDeque<Runnable> tasks = new ArrayDeque<>(); boolean stopped;
        public void execute(Runnable task) { if (stopped) throw new java.util.concurrent.RejectedExecutionException(); tasks.add(task); }
        void runNext() { tasks.remove().run(); }
        public void shutdown() { stopped = true; }
        public List<Runnable> shutdownNow() { stopped = true; List<Runnable> old = new ArrayList<>(tasks);tasks.clear();return old; }
        public boolean isShutdown() { return stopped; }
        public boolean isTerminated() { return stopped && tasks.isEmpty(); }
        public boolean awaitTermination(long timeout, TimeUnit unit) { return isTerminated(); }
    }

    private JSONObject response(String... ids) throws Exception {
        JSONArray items = new JSONArray();
        for (String id : ids) items.put(new JSONObject().put("id", id).put("title", id));
        return new JSONObject().put("items", items);
    }

    @Test public void convertsOnWorkerAndDeliversOnlyThroughMainDispatcher() throws Exception {
        Worker worker = new Worker();ArrayDeque<Runnable> main = new ArrayDeque<>();
        try (TrackPreparation preparation = new TrackPreparation(worker, main::add)) {
            int[] reads = {0}, deliveries = {0};
            JSONArray items = new JSONArray() { @Override public JSONObject optJSONObject(int index) { reads[0]++;return super.optJSONObject(index); } };
            for (int i = 0; i < 10_000; i++) items.put(new JSONObject().put("id", "track-" + i));
            preparation.prepare(new JSONObject().put("items", items), () -> true, tracks -> {
                assertEquals(10_000, tracks.size());assertEquals("track-9999", tracks.get(9999).id);deliveries[0]++;
            }, message -> fail(message));
            assertEquals(0, reads[0]);assertEquals(0, deliveries[0]);
            worker.runNext();assertEquals(10_000, reads[0]);assertEquals(0, deliveries[0]);
            main.remove().run();assertEquals(1, deliveries[0]);
        }
    }

    @Test public void newerSelectionDropsEvenAnAlreadyQueuedOldUiResult() throws Exception {
        Worker worker = new Worker();ArrayDeque<Runnable> main = new ArrayDeque<>();List<String> received = new ArrayList<>();
        try (TrackPreparation preparation = new TrackPreparation(worker, main::add)) {
            preparation.prepare(response("old"), () -> true, tracks -> received.add(tracks.get(0).id), message -> fail(message));
            worker.runNext();
            preparation.prepare(response("new"), () -> true, tracks -> received.add(tracks.get(0).id), message -> fail(message));
            worker.runNext();while (!main.isEmpty()) main.remove().run();
            assertEquals(List.of("new"), received);
        }
    }

    @Test public void supersededQueuedWorkIsNotConverted() throws Exception {
        Worker worker = new Worker();ArrayDeque<Runnable> main = new ArrayDeque<>();
        try (TrackPreparation preparation = new TrackPreparation(worker, main::add)) {
            JSONArray broken = new JSONArray() { @Override public JSONObject optJSONObject(int index) { fail("Cancelled input was read");return null; } };
            broken.put(new JSONObject());
            preparation.prepare(new JSONObject().put("items", broken), () -> true, tracks -> fail("Old delivery"), message -> fail(message));
            preparation.prepare(response("new"), () -> true, tracks -> {}, message -> fail(message));
            worker.runNext();assertTrue(main.isEmpty());worker.runNext();assertEquals(1, main.size());
        }
    }

    @Test public void ownerChangeAndCloseSuppressLateDelivery() throws Exception {
        for (boolean close : List.of(false, true)) {
            Worker worker = new Worker();ArrayDeque<Runnable> main = new ArrayDeque<>();boolean[] valid = {true};
            TrackPreparation preparation = new TrackPreparation(worker, main::add);
            preparation.prepare(response("old"), () -> valid[0], tracks -> fail("Stale owner"), message -> fail(message));
            worker.runNext();if (close) preparation.close();else valid[0] = false;
            main.remove().run();preparation.close();assertTrue(worker.stopped);
        }
    }

    @Test public void malformedEntryIsSkippedAndRejectedExecutorReportsOneFailure() throws Exception {
        Worker worker = new Worker();ArrayDeque<Runnable> main = new ArrayDeque<>();int[] failures = {0};
        try (TrackPreparation preparation = new TrackPreparation(worker, main::add)) {
            preparation.prepare(new JSONObject().put("items", new JSONArray().put(JSONObject.NULL).put(new JSONObject().put("id", "one"))),
                    () -> true, tracks -> assertEquals(1, tracks.size()), message -> fail(message));
            worker.runNext();main.remove().run();worker.shutdown();
            preparation.prepare(response("two"), () -> true, tracks -> fail("Rejected work"), message -> failures[0]++);
            main.remove().run();assertEquals(1, failures[0]);
        }
    }

    @Test public void cancelInterruptsAnActiveConversionBeforeReadingTheWholeCatalog() throws Exception {
        var worker = java.util.concurrent.Executors.newSingleThreadExecutor();
        var main = new java.util.concurrent.ConcurrentLinkedQueue<Runnable>();
        var entered = new java.util.concurrent.CountDownLatch(1);
        var release = new java.util.concurrent.CountDownLatch(1);
        var reads = new java.util.concurrent.atomic.AtomicInteger();
        try (TrackPreparation preparation = new TrackPreparation(worker, main::add)) {
            JSONArray items = new JSONArray() {
                @Override public JSONObject optJSONObject(int index) {
                    reads.incrementAndGet();entered.countDown();
                    try { release.await(5, TimeUnit.SECONDS); }
                    catch (InterruptedException expected) { Thread.currentThread().interrupt(); }
                    return super.optJSONObject(index);
                }
            };
            for (int i = 0; i < 100; i++) items.put(new JSONObject().put("id", "track-" + i));
            preparation.prepare(new JSONObject().put("items", items), () -> true, tracks -> fail("Cancelled delivery"), message -> fail(message));
            assertTrue(entered.await(5, TimeUnit.SECONDS));
            preparation.cancel();release.countDown();
            worker.submit(() -> {}).get(5, TimeUnit.SECONDS);
            assertEquals(1, reads.get());assertTrue(main.isEmpty());
        } finally { release.countDown();worker.shutdownNow(); }
    }

    @Test public void conversionExceptionProducesOneSafeFailure() throws Exception {
        Worker worker = new Worker();ArrayDeque<Runnable> main = new ArrayDeque<>();int[] failures = {0};
        try (TrackPreparation preparation = new TrackPreparation(worker, main::add)) {
            JSONArray broken = new JSONArray() {
                @Override public JSONObject optJSONObject(int index) { throw new IllegalStateException("Private fixture data"); }
            };
            broken.put(new JSONObject());
            preparation.prepare(new JSONObject().put("items", broken), () -> true, tracks -> fail("Broken data"), message -> {
                assertEquals("Не удалось подготовить очередь", message);failures[0]++;
            });
            worker.runNext();main.remove().run();assertEquals(1, failures[0]);assertTrue(main.isEmpty());
        }
    }
}
