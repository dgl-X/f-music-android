package org.familymusic.client;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import org.json.JSONArray;
import org.json.JSONObject;

/** Latest-only metadata conversion. Never accesses a Player or changes its queue. */
final class TrackPreparation implements AutoCloseable {
    private final ExecutorService worker;
    private final Consumer<Runnable> main;
    private final AtomicLong revision = new AtomicLong();
    private Future<?> pending;
    private volatile boolean closed;

    TrackPreparation(Consumer<Runnable> main) {
        this(new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(1),
                runnable -> new Thread(runnable, "fm-track-preparation")), main);
    }

    TrackPreparation(ExecutorService worker, Consumer<Runnable> main) { this.worker = worker; this.main = main; }

    synchronized void prepare(JSONObject json, BooleanSupplier ownerValid, Consumer<List<Track>> ready, Consumer<String> failed) {
        if (closed) return;
        cancel();
        long token = revision.get();
        try {
            pending = worker.submit(() -> {
                List<Track> tracks = new ArrayList<>();
                try {
                    // The response is owned by this task and must not be mutated by its caller.
                    JSONArray items = json.optJSONArray("items");
                    if (items != null) for (int i = 0; i < items.length(); i++) {
                        if (closed || token != revision.get() || Thread.currentThread().isInterrupted()) return;
                        JSONObject item = items.optJSONObject(i);
                        if (item != null) tracks.add(new Track(item));
                    }
                } catch (RuntimeException error) {
                    deliver(token, ownerValid, () -> failed.accept("Не удалось подготовить очередь")); return;
                }
                deliver(token, ownerValid, () -> ready.accept(tracks));
            });
        } catch (RejectedExecutionException error) {
            deliver(token, ownerValid, () -> failed.accept("Подготовка очереди недоступна"));
        }
    }

    private void deliver(long token, BooleanSupplier ownerValid, Runnable result) {
        if (closed || token != revision.get()) return;
        main.accept(() -> { if (!closed && token == revision.get() && ownerValid.getAsBoolean()) result.run(); });
    }

    synchronized void cancel() {
        revision.incrementAndGet();
        if (pending != null) { pending.cancel(true); pending = null; }
        if (worker instanceof ThreadPoolExecutor pool) pool.purge();
    }

    public synchronized void close() { if (!closed) { closed = true; cancel(); worker.shutdownNow(); } }
}
