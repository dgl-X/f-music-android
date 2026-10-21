package org.familymusic.client;

import org.json.JSONObject;
import org.json.JSONArray;
import java.util.ArrayList;
import java.util.UUID;
import java.util.function.LongSupplier;

/** Main-thread state machine; transport callbacks must be dispatched to the same thread. */
final class ListeningTracker {
    interface Journal { void save(JSONObject value); }
    private static final long WINDOW=86400000;
    interface Transport {
        void settings(ApiClient.Callback callback);
        void event(JSONObject body, ApiClient.Callback callback);
    }
    static final class Sample {
        final String track, device;
        final long position;
        final float rate;
        final boolean eligible;
        Sample(String track, String device, long position, float rate, boolean eligible) {
            this.track=track; this.device=device; this.position=position; this.rate=rate; this.eligible=eligible;
        }
    }
    private static final class Entry {
        String id=UUID.randomUUID().toString(), track, device;
        long elapsed, acknowledged, endedAt, startedAt;
        boolean started, ended;
    }
    private final Transport transport;
    private final Journal journal;
    private final LongSupplier wallClock;
    private final ArrayList<Entry> entries=new ArrayList<>();
    private Entry current;
    private Sample previous;
    private long now, previousAt, settingsAt=-30000, retryAt, lastAttempt=-10000;
    private int epoch, generation, failures;
    private boolean enabled, settingsBusy, busy, closed;
    private boolean offline, settingsKnown;
    private long confirmedAt, serverOffset, checkpointAt=-10000;

