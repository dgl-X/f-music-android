package org.familymusic.client;

import java.net.HttpURLConnection;
import java.util.concurrent.Future;
import java.util.function.Consumer;

/** Cancellation belongs to the caller; it never rolls back a server operation. */
final class ApiRequest {
    enum Reason { SUPERSEDED, OWNER_CLOSED, CLIENT_CLOSED }
    private final Consumer<ApiRequest> terminal;
    private final Consumer<Reason> cancelledLog;
    private final Consumer<HttpURLConnection> disconnect;
    private boolean cancelled, completed;
    private HttpURLConnection connection;
    private Future<?> work;

    ApiRequest() { this(request -> {}, reason -> {}); }
    ApiRequest(Consumer<ApiRequest> terminal, Consumer<Reason> cancelledLog) {
        this(terminal,cancelledLog,HttpURLConnection::disconnect);
    }
    ApiRequest(Consumer<ApiRequest> terminal, Consumer<Reason> cancelledLog, Consumer<HttpURLConnection> disconnect) {
        this.terminal = terminal; this.cancelledLog = cancelledLog; this.disconnect = disconnect;
    }

    synchronized boolean isCancelled() { return cancelled; }

    boolean complete() {
        synchronized (this) {
            if (cancelled || completed) return false;
            completed = true;
        }
        terminal.accept(this);
        return true;
    }

    void attach(HttpURLConnection value) {
        boolean stop;
        synchronized (this) { stop = cancelled; if (!stop) connection = value; }
        if (stop) disconnect.accept(value);
    }

    void attach(Future<?> value) {
        boolean stop;
        synchronized (this) { stop = cancelled; if (!stop) work = value; }
        if (stop) value.cancel(false);
    }

    synchronized void release() { connection = null; work = null; }

    void cancel() { cancel(Reason.SUPERSEDED); }

    void cancel(Reason reason) {
        HttpURLConnection active;
        Future<?> pending;
        synchronized (this) {
            if (completed || cancelled) return;
            cancelled = true;
            active = connection; pending = work;
            connection = null; work = null;
        }
        terminal.accept(this);
        cancelledLog.accept(reason);
        if (pending != null) pending.cancel(false);
        if (active != null) disconnect.accept(active);
    }
}
