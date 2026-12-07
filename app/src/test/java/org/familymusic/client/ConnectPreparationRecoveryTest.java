package org.familymusic.client;

import android.app.Application;
import androidx.media3.exoplayer.ExoPlayer;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class ConnectPreparationRecoveryTest {
    @Test public void preparationTimeoutNotifiesSessionAndNeverStartsAudio()throws Exception {
        var context=RuntimeEnvironment.getApplication();
        context.getSharedPreferences("session",0).edit().clear().putString("server_origin","http://127.0.0.1:9").commit();ApiClient.initialize(context);
        ExoPlayer player=new ExoPlayer.Builder(context).build();
        ConnectPlayback connect=new ConnectPlayback(context,player);
        try {
            var field=ConnectPlayback.class.getDeclaredField("preparing");field.setAccessible(true);field.setBoolean(connect,true);
            int[] changes={0};connect.sessionStateListener(()->changes[0]++);
            player.setPlayWhenReady(true);
            connect.finishPreparationPaused();
            assertFalse(connect.preparing());assertFalse(player.getPlayWhenReady());
            assertEquals(1,changes[0]);assertEquals("paused",connect.snapshot().optString("playback_status"));
        } finally {connect.close();player.release();}
    }
    @Test public void waveTransferTimeoutFailsOnceAndIgnoresLateResponse() throws Exception {
        var context=RuntimeEnvironment.getApplication();ExoPlayer player=new ExoPlayer.Builder(context).build();
        ConnectPlayback connect=new ConnectPlayback(context,player);
        final ApiClient.Callback[] reply={null};final int[] completed={0};
        WavePlayback wave=new WavePlayback(player,(method,path,body,callback)->reply[0]=callback,
                track->new androidx.media3.common.MediaItem.Builder().setMediaId(track.id).setUri("https://music.test/"+track.id).build(),
                context.getSharedPreferences("wave-connect-timeout",0),()->true,tracks->{});
        try {
            connect.wave(wave);
            connect.command("transfer",new JSONObject().put("wave_session_id","11111111-1111-4111-8111-111111111111")
                    .put("track_id","a").put("position_seconds",12).put("transfer_prepare",true),
                    (success,error)->{assertFalse(success);completed[0]++;});
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(36));
            assertEquals(1,completed[0]);assertFalse(connect.preparing());assertFalse(wave.active());
            JSONObject session=new JSONObject().put("id","11111111-1111-4111-8111-111111111111").put("source","all")
                    .put("revision",0).put("current",new JSONObject().put("id","a")).put("next",new org.json.JSONArray());
            reply[0].success(new JSONObject().put("session",session));
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            assertEquals(1,completed[0]);assertFalse(wave.active());assertFalse(player.getPlayWhenReady());
        } finally {wave.close();connect.close();player.release();}
    }
    @Test public void snapshotCarriesOnlyAttachedWaveSession()throws Exception {
        var context=RuntimeEnvironment.getApplication();ExoPlayer player=new ExoPlayer.Builder(context).build();
        ConnectPlayback connect=new ConnectPlayback(context,player);
        final ApiClient.Callback[] reply={null};
        WavePlayback wave=new WavePlayback(player,(method,path,body,callback)->reply[0]=callback,
                track->new androidx.media3.common.MediaItem.Builder().setMediaId(track.id).setUri("https://music.test/"+track.id).build(),
                context.getSharedPreferences("wave-connect-snapshot",0),()->true,tracks->{});
        try {
            connect.wave(wave);wave.start();
            JSONObject current=new JSONObject().put("id","a");
            JSONObject session=new JSONObject().put("id","11111111-1111-4111-8111-111111111111").put("source","all")
                    .put("revision",0).put("current",current).put("next",new org.json.JSONArray());
            reply[0].success(new JSONObject().put("session",session));
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            assertEquals(session.getString("id"),connect.snapshot().getString("wave_session_id"));
            wave.detach();assertTrue(connect.snapshot().isNull("wave_session_id"));
        } finally {wave.close();connect.close();player.release();}
    }
}
