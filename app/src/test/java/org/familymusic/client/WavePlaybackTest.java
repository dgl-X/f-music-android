package org.familymusic.client;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Looper;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28, application=Application.class)
public class WavePlaybackTest {
    private static final String ID = "11111111-1111-4111-8111-111111111111";
    private final List<ApiClient.Callback> callbacks = new ArrayList<>();
    private final List<String> paths = new ArrayList<>(), bodies = new ArrayList<>();
    private Audio audio;
    private WavePlayback wave;
    private SharedPreferences saved;
    private boolean owner = true;

    @Before public void setup() {
        audio = new Audio();
        saved = RuntimeEnvironment.getApplication().getSharedPreferences("wave-test", Context.MODE_PRIVATE);
        saved.edit().clear().commit();
        wave = create();
    }
    private WavePlayback create() {
        return new WavePlayback(audio.player, (method,path,body,callback) -> {
            paths.add(path); bodies.add(body == null ? "" : body.toString()); callbacks.add(callback);
        }, track -> new MediaItem.Builder().setMediaId(track.id).setUri("https://music.test/"+track.id).build(),
                saved, () -> owner, tracks -> {});
    }
    @After public void cleanup() { wave.close(); }
    private static JSONObject state(int revision, String current, String... next) throws Exception {
        JSONArray upcoming = new JSONArray();
        for (String id : next) upcoming.put(new JSONObject().put("id",id).put("title",id));
        return new JSONObject().put("session",new JSONObject().put("id",ID).put("source","all")
                .put("revision",revision).put("current",current == null ? JSONObject.NULL : new JSONObject().put("id",current))
                .put("next",upcoming).put("has_previous",revision > 0));
    }
    private void reply(int request, int revision, String current, String... next) throws Exception {
        callbacks.get(request).success(state(revision,current,next)); shadowOf(Looper.getMainLooper()).idle();
    }
    private void start() throws Exception { wave.start(); reply(callbacks.size()-1,0,"a","b","c","d","e"); }

