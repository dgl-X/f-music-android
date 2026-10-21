package org.familymusic.client;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import org.json.JSONObject;

/** UI-thread read owner. Transport cancellation and UI-delivery invalidation are separate. */
final class ReadScope implements AutoCloseable {
    interface Transport { ApiRequest get(String path, ApiClient.Callback callback); }
    private final Transport transport;
    private final Consumer<Runnable> dispatch;
    private final BooleanSupplier valid;
    private final Consumer<ReadScope> removed;
    private final Set<Call> calls = new HashSet<>();
    private long revision;
    private boolean closed;

    ReadScope(Transport transport, Consumer<Runnable> dispatch, BooleanSupplier valid) {
        this(transport, dispatch, valid, scope -> {});
    }
    ReadScope(Transport transport, Consumer<Runnable> dispatch, BooleanSupplier valid, Consumer<ReadScope> removed) {
        this.transport = transport; this.dispatch = dispatch; this.valid = valid; this.removed = removed;
    }
    private final class Call {
        ApiRequest request;
        boolean done;
    }
    boolean get(String path, ApiClient.Callback callback) {
        if (closed || !valid.getAsBoolean()) return false;
        long token = revision;
        Call call = new Call(); calls.add(call);
        call.request = transport.get(path, new ApiClient.Callback() {
            private void deliver(Runnable result) { dispatch.accept(() -> {
                if (call.done) return;
                call.done = true; calls.remove(call);
                if (!closed && token == revision && valid.getAsBoolean()) result.run();
            }); }
            public void success(JSONObject json) { deliver(() -> callback.success(json)); }
            public void failure(String message) { failure(0, message); }
            public void failure(int status, String message) { deliver(() -> callback.failure(status, message)); }
        });
        // A synchronous callback can invalidate/close the owner before get() returns.
        if (closed || token != revision || !valid.getAsBoolean()) call.request.cancel(ApiRequest.Reason.OWNER_CLOSED);
        return true;
    }
    void invalidate() { invalidate(ApiRequest.Reason.SUPERSEDED); }
    private void invalidate(ApiRequest.Reason reason) {
        revision++;
        for (Call call : new ArrayList<>(calls)) {
            call.done = true;
            if (call.request != null) call.request.cancel(reason);
        }
        calls.clear();
    }
    int pending() { return calls.size(); }
    public void close() {
        if (closed) return;
        closed = true; invalidate(ApiRequest.Reason.OWNER_CLOSED); removed.accept(this);
    }
}
