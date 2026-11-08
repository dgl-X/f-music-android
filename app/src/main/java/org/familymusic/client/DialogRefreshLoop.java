package org.familymusic.client;

import android.os.Handler;
import android.os.Looper;
import java.util.function.BooleanSupplier;

/** One coalesced UI refresh chain per dialog. Does not own stores or network requests. */
final class DialogRefreshLoop implements AutoCloseable {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final BooleanSupplier visible;
    private final Runnable tick = this::runNow;
    private Runnable render;
    private boolean closed;

    DialogRefreshLoop(BooleanSupplier visible) {
        this.visible = visible;
    }

    void start(Runnable render) {
        if (closed) return;
        if (this.render != null) throw new IllegalStateException("Refresh loop already started");
        this.render = render;
        runNow();
    }

    void runNow() {
        handler.removeCallbacks(tick);
        if (closed || render == null || !visible.getAsBoolean()) return;
        render.run();
        after(1000);
    }

    void after(long delayMs) {
        handler.removeCallbacks(tick);
        if (!closed && render != null && visible.getAsBoolean()) handler.postDelayed(tick, delayMs);
    }

    @Override public void close() {
        closed = true;
        handler.removeCallbacks(tick);
        render = null;
    }
}