    ListeningTracker(Transport transport) { this(transport,value->{},System::currentTimeMillis); }
    ListeningTracker(Transport transport,Journal journal,LongSupplier wallClock) {
        this.transport=transport; this.journal=journal; this.wallClock=wallClock;
    }
    void close() { reset(); enabled=false; checkpoint(true); closed=true; }
    void suspend() { finish(); checkpoint(true); closed=true; epoch++; }
    private void reset() { epoch++; entries.clear(); current=null; previous=null; busy=false; retryAt=0; failures=0; }
    void interrupt() { previous=null; }
    void pauseForSettings(int observedGeneration) {
        try { configure(new JSONObject().put("enabled",false)
            .put("generation",Math.max(generation,Math.max(0,observedGeneration))+1)); }
        catch(Exception ignored) {}
    }
    void finish() {
        if(current!=null) { current.ended=true; current.endedAt=now; }
        current=null; previous=null;
        checkpoint(true);
    }
    void configure(JSONObject value) {
        int next=value.optInt("generation",0);
        if(next<generation)return;
        boolean consent=value.optBoolean("enabled",false);
        if(consent!=enabled||next!=generation)reset();
        generation=next; enabled=consent;
        settingsKnown=true;
        offline=value.optLong("offline_window_ms")==WINDOW;
        confirmedAt=wallClock.getAsLong();
        serverOffset=offline?value.optLong("server_time_ms",confirmedAt)-confirmedAt:0;
        checkpoint(true);
    }
    void restore(JSONObject value) {
        if(closed||settingsKnown||value==null)return;
        long age=wallClock.getAsLong()-value.optLong("confirmed_at",0);
        if(!value.optBoolean("enabled")||age<0||age>=WINDOW||value.optInt("generation")<=0)return;
        generation=value.optInt("generation"); enabled=true; offline=true;
        confirmedAt=value.optLong("confirmed_at"); serverOffset=value.optLong("server_offset");
        JSONArray rows=value.optJSONArray("entries");
        if(rows==null||rows.length()>128){enabled=false;return;}
        long serverNow=wallClock.getAsLong()+serverOffset;
        for(int i=0;i<rows.length();i++) {
            JSONObject row=rows.optJSONObject(i); if(row==null)continue;
            Entry entry=new Entry(); entry.id=row.optString("id"); entry.track=row.optString("track"); entry.device=row.optString("device");
            entry.startedAt=row.optLong("started_at"); entry.elapsed=row.optLong("elapsed",-1); entry.acknowledged=row.optLong("acknowledged",-1);
            entry.started=row.optBoolean("started"); entry.ended=true; entry.endedAt=now;
            if(!localId(entry.id)||!localId(entry.track)||!entry.device.matches("[a-zA-Z0-9_-]{16,96}")
                ||entry.elapsed<0||entry.elapsed>WINDOW||entry.acknowledged<0||entry.acknowledged>entry.elapsed
                ||entry.startedAt>serverNow+1000||serverNow-entry.startedAt>=WINDOW)continue;
            if(entry.elapsed>entry.acknowledged||!entry.started)entries.add(entry);
        }
    }
    private static boolean localId(String id) { return id!=null&&id.matches("(?i)[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}"); }
    private void checkpoint(boolean force) {
        if(closed||!force&&now-checkpointAt<10000)return;
        checkpointAt=now;
        JSONObject value=new JSONObject(); JSONArray rows=new JSONArray();
        try {
            if(enabled&&offline)for(Entry entry:entries)rows.put(new JSONObject().put("id",entry.id).put("track",entry.track)
                .put("device",entry.device).put("started_at",entry.startedAt).put("elapsed",entry.elapsed)
                .put("acknowledged",entry.acknowledged).put("started",entry.started));
            value.put("enabled",enabled&&offline).put("generation",generation).put("confirmed_at",confirmedAt)
                .put("server_offset",serverOffset).put("entries",rows);
            journal.save(value);
        }catch(Exception ignored){}
    }
    private void settings() {
        if(settingsBusy||closed)return;
        settingsBusy=true; settingsAt=now;
        transport.settings(new ApiClient.Callback() {
            public void success(JSONObject value) { settingsBusy=false; if(!closed)configure(value); }
            public void failure(String message) { settingsBusy=false; }
            public void failure(int status,String message) { failure(message); if(status==401)close(); }
        });
    }
    void tick(long clock, Sample sample) {
        if(closed)return;
        now=clock;
        if(now-settingsAt>=30000)settings();
        if(offline&&enabled&&(wallClock.getAsLong()-confirmedAt>=WINDOW||wallClock.getAsLong()<confirmedAt)) {
            enabled=false;reset();checkpoint(true);
        }
        if(!enabled)return;
        if(current!=null&&(sample==null||!current.track.equals(sample.track)))finish();
        boolean eligible=sample!=null&&sample.eligible&&sample.position>=0&&sample.track!=null
            &&localId(sample.track);
        if(eligible&&current==null) {
            current=new Entry(); current.track=sample.track; current.device=sample.device;
            current.startedAt=wallClock.getAsLong()+serverOffset; entries.add(current);
        }
        if(eligible&&previous!=null&&previous.eligible&&previous.track.equals(sample.track)&&current!=null) {
            long wall=now-previousAt, delta=sample.position-previous.position;
            if(wall>0&&wall<=15000&&sample.rate>=0.25f&&sample.rate<=4&&sample.rate==previous.rate
                &&delta>0&&Math.abs(delta-wall*(double)sample.rate)<=Math.max(250,wall*0.05))current.elapsed+=wall;
        }
        previous=eligible?sample:null; previousAt=now;
        entries.removeIf(entry->offline?wallClock.getAsLong()+serverOffset-entry.startedAt>=WINDOW
            ||entry.ended&&entry.started&&entry.acknowledged>=entry.elapsed
            :entry.ended&&(now-entry.endedAt>600000||entry.started&&entry.acknowledged>=entry.elapsed));
        while(entries.size()>(offline?128:16))entries.remove(0);
        if(current!=null&&!entries.contains(current)){current=null;previous=null;}
        checkpoint(false);
        pump();
    }
    private void drop(Entry entry) { entries.remove(entry); if(current==entry){current=null; previous=null;} }
    private void pump() {
        if(closed||!enabled||busy||now<retryAt)return;
        Entry selected=null;
        for(Entry entry:entries)if(!entry.started||entry.elapsed>entry.acknowledged&&(entry.ended||now-lastAttempt>=10000)){selected=entry;break;}
        if(selected==null)return;
        final Entry entry=selected;
        final int token=epoch;
        final long elapsed=entry.started?Math.min(entry.elapsed,entry.acknowledged+60000):0;
        JSONObject body=new JSONObject();
        try {
            body.put("playback_id",entry.id).put("track_id",entry.track).put("device_id",entry.device)
                .put("client_type","android").put("generation",generation).put("elapsed_ms",elapsed);
            if(offline)body.put("started_at_ms",entry.startedAt);
        } catch(Exception ignored) { drop(entry); return; }
        busy=true; lastAttempt=now;
        transport.event(body,new ApiClient.Callback() {
            public void success(JSONObject value) {
                if(closed||token!=epoch)return;
                busy=false;
                if("disabled".equals(value.optString("status"))) { enabled=false; reset(); checkpoint(true); return; }
                long ack=value.optLong("elapsed_ms",-1);
                if(!"ok".equals(value.optString("status"))||ack<elapsed){backoff();return;}
                entry.started=true; entry.acknowledged=Math.max(entry.acknowledged,ack); failures=0; retryAt=0;
                if(entry.ended&&entry.acknowledged>=entry.elapsed)drop(entry);
                checkpoint(true);
            }
            public void failure(String message) { failure(0,message); }
            public void failure(int status,String message) {
                if(closed||token!=epoch)return;
                busy=false;
                if(status==401){close();return;}
                if(status==409){settingsAt=-30000;drop(entry);retryAt=now+1500;checkpoint(true);return;}
                if(status==400||status==403||status==404||status==410){drop(entry);checkpoint(true);return;}
                backoff();
            }
        });
    }
    private void backoff() { retryAt=now+Math.min(30000,1500L<<Math.min(5,failures++)); }
}
