package org.familymusic.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class SettingsRequestsTest {
    static final class Harness {
        boolean valid=true;
        int successes,failures,status;
        String message;
        final ArrayDeque<Runnable> main=new ArrayDeque<>();
        final ArrayList<ApiClient.Callback> sent=new ArrayList<>();
        final ArrayList<ApiRequest> handles=new ArrayList<>();
        final SettingsRequests requests=new SettingsRequests((method,path,body,callback)->{sent.add(callback);ApiRequest request=new ApiRequest();handles.add(request);return request;},main::add,()->valid);
        final ApiClient.Callback result=new ApiClient.Callback(){
            public void success(JSONObject value){successes++;}
            public void failure(String value){failure(0,value);}
            public void failure(int code,String value){failures++;status=code;message=value;}
        };
        void pump(){while(!main.isEmpty())main.removeFirst().run();}
        void get(){requests.request("GET","/me",null,result);}
        boolean write(){return requests.request("POST","/users",new JSONObject(),result);}
        void ack(int index){sent.get(index).success(new JSONObject());pump();}
    }
    @Test public void initialReadWaitsForVisibleScreenAndIsSentOnce(){
        Harness h=new Harness();h.get();assertEquals(0,h.sent.size());h.requests.resume();h.requests.resume();assertEquals(1,h.sent.size());h.ack(0);assertEquals(1,h.successes);
    }
    @Test public void backgroundResponseWaitsForReturnWithoutRepeatingNetworkCall(){
        Harness h=new Harness();h.requests.resume();h.get();h.requests.pause();h.ack(0);assertEquals(0,h.successes);
        h.requests.resume();assertEquals(1,h.successes);assertEquals(1,h.sent.size());
    }
    @Test public void staleScreenSuccessAndUnauthorizedFailureAreDropped(){
        Harness h=new Harness();h.requests.resume();h.get();h.get();h.requests.invalidate();h.ack(0);h.sent.get(1).failure(401,"expired");h.pump();
        assertEquals(0,h.successes);assertEquals(0,h.failures);
    }
    @Test public void changedSessionDropsDeferredResultsAndNeverSendsAnOldQueuedRequest(){
        Harness h=new Harness();h.get();h.valid=false;h.requests.resume();assertEquals(0,h.sent.size());
        h.valid=true;h.get();h.requests.pause();h.ack(0);h.valid=false;h.requests.resume();assertEquals(0,h.successes);
    }
    @Test public void closingScreenSuppressesLateCallbacksAndNewRequests(){
        Harness h=new Harness();h.requests.resume();h.get();h.requests.close();h.ack(0);h.get();h.requests.resume();
        assertEquals(0,h.successes);assertEquals(1,h.sent.size());assertFalse(h.requests.active());
    }
    @Test public void duplicateMutationIsBlockedEvenAfterNavigatingToAnotherForm(){
        Harness h=new Harness();h.requests.resume();assertTrue(h.write());h.requests.invalidate();assertFalse(h.write());assertEquals(1,h.sent.size());
        h.ack(0);assertEquals(0,h.successes);assertTrue(h.write());assertEquals(2,h.sent.size());
    }
    @Test public void networkFailureDoesNotRetryAnUnconfirmedMutation(){
        Harness h=new Harness();h.requests.resume();h.write();h.sent.get(0).failure(0,"timeout");h.pump();
        assertEquals(1,h.failures);assertTrue(h.message.contains("не подтверждён"));h.requests.pause();h.requests.resume();assertEquals(1,h.sent.size());
    }
    @Test public void backgroundMutationIsNotSentAndDoesNotReserveWriteSlot(){
        Harness h=new Harness();assertFalse(h.write());assertEquals(0,h.sent.size());h.requests.invalidate();h.requests.resume();assertTrue(h.write());assertEquals(1,h.sent.size());
    }
    @Test public void duplicateTransportCallbacksAreDeliveredOnlyOnce(){
        Harness h=new Harness();h.requests.resume();h.write();h.ack(0);h.sent.get(0).failure(401,"late");h.pump();
        assertEquals(1,h.successes);assertEquals(0,h.failures);
    }
    @Test public void invalidationClearsQueuedReadsAndLifecycleActions(){
        Harness h=new Harness();h.get();h.requests.whenActive(()->h.successes++);h.requests.invalidate();h.requests.resume();
        assertEquals(0,h.sent.size());assertEquals(0,h.successes);
    }
    @Test public void navigationCancelsReadsButDoesNotCancelAnAlreadySentMutation(){
        Harness h=new Harness();h.requests.resume();h.get();h.write();h.requests.invalidate();
        assertTrue(h.handles.get(0).isCancelled());assertFalse(h.handles.get(1).isCancelled());
        h.ack(1);assertEquals(0,h.successes);assertTrue(h.write());
    }
    @Test public void closingSettingsCancelsReadAndSuppressesWriteUiWithoutResending(){
        Harness h=new Harness();h.requests.resume();h.get();h.write();h.requests.close();h.ack(1);
        assertTrue(h.handles.get(0).isCancelled());assertFalse(h.handles.get(1).isCancelled());assertEquals(0,h.successes);
        assertEquals(2,h.sent.size());
    }
    @Test public void uncertainMutationRequiresFreshBusinessReadNotOnlyMe(){
        Harness h=new Harness();h.requests.resume();h.write();h.sent.get(0).failure(0,"timeout");h.pump();assertFalse(h.write());
        h.get();h.ack(1);assertFalse(h.write());
        h.requests.request("GET","/settings/profile",null,h.result);h.ack(2);assertTrue(h.write());
    }
    @Test public void staleReadCannotUnlockUncertainMutation(){
        Harness h=new Harness();h.requests.resume();h.requests.request("GET","/settings/profile",null,h.result);h.write();
        h.sent.get(1).failure(503,"Unavailable");h.pump();h.requests.invalidate();h.ack(0);assertFalse(h.write());
        assertEquals(2,h.sent.size());
    }
    @Test public void forbiddenMutationDoesNotBecomeAnUnconfirmedWrite(){
        Harness h=new Harness();h.requests.resume();h.write();h.sent.get(0).failure(403,"denied");h.pump();assertTrue(h.write());
    }
}
