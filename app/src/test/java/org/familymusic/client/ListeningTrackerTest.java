package org.familymusic.client;

import org.json.JSONObject;
import org.junit.Test;
import java.util.ArrayList;
import static org.junit.Assert.*;

public class ListeningTrackerTest {
    private static final String TRACK="12345678-1234-1234-1234-123456789abc";
    private static class Transport implements ListeningTracker.Transport {
        final ArrayList<JSONObject> bodies=new ArrayList<>();
        ApiClient.Callback pending;
        boolean consent=true, hold;
        int generation=1;
        public void settings(ApiClient.Callback callback) {
            try { callback.success(new JSONObject().put("enabled",consent).put("generation",generation)); }
            catch(Exception error){throw new AssertionError(error);}
        }
        public void event(JSONObject body,ApiClient.Callback callback) {
            bodies.add(body); pending=callback;
            if(!hold)ack();
        }
        void ack() {
            try {pending.success(new JSONObject().put("status","ok").put("elapsed_ms",bodies.get(bodies.size()-1).getLong("elapsed_ms")));}
            catch(Exception error){throw new AssertionError(error);}
        }
    }
    private ListeningTracker.Sample sample(long position,boolean eligible) {
        return new ListeningTracker.Sample(TRACK,"abcdefghijklmnop",position,1,eligible);
    }
    @Test public void countsOnlyAdvancingLocalAudioAndSendsCumulativeAndroidCounter() {
        Transport api=new Transport(); ListeningTracker tracker=new ListeningTracker(api);
        for(int i=0;i<=10;i++)tracker.tick(i*1000,sample(i*1000,true));
        assertEquals(0,api.bodies.get(0).optLong("elapsed_ms"));
        assertEquals(10000,api.bodies.get(1).optLong("elapsed_ms"));
        assertEquals("android",api.bodies.get(1).optString("client_type"));
        assertEquals(api.bodies.get(0).optString("playback_id"),api.bodies.get(1).optString("playback_id"));
        tracker.tick(11000,sample(10000,true)); // stalled
        tracker.tick(12000,sample(11000,false)); // remote controller
        tracker.tick(13000,sample(12000,true));
        tracker.interrupt(); tracker.tick(14000,sample(90000,true)); // seek
        tracker.finish(); tracker.tick(15000,sample(90000,false));
        assertEquals(2,api.bodies.size()); // no additional time to flush
    }
    @Test public void lostAcknowledgementRetriesSameIdentity() {
        Transport api=new Transport(); api.hold=true; ListeningTracker tracker=new ListeningTracker(api);
        tracker.tick(0,sample(0,true)); api.pending.failure("network");
        tracker.tick(1000,sample(1000,true)); assertEquals(1,api.bodies.size());
        tracker.tick(2000,sample(2000,true)); assertEquals(2,api.bodies.size());
        assertEquals(api.bodies.get(0).toString(),api.bodies.get(1).toString());
    }
    @Test public void consentDefaultOffAndCloseIgnoreLateCallbacks() {
        Transport api=new Transport(); api.consent=false; ListeningTracker tracker=new ListeningTracker(api);
        tracker.tick(0,sample(0,true)); tracker.tick(1000,sample(1000,true)); assertTrue(api.bodies.isEmpty());
        api.consent=true; api.hold=true; tracker.tick(30000,sample(30000,true));
        assertEquals(1,api.bodies.size()); tracker.close(); api.ack();
        tracker.tick(40000,sample(40000,true)); assertEquals(1,api.bodies.size());
    }
    @Test public void longGapDoesNotCountAndRepeatStartsNewIdentity() {
        Transport api=new Transport(); ListeningTracker tracker=new ListeningTracker(api);
        tracker.tick(0,sample(0,true)); tracker.tick(20000,sample(20000,true));
        tracker.finish(); tracker.tick(21000,sample(0,true));
        assertEquals(2,api.bodies.size());
        assertNotEquals(api.bodies.get(0).optString("playback_id"),api.bodies.get(1).optString("playback_id"));
        assertEquals(0,api.bodies.get(1).optLong("elapsed_ms"));
    }
    @Test public void clearGenerationDiscardsOldCounterAndStaleSettings() throws Exception {
        Transport api=new Transport(); ListeningTracker tracker=new ListeningTracker(api);
        tracker.tick(0,sample(0,true)); tracker.tick(1000,sample(1000,true));
        tracker.configure(new JSONObject().put("enabled",true).put("generation",2));
        tracker.configure(new JSONObject().put("enabled",false).put("generation",1));
        tracker.tick(2000,sample(2000,true));
        assertEquals(2,api.bodies.size()); assertEquals(2,api.bodies.get(1).optInt("generation"));
        assertEquals(0,api.bodies.get(1).optLong("elapsed_ms"));
    }
    @Test public void doubleSpeedCountsWallTimeNotMediaTime() {
        Transport api=new Transport(); ListeningTracker tracker=new ListeningTracker(api);
        for(int i=0;i<=10;i++)tracker.tick(i*1000,new ListeningTracker.Sample(TRACK,"abcdefghijklmnop",i*2000,2,true));
        assertEquals(10000,api.bodies.get(1).optLong("elapsed_ms"));
    }
    @Test public void unauthorizedStopsCollection() {
        Transport api=new Transport(); api.hold=true; ListeningTracker tracker=new ListeningTracker(api);
        tracker.tick(0,sample(0,true)); api.pending.failure(401,"expired");
        tracker.tick(31000,sample(31000,true)); assertEquals(1,api.bodies.size());
    }
    private static class OfflineTransport extends Transport {
        long wall=1000000;
        boolean connected=true;
        @Override public void settings(ApiClient.Callback callback) {
            if(!connected){callback.failure("offline");return;}
            try {callback.success(new JSONObject().put("enabled",consent).put("generation",generation)
                .put("offline_window_ms",86400000).put("server_time_ms",wall));}
            catch(Exception error){throw new AssertionError(error);}
        }
    }
    @Test public void offlineQueueSurvivesRestartWithSameIdentityAndCounter() {
        OfflineTransport api=new OfflineTransport(); ArrayList<JSONObject> disk=new ArrayList<>();
        ListeningTracker first=new ListeningTracker(api,disk::add,()->api.wall);
        first.tick(0,sample(0,true));
        String id=api.bodies.get(0).optString("playback_id");
        api.connected=false; api.hold=true;
        for(int i=1;i<=20;i++){api.wall+=1000;first.tick(i*1000,sample(i*1000,true));}
        first.suspend(); JSONObject saved=disk.get(disk.size()-1);
        assertEquals(20000,saved.optJSONArray("entries").optJSONObject(0).optLong("elapsed"));
        ListeningTracker second=new ListeningTracker(api,disk::add,()->api.wall);
        second.restore(saved); api.hold=false;
        second.tick(21000,sample(0,false));
        JSONObject replay=api.bodies.get(api.bodies.size()-1);
        assertEquals(id,replay.optString("playback_id")); assertEquals(20000,replay.optLong("elapsed_ms"));
        assertEquals(1000000,replay.optLong("started_at_ms"));
    }
    @Test public void trackStartedOfflineRetainsZeroHandshakeThenBacklog() {
        OfflineTransport api=new OfflineTransport(); ArrayList<JSONObject> disk=new ArrayList<>();
        ListeningTracker first=new ListeningTracker(api,disk::add,()->api.wall);
        first.tick(0,sample(0,false)); api.connected=false; api.hold=true;
        for(int i=1;i<=5;i++){api.wall+=1000;first.tick(i*1000,sample(i*1000,true));}
        first.suspend();
        ListeningTracker second=new ListeningTracker(api,disk::add,()->api.wall);
        second.restore(disk.get(disk.size()-1)); api.hold=false;
        second.tick(6000,sample(0,false));
        assertEquals(0,api.bodies.get(api.bodies.size()-1).optLong("elapsed_ms"));
        second.tick(7000,sample(0,false));
        assertEquals(4000,api.bodies.get(api.bodies.size()-1).optLong("elapsed_ms"));
    }
    @Test public void logoutAndNewGenerationErasePersistedBacklog() throws Exception {
        OfflineTransport api=new OfflineTransport(); ArrayList<JSONObject> disk=new ArrayList<>();
        ListeningTracker tracker=new ListeningTracker(api,disk::add,()->api.wall);
        tracker.tick(0,sample(0,true)); tracker.tick(1000,sample(1000,true));
        tracker.pauseForSettings(0);
        assertFalse(disk.get(disk.size()-1).optBoolean("enabled"));
        assertEquals(0,disk.get(disk.size()-1).optJSONArray("entries").length());
        tracker.close(); assertFalse(disk.get(disk.size()-1).optBoolean("enabled"));
    }
    @Test public void staleCachedConsentDoesNotRestartCollection() {
        OfflineTransport api=new OfflineTransport(); ArrayList<JSONObject> disk=new ArrayList<>();
        ListeningTracker first=new ListeningTracker(api,disk::add,()->api.wall);
        first.tick(0,sample(0,true));first.suspend();
        api.wall+=86400001;api.connected=false;
        ListeningTracker second=new ListeningTracker(api,disk::add,()->api.wall);
        second.restore(disk.get(disk.size()-1)); int before=api.bodies.size();
        second.tick(0,sample(0,true)); second.tick(1000,sample(1000,true));
        assertEquals(before,api.bodies.size());
    }
    @Test public void oldServerDoesNotPersistUnsupportedOfflineCounters() {
        Transport api=new Transport(); ArrayList<JSONObject> disk=new ArrayList<>();
        ListeningTracker tracker=new ListeningTracker(api,disk::add,()->1000000);
        tracker.tick(0,sample(0,true));tracker.suspend();
        assertFalse(disk.get(disk.size()-1).optBoolean("enabled"));
    }
    @Test public void privacyFenceSurvivesAClosedFormAndRejectsStaleEnabledSettings() throws Exception {
        Transport api=new Transport();ListeningTracker tracker=new ListeningTracker(api);tracker.tick(0,sample(0,true));
        tracker.configure(new JSONObject().put("enabled",false).put("generation",2));
        tracker.configure(new JSONObject().put("enabled",true).put("generation",1));
        int before=api.bodies.size();tracker.tick(1000,sample(1000,true));assertEquals(before,api.bodies.size());
        tracker.configure(new JSONObject().put("enabled",true).put("generation",2));
        tracker.tick(2000,sample(2000,true));assertEquals(before+1,api.bodies.size());
        assertEquals(2,api.bodies.get(api.bodies.size()-1).optInt("generation"));
    }
}
