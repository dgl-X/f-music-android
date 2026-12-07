package org.familymusic.client;

import android.app.Application;
import android.os.Looper;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class DiscoveryPlaybackTest {
    private static final class Fixture {
        List<MediaItem> queue = new ArrayList<>();
        List<ApiClient.Callback> callbacks = new ArrayList<>();
        Player.Listener listener;
        boolean ready, owner = true;
        int state = Player.STATE_IDLE;
        int selectedIndex = -1;
        final Player player = (Player) Proxy.newProxyInstance(Player.class.getClassLoader(),
                new Class[]{Player.class}, (proxy,method,args) -> {
                    switch (method.getName()) {
                        case "addListener": listener=(Player.Listener)args[0]; return null;
                        case "getCurrentMediaItem": return queue.isEmpty()?null:queue.get(0);
                        case "getMediaItemCount": return queue.size();
                        case "getMediaItemAt": return queue.get((int)args[0]);
                        case "getCurrentMediaItemIndex": return 0;
                        case "getPlaybackState": return state;
                        case "getPlayWhenReady": return ready;
                        case "getPlayerError": return null;
                        case "setPlayWhenReady": ready=(boolean)args[0]; return null;
                        case "pause": ready=false; return null;
                        case "seekTo": selectedIndex=(int)args[0]; return null;
                        case "play": ready=true; return null;
                        case "setMediaItems": queue=new ArrayList<>((List<MediaItem>)args[0]); return null;
                        case "removeMediaItem": queue.remove((int)args[0]); return null;
                        case "addMediaItems": queue.addAll((List<MediaItem>)args[0]); return null;
                        default:
                            if(method.getReturnType()==boolean.class)return false;
                            if(method.getReturnType()==int.class)return 0;
                            if(method.getReturnType()==long.class)return 0L;
                            return null;
                    }
                });
        final DiscoveryPlayback discovery = new DiscoveryPlayback(player,
                (method,path,body,callback)->callbacks.add(callback),
                track->new MediaItem.Builder().setMediaId(track.id).build(),()->owner);
        void reply(int request, String... ids) throws Exception {
            JSONArray items = new JSONArray();
            for (String id : ids) items.put(new JSONObject().put("id", "hitmos:" + id).put("discovery_external", true).put("source_id",id).put("title","Song "+id).put("artist","Artist"));
            callbacks.get(request).success(new JSONObject().put("items", items));
            Shadows.shadowOf(Looper.getMainLooper()).idle();
        }
    }

    @Test public void delayedRefillPreservesPause() throws Exception {
        Fixture f=new Fixture();
        f.discovery.start(); f.reply(0,"1");
        f.state=Player.STATE_ENDED;
        f.listener.onPlaybackStateChanged(Player.STATE_ENDED);
        f.player.pause();
        f.reply(1,"2");
        assertFalse(f.ready);
        assertEquals(2,f.queue.size());
        f.discovery.close();
    }

    @Test public void changingAccountDiscardsResponseAndReleasesLoading() throws Exception {
        Fixture f=new Fixture();
        f.discovery.start(); f.owner=false; f.reply(0,"1");
        assertTrue(f.queue.isEmpty());
        assertFalse(f.discovery.loading());
        assertFalse(f.discovery.active());
        f.discovery.close();
    }

    @Test public void normalTrackSelectionCancelsPendingDiscoveryStart() throws Exception {
        Fixture f=new Fixture();
        f.discovery.start();
        f.queue.add(new MediaItem.Builder().setMediaId("local").build());
        f.listener.onMediaItemTransition(f.queue.get(0),Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED);
        f.reply(0,"1");
        assertEquals("local",f.queue.get(0).mediaId);
        assertFalse(f.discovery.active());
        f.discovery.close();
    }

    @Test public void selectingDiscoveryKeepsTheEntireQueueAndRejectsForeignOwner() throws Exception {
        Fixture f = new Fixture();
        f.discovery.start(); f.reply(0, "1", "2", "3");
        assertEquals(3, f.discovery.queue().size());
        f.discovery.select("hitmos:2");
        assertEquals(1, f.selectedIndex);
        assertEquals(3, f.queue.size());
        assertTrue(f.ready);
        f.discovery.select("hitmos:999");
        assertEquals(1, f.selectedIndex);
        f.owner = false;
        f.discovery.select("hitmos:1");
        assertEquals(1, f.selectedIndex);
        assertTrue(f.discovery.queue().isEmpty());
        f.discovery.close();
    }
    @Test public void confirmedDislikeRemovesOnlyTheSelectedTrackAndKeepsPlayback() throws Exception {
        Fixture f=new Fixture();f.discovery.start();f.reply(0,"1","2");f.state=Player.STATE_READY;
        int[] done={0};
        f.discovery.feedback(f.discovery.track("hitmos:1"),true,message->{assertEquals("",message);done[0]++;});
        assertEquals(2,f.queue.size());
        f.callbacks.get(1).success(new JSONObject());Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertEquals(1,f.queue.size());assertEquals("hitmos:2",f.queue.get(0).mediaId);
        assertEquals(1,done[0]);assertTrue(f.ready);assertTrue(f.discovery.active());
        f.discovery.close();
    }
}
