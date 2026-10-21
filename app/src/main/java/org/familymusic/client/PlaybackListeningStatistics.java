package org.familymusic.client;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.ExoPlayer;
import org.json.JSONObject;

/** Observes the actual audio player, never the remote MediaSession projection. */
@UnstableApi
final class PlaybackListeningStatistics implements AutoCloseable {
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final ApiClient api;
    private final ExoPlayer player;
    private final ConnectPlayback connect;
    private final ListeningJournal journal;
    private ListeningTracker tracker;
    private String origin="", cookie="";
    private boolean closed;
    private boolean loading;
    private final Player.Listener listener=new Player.Listener() {
        @Override public void onMediaItemTransition(MediaItem item,int reason) {
            if(tracker!=null) {
                if(reason==Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT||reason==Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)tracker.finish();
                else tracker.interrupt();
            }
        }
        @Override public void onPositionDiscontinuity(Player.PositionInfo oldPosition,Player.PositionInfo newPosition,int reason) { if(tracker!=null)tracker.interrupt(); }
        @Override public void onIsPlayingChanged(boolean playing) { if(tracker!=null)tracker.interrupt(); }
        @Override public void onPlaybackStateChanged(int state) { if(tracker!=null)tracker.interrupt(); }
        @Override public void onPlaybackParametersChanged(androidx.media3.common.PlaybackParameters value) { if(tracker!=null)tracker.interrupt(); }
    };
    PlaybackListeningStatistics(Context context,ExoPlayer player,ConnectPlayback connect) {
        this.api=new ApiClient(context); this.player=player; this.connect=connect;
        journal=new ListeningJournal(context);
        player.addListener(listener); handler.post(tick);
    }
    private final Runnable tick=new Runnable() {
        public void run() {
            if(closed)return;
            String nextOrigin=api.origin(), nextCookie=api.cookie();
            if(!nextOrigin.equals(origin)||!nextCookie.equals(cookie)) {
                if(tracker!=null)tracker.close(); tracker=null; origin=nextOrigin; cookie=nextCookie;
                if(!cookie.isEmpty()) {
                    tracker=createTracker(origin,cookie); loading=true;
                    ListeningTracker expected=tracker;
                    journal.load(ListeningJournal.owner(origin,cookie),value->{
                        if(tracker!=expected||closed)return;
                        tracker.restore(value);loading=false;
                    });
                }
            }
            if(tracker!=null&&!loading) {
                MediaItem item=player.getCurrentMediaItem();
                boolean executing=connect.systemDestination()==ConnectCommandRouter.Destination.LOCAL&&!connect.preparing();
                tracker.tick(SystemClock.elapsedRealtime(),new ListeningTracker.Sample(item==null?null:item.mediaId,
                    connect.manager.deviceId(),player.getCurrentPosition(),player.getPlaybackParameters().speed,
                    executing&&player.isPlaying()&&player.getPlaybackState()==Player.STATE_READY));
            }
            handler.postDelayed(this,1000);
        }
    };
    private ListeningTracker createTracker(String sessionOrigin,String sessionCookie) {
        return new ListeningTracker(new ListeningTracker.Transport() {
            private void request(String method,String path,JSONObject body,ApiClient.Callback callback) {
                api.sessionRequest(method,path,body,sessionOrigin,sessionCookie,new ApiClient.Callback() {
                    private boolean valid(){return !closed&&sessionOrigin.equals(api.origin())&&sessionCookie.equals(api.cookie());}
                    public void success(JSONObject value){handler.post(()->{if(valid())callback.success(value);});}
                    public void failure(String message){failure(0,message);}
                    public void failure(int status,String message){handler.post(()->{if(valid())callback.failure(status,message);});}
                });
            }
            public void settings(ApiClient.Callback callback){request("GET","/statistics/settings",null,callback);}
            public void event(JSONObject body,ApiClient.Callback callback){request("POST","/statistics/events",body,callback);}
        },value->journal.save(ListeningJournal.owner(sessionOrigin,sessionCookie),value),System::currentTimeMillis);
    }
    void pauseCollection(int generation) {
        // Keep preference polling alive even if the form closes before its ACK.
        // An old enabled response must not undo the local privacy stop.
        if(tracker!=null)tracker.pauseForSettings(generation);
    }
    void refreshCollection() { if(tracker!=null)tracker.close();tracker=null;loading=false;origin="";cookie=""; }
    public void close() {
        closed=true; handler.removeCallbacksAndMessages(null); player.removeListener(listener);
        if(tracker!=null) {
            if(origin.equals(api.origin())&&cookie.equals(api.cookie()))tracker.suspend();
            else tracker.close();
        }
        journal.close();
        api.close();
    }
}
