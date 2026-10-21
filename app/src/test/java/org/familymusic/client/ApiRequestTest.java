package org.familymusic.client;

import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.FutureTask;
import org.junit.Test;
import static org.junit.Assert.*;

public class ApiRequestTest {
    @Test public void cancellationStopsPendingTaskAndPreventsCompletion() {
        ApiRequest request = new ApiRequest(); int[] runs = {0};
        FutureTask<Void> work = new FutureTask<>(() -> runs[0]++, null);
        request.attach(work); request.cancel(); work.run();
        assertTrue(work.isCancelled()); assertEquals(0, runs[0]); assertFalse(request.complete());
    }

    @Test public void connectionAttachedAfterCancellationIsImmediatelyDisconnected() throws Exception {
        ApiRequest request = new ApiRequest(); Connection connection = new Connection();
        request.cancel(); request.attach(connection); assertEquals(1, connection.disconnects);
    }

    @Test public void cancellationDisconnectsOnlyOnceAndDoesNotInterruptWorker() throws Exception {
        ApiRequest request = new ApiRequest(); Connection connection = new Connection();
        request.attach(connection); request.cancel(); request.cancel();
        assertEquals(1, connection.disconnects); assertFalse(Thread.currentThread().isInterrupted());
    }

    @Test public void completionIsClaimedOnceAndCannotBeCancelledAfterDelivery() {
        ApiRequest request = new ApiRequest(); assertTrue(request.complete());
        assertFalse(request.complete()); request.cancel(); assertFalse(request.isCancelled());
    }

    @Test public void futureAttachedAfterCancellationNeverRuns() {
        ApiRequest request = new ApiRequest(); request.cancel();
        FutureTask<Void> work = new FutureTask<>(() -> { throw new AssertionError("Cancelled work ran"); }, null);
        request.attach(work); work.run(); assertTrue(work.isCancelled());
    }

    @Test public void releaseDropsConnectionOwnership() throws Exception {
        ApiRequest request = new ApiRequest(); Connection connection = new Connection();
        request.attach(connection); request.release(); request.cancel(); assertEquals(0, connection.disconnects);
    }

    @Test public void cancellationCanScheduleDisconnectWithoutBlockingCaller()throws Exception{
        java.util.ArrayList<Runnable> deferred=new java.util.ArrayList<>();Connection connection=new Connection();
        ApiRequest request=new ApiRequest(value->{},reason->{},value->deferred.add(value::disconnect));
        request.attach(connection);request.cancel();assertTrue(request.isCancelled());assertEquals(0,connection.disconnects);
        assertEquals(1,deferred.size());deferred.get(0).run();assertEquals(1,connection.disconnects);
    }

    private static final class Connection extends HttpURLConnection {
        int disconnects;
        Connection() throws Exception { super(new URL("https://music.example.com")); }
        public void connect() {}
        public void disconnect() { disconnects++; }
        public boolean usingProxy() { return false; }
    }
}
