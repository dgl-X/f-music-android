package org.familymusic.client;

import java.net.HttpURLConnection;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** disconnect() may wait for a concurrent read; never execute it on the UI thread. */
final class AsyncDisconnect {
    private static final ThreadPoolExecutor executor = new ThreadPoolExecutor(2,2,15,TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(128), task -> {
                Thread thread=new Thread(task,"fm-http-close");thread.setDaemon(true);return thread;
            },new ThreadPoolExecutor.AbortPolicy());
    static { executor.allowCoreThreadTimeOut(true); }
    static boolean close(HttpURLConnection connection) {
        try { executor.execute(()->{try{connection.disconnect();}catch(RuntimeException ignored){}});return true; }
        catch(java.util.concurrent.RejectedExecutionException busy) {
            // The request remains invalidated; its network-thread finally/timeout releases it.
            return false;
        }
    }
    private AsyncDisconnect() {}
}
