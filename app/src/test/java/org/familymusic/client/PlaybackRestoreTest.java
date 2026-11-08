package org.familymusic.client;

import java.util.Arrays;
import java.util.Collections;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class PlaybackRestoreTest {
    private Track track(String id)throws Exception {
        return new Track(new JSONObject().put("id",id).put("title",id).put("duration_seconds",120));
    }
    private JSONObject saved(String current,double seconds)throws Exception {
        return new JSONObject().put("queue",new JSONArray(Arrays.asList("a","b","c")))
                .put("track_id",current).put("position_seconds",seconds).put("queue_source","Мне нравится");
    }
    @Test public void restoreUsesSavedIdsRatherThanTheResolveResponseOrder()throws Exception {
        PlaybackRestorePlan plan=new PlaybackRestorePlan(saved("b",12.345),Arrays.asList(track("c"),track("a"),track("b")));
        assertEquals("a",plan.tracks.get(0).id);assertEquals("b",plan.tracks.get(1).id);assertEquals("c",plan.tracks.get(2).id);
        assertEquals(1,plan.index);assertEquals(12345,plan.positionMs);assertEquals("Мне нравится",plan.source);
    }
    @Test public void missingCurrentTrackNeverAppliesItsPositionToADifferentTrack()throws Exception {
        PlaybackRestorePlan plan=new PlaybackRestorePlan(saved("b",90),Arrays.asList(track("c"),track("a")));
        assertEquals("a",plan.tracks.get(0).id);assertEquals(0,plan.index);assertEquals(0,plan.positionMs);
    }
    @Test public void missingOtherTracksDoNotLoseCurrentTrackPosition()throws Exception {
        PlaybackRestorePlan plan=new PlaybackRestorePlan(saved("c",17.25),Collections.singletonList(track("c")));
        assertEquals(0,plan.index);assertEquals(17250,plan.positionMs);
    }
    @Test public void invalidPositionsAreBoundedAndEmptyQueueIsSafe()throws Exception {
        assertEquals(0,new PlaybackRestorePlan(saved("a",-1),Collections.singletonList(track("a"))).positionMs);
        assertEquals(120000,new PlaybackRestorePlan(saved("a",999999),Collections.singletonList(track("a"))).positionMs);
        assertEquals(0,new PlaybackRestorePlan(saved("a",1).put("position_seconds","NaN"),Collections.singletonList(track("a"))).positionMs);
        assertTrue(new PlaybackRestorePlan(saved("a",1),Collections.emptyList()).tracks.isEmpty());
    }
    @Test public void restoreCannotCrossControllerServerSessionOrQueueGeneration() {
        Object controller=new Object();PlaybackRestoreGuard guard=new PlaybackRestoreGuard(controller,"https://music.example.com","session-a",3);
        assertTrue(guard.accepts(controller,"https://music.example.com","session-a",3,0,false));
        assertFalse(guard.accepts(new Object(),"https://music.example.com","session-a",3,0,false));
        assertFalse(guard.accepts(null,"https://music.example.com","session-a",3,0,false));
        assertFalse(guard.accepts(controller,"https://other.example.com","session-a",3,0,false));
        assertFalse(guard.accepts(controller,"https://music.example.com","session-b",3,0,false));
        assertFalse(guard.accepts(controller,"https://music.example.com","session-a",4,0,false));
        assertFalse(guard.accepts(controller,"https://music.example.com","session-a",3,1,false));
        assertFalse(guard.accepts(controller,"https://music.example.com","session-a",3,0,true));
    }
}
