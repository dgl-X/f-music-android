package org.familymusic.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class ReadScopeTest {
    static final class Harness {
        boolean valid=true; int successes,failures,removed;
        final ArrayDeque<Runnable> main=new ArrayDeque<>();
        final ArrayList<ApiClient.Callback> sent=new ArrayList<>();
        final ArrayList<ApiRequest> handles=new ArrayList<>();
        final ReadScope scope=new ReadScope((path,callback)->{sent.add(callback);ApiRequest handle=new ApiRequest();handles.add(handle);return handle;},main::add,()->valid,value->removed++);
        final ApiClient.Callback callback=new ApiClient.Callback(){
            public void success(JSONObject json){successes++;}
            public void failure(String message){failures++;}
        };
        void get(){scope.get("/library",callback);}
        void pump(){while(!main.isEmpty())main.removeFirst().run();}
    }
    @Test public void completionClearsPendingOwnerReferences(){
        Harness h=new Harness();h.get();assertEquals(1,h.scope.pending());
        h.sent.get(0).success(new JSONObject());h.pump();assertEquals(0,h.scope.pending());assertEquals(1,h.successes);
    }
    @Test public void invalidateCancelsAllReadsAndDropsAlreadyQueuedUiResults(){
        Harness h=new Harness();h.get();h.get();h.sent.get(0).success(new JSONObject());
        h.scope.invalidate();h.sent.get(1).failure(401,"expired");h.pump();
        assertTrue(h.handles.get(0).isCancelled());assertTrue(h.handles.get(1).isCancelled());
        assertEquals(0,h.scope.pending());assertEquals(0,h.successes+h.failures);
    }
    @Test public void closingOwnerIsIdempotentAndRejectsNewReads(){
        Harness h=new Harness();h.get();h.scope.close();h.scope.close();h.get();h.pump();
        assertEquals(1,h.sent.size());assertEquals(1,h.removed);assertTrue(h.handles.get(0).isCancelled());
    }
    @Test public void invalidSessionDropsDeliveryAndDoesNotSendNewRequests(){
        Harness h=new Harness();h.get();h.sent.get(0).success(new JSONObject());h.valid=false;h.get();h.pump();
        assertEquals(1,h.sent.size());assertEquals(0,h.successes);
    }
    @Test public void duplicateNetworkCallbacksDoNotCompleteTwice(){
        Harness h=new Harness();h.get();h.sent.get(0).success(new JSONObject());h.sent.get(0).failure("late");h.pump();
        assertEquals(1,h.successes);assertEquals(0,h.failures);
    }
    @Test public void invalidationAllowsANewGenerationWithoutRevivingOldOne(){
        Harness h=new Harness();h.get();h.scope.invalidate();h.get();
        h.sent.get(1).success(new JSONObject());h.sent.get(0).success(new JSONObject());h.pump();assertEquals(1,h.successes);
    }
    @Test public void synchronousCompletionCanCloseOwnerBeforeHandleAttachment(){
        ReadScope[] owner=new ReadScope[1];ApiRequest handle=new ApiRequest();
        owner[0]=new ReadScope((path,callback)->{callback.success(new JSONObject());return handle;},Runnable::run,()->true);
        owner[0].get("/library",new ApiClient.Callback(){public void success(JSONObject json){owner[0].close();}public void failure(String message){fail(message);}});
        assertTrue(handle.isCancelled());assertEquals(0,owner[0].pending());
    }
}
