package org.familymusic.client;

import android.app.Application;
import androidx.media3.exoplayer.ExoPlayer;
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
}