    @Test public void startUsesWholeLibraryAndOnlyBoundedWindow() throws Exception {
        start();
        assertEquals("all", new JSONObject(bodies.get(0)).getString("source"));
        assertEquals("/wave/sessions",paths.get(0));
        assertEquals(5,audio.items.size()); assertEquals("a",audio.current()); assertTrue(audio.play);
        assertFalse(audio.shuffle); assertEquals(Player.REPEAT_MODE_OFF,audio.repeat);
    }
    @Test public void fastNextKeepsAudioPositionWhileAcknowledgementsCatchUp() throws Exception {
        start(); wave.next(); wave.next(); audio.position = 7350;
        assertEquals("c",audio.current()); assertEquals(2,callbacks.size());
        reply(1,1,"b","c","d","e","f");
        assertEquals("c",audio.current()); assertEquals(7350,audio.position); assertEquals(3,callbacks.size());
        reply(2,2,"c","d","e","f","g");
        assertEquals("c",audio.current()); assertEquals(7350,audio.position); assertEquals(5,audio.items.size());
        assertEquals(0,audio.index);
    }
    @Test public void networkRetryRetainsTheOperationIdAndDoesNotRewind() throws Exception {
        start(); wave.next(); audio.position = 4000;
        callbacks.get(1).failure(0,"offline");shadowOf(Looper.getMainLooper()).idle();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
        assertEquals(bodies.get(1),bodies.get(2));
        reply(2,1,"b","c","d","e","f");
        assertEquals(4000,audio.position); assertEquals("b",audio.current());
    }
    @Test public void nextBeyondBufferedWindowWaitsForServerAndAdvancesOnce() throws Exception {
        start();for(int i=0;i<5;i++)wave.next();
        assertEquals("e",audio.current());
        reply(1,1,"b","c","d","e","f");reply(2,2,"c","d","e","f","g");
        reply(3,3,"d","e","f","g","h");reply(4,4,"e","f","g","h","i");
        assertEquals(6,callbacks.size());
        reply(5,5,"f","g","h","i","j");
        assertEquals("f",audio.current()); assertEquals(5,audio.items.size());
    }
    @Test public void previousUsesServerHistoryAndPreservesPause() throws Exception {
        start();wave.next();reply(1,1,"b","c","d","e","f");audio.play=false;
        wave.previous();assertEquals("previous",new JSONObject(bodies.get(2)).getString("action"));
        reply(2,2,"a","b","c","d","e");assertEquals("a",audio.current());assertFalse(audio.play);
    }
    @Test public void stopInvalidatesLateCreateAndLeavesAnOrdinaryQueueAlone() throws Exception {
        audio.set("ordinary");wave.start();wave.stop();reply(0,0,"a","b");
        assertEquals("ordinary",audio.current());assertFalse(wave.active());
    }
    @Test public void changedAccountCannotApplyLateResponse() throws Exception {
        wave.start();owner=false;reply(0,0,"a","b");assertTrue(audio.items.isEmpty());
    }
    @Test public void restoredWaveStartsPausedAtAcknowledgedPosition() throws Exception {
        start();audio.position=12000;wave.close();audio.items.clear();wave=create();wave.restore();
        reply(1,0,"a","b","c","d","e");assertFalse(audio.play);assertEquals(12000,audio.position);
    }
    @Test public void offlineRestoreUsesSavedBoundedSnapshotPaused() throws Exception {
        start();audio.position=5000;wave.close();audio.items.clear();wave=create();wave.restore();
        callbacks.get(1).failure(0,"offline");shadowOf(Looper.getMainLooper()).idle();
        assertEquals("a",audio.current());assertEquals(5,audio.items.size());assertFalse(audio.play);
    }
    @Test public void expiredSessionClearsWaveAndStopsRetrying() throws Exception {
        start();wave.next();callbacks.get(1).failure(404,"gone");shadowOf(Looper.getMainLooper()).idle();
        assertFalse(wave.active());assertFalse(saved.contains("snapshot"));assertTrue(audio.items.isEmpty());
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(20));assertEquals(2,callbacks.size());
    }
    @Test public void malformedOversizedSnapshotCannotReplaceOrdinaryAudio() throws Exception {
        audio.set("ordinary");wave.start();reply(0,0,"a","b","c","d","e","f");
        assertEquals("ordinary",audio.current());assertFalse(wave.active());
    }
    @Test public void emptyLibraryDoesNotSpinAtEnd() throws Exception {
        wave.start();reply(0,0,null);assertTrue(audio.items.isEmpty());assertFalse(audio.play);assertEquals(1,callbacks.size());
    }
    @Test public void attachFetchesSameSessionAndRestoresTrackPositionPaused() throws Exception {
        final List<Boolean> results=new ArrayList<>();
        audio.play=true;audio.position=900;
        wave.attach(ID,"b",17000,results::add);
        assertEquals("/wave/sessions/"+ID,paths.get(0));assertEquals("",bodies.get(0));
        reply(0,4,"b","c","d");
        assertEquals(java.util.Collections.singletonList(true),results);
        assertEquals(ID,wave.sessionId());assertEquals("b",audio.current());assertEquals(17000,audio.position);assertFalse(audio.play);
    }
    @Test public void attachRejectsMismatchedCurrentTrackPaused() throws Exception {
        final List<Boolean> results=new ArrayList<>();audio.play=true;
        wave.attach(ID,"b",17000,results::add);reply(0,4,"a","b");
        assertEquals(java.util.Collections.singletonList(false),results);assertFalse(wave.active());assertFalse(audio.play);
    }
    @Test public void rendererFencingUsesClonedBodiesWithoutChangingRetryIdentity() throws Exception {
        wave.close();wave=new WavePlayback(audio.player,(method,path,body,callback)->{
            paths.add(path);bodies.add(body==null?"":body.toString());callbacks.add(callback);
        },track->new MediaItem.Builder().setMediaId(track.id).build(),saved,()->owner,tracks->{},new WavePlayback.Renderer(){
            public boolean enabled(){return true;}public String deviceId(){return "phone";}public long playbackEpoch(){return 17;}
        });
        wave.start();JSONObject create=new JSONObject(bodies.get(0));
        assertEquals("phone",create.getString("device_id"));assertEquals(17,create.getLong("playback_epoch"));
        callbacks.get(0).failure(0,"offline");shadowOf(Looper.getMainLooper()).idle();shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
        assertEquals(bodies.get(0),bodies.get(1));reply(1,0,"a","b");wave.next();
        JSONObject move=new JSONObject(bodies.get(2));assertEquals("phone",move.getString("device_id"));assertEquals(17,move.getLong("playback_epoch"));
        assertEquals(0,move.getInt("revision"));assertFalse(move.getString("operation_id").isEmpty());
    }
    @Test public void rendererConflictPausesDetachesAndFailsNavigationWithoutClearingQueue() throws Exception {
        start();final List<Boolean> results=new ArrayList<>();audio.play=true;wave.next(results::add);
        String current=audio.current();callbacks.get(1).failure(423,"wave_renderer_conflict");shadowOf(Looper.getMainLooper()).idle();
        assertEquals(java.util.Collections.singletonList(false),results);assertFalse(wave.active());assertFalse(audio.play);assertEquals(current,audio.current());
        assertEquals(2,callbacks.size());
    }
    @Test public void localSkipCannotOverwritePendingConnectCompletion() throws Exception {
        start();final List<Boolean> results=new ArrayList<>();wave.next(results::add);
        wave.next();assertEquals("b",audio.current());
        reply(1,1,"b","c");assertEquals(java.util.Collections.singletonList(true),results);
        wave.next();assertEquals("c",audio.current());
    }
    @Test public void detachFailsPendingNavigationCompletion() throws Exception {
        start();final List<Boolean> results=new ArrayList<>();wave.next(results::add);wave.detach();
        assertEquals(java.util.Collections.singletonList(false),results);
    }
    @Test public void navigationCompletionWaitsForWaveCursor() throws Exception {
        start();final int[] completed={0};wave.next(success->{assertTrue(success);completed[0]++;});
        assertEquals(0,completed[0]);reply(1,1,"b","c");assertEquals(1,completed[0]);
    }
    @Test public void detachInvalidatesInflightAndKeepsStagedPlayerQueue() throws Exception {
        start();wave.next();String staged=audio.current();wave.detach();reply(1,1,"b","c");
        assertFalse(wave.active());assertNull(wave.sessionId());assertEquals(staged,audio.current());
        wave.next();assertEquals(2,callbacks.size());
    }

    /** Synchronous timeline fake makes ordering and acknowledgement races deterministic. */
    private static final class Audio {
        final List<MediaItem> items = new ArrayList<>();
        final List<Player.Listener> listeners = new ArrayList<>();
        int index, repeat = Player.REPEAT_MODE_OFF, state = Player.STATE_READY;
        long position;
        boolean play, shuffle;
        final Player player = (Player) Proxy.newProxyInstance(Player.class.getClassLoader(),new Class[]{Player.class},(proxy,method,args)->{
            switch(method.getName()) {
                case "addListener": listeners.add((Player.Listener)args[0]);return null;
                case "removeListener": listeners.remove(args[0]);return null;
                case "getCurrentMediaItem": return items.isEmpty()?null:items.get(index);
                case "getCurrentMediaItemIndex": return index;
                case "getMediaItemCount": return items.size();
                case "getMediaItemAt": return items.get((int)args[0]);
                case "getCurrentPosition": return position;
                case "getPlayWhenReady": return play;
                case "getPlaybackState": return state;
                case "hasNextMediaItem": return index+1<items.size();
                case "setShuffleModeEnabled": shuffle=(boolean)args[0];return null;
                case "setRepeatMode": repeat=(int)args[0];return null;
                case "setMediaItems": items.clear();items.addAll((List<MediaItem>)args[0]);index=(int)args[1];position=(long)args[2];emit();return null;
                case "clearMediaItems": items.clear();index=0;position=0;return null;
                case "prepare": state=Player.STATE_READY;return null;
                case "setPlayWhenReady": play=(boolean)args[0];return null;
                case "pause": play=false;return null;
                case "seekToNextMediaItem": index++;position=0;emit();return null;
                case "seekTo": position=(long)args[0];return null;
                case "removeMediaItems": {
                    int from=(int)args[0],to=(int)args[1];items.subList(from,to).clear();if(to<=index)index-=to-from;return null;
                }
                case "addMediaItems": {
                    if(args.length==1)items.addAll((List<MediaItem>)args[0]);
                    else {int at=(int)args[0];List<MediaItem> added=(List<MediaItem>)args[1];items.addAll(at,added);if(at<=index)index+=added.size();}
                    return null;
                }
                default: throw new UnsupportedOperationException(method.getName());
            }
        });
        void set(String id) { items.clear();items.add(new MediaItem.Builder().setMediaId(id).build());index=0; }
        String current() { return items.isEmpty()?"":items.get(index).mediaId; }
        void emit() { for(Player.Listener listener:new ArrayList<>(listeners))listener.onMediaItemTransition(items.isEmpty()?null:items.get(index),Player.MEDIA_ITEM_TRANSITION_REASON_SEEK); }
    }
}
