package org.familymusic.client;

import android.app.Application;
import android.content.Context;
import android.media.AudioManager;
import android.os.Looper;
import androidx.media3.common.C;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.SilenceMediaSource;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAudioManager;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class MusicAudioPolicyTest {
    private static final class Fixture implements AutoCloseable {
        final Context context = RuntimeEnvironment.getApplication();
        final ShadowAudioManager audio = Shadows.shadowOf((AudioManager) context.getSystemService(Context.AUDIO_SERVICE));
        final ExoPlayer player = new ExoPlayer.Builder(context).build();
        Fixture() {
            MusicAudioPolicy.configure(player);
        }
        void start() {
            player.setMediaSource(new SilenceMediaSource.Factory().setDurationUs(60_000_000).createMediaSource());
            player.prepare();
            player.play();
            pump();
        }
        void pump() {
            for (int i = 0; i < 5; i++) {
                Shadows.shadowOf(player.getPlaybackLooper()).idle();
                Shadows.shadowOf(Looper.getMainLooper()).idle();
            }
        }
        void focus(int change) {
            ShadowAudioManager.AudioFocusRequest request = audio.getLastAudioFocusRequest();
            assertNotNull("Local playback must request system audio focus", request);
            AudioManager.OnAudioFocusChangeListener listener = org.robolectric.util.ReflectionHelpers.callInstanceMethod(
                    request.audioFocusRequest, "getOnAudioFocusChangeListener");
            listener.onAudioFocusChange(change);
            pump();
        }
        public void close() { player.release(); }
    }

    @Test public void transientCallSuppressesPlaybackAndFocusGainRestoresIt() {
        try (Fixture f = new Fixture()) {
            f.start();
            assertEquals(C.USAGE_MEDIA, f.player.getAudioAttributes().usage);
            f.focus(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT);
            assertEquals(Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS, f.player.getPlaybackSuppressionReason());
            assertTrue(f.player.getPlayWhenReady());
            f.focus(AudioManager.AUDIOFOCUS_GAIN);
            assertEquals(Player.PLAYBACK_SUPPRESSION_REASON_NONE, f.player.getPlaybackSuppressionReason());
        }
    }

    @Test public void userPauseDuringCallPreventsAutomaticResume() {
        try (Fixture f = new Fixture()) {
            f.start();
            f.focus(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT);
            f.player.pause();
            f.focus(AudioManager.AUDIOFOCUS_GAIN);
            assertFalse(f.player.getPlayWhenReady());
        }
    }

    @Test public void permanentFocusLossStopsPlaybackIntent() {
        try (Fixture f = new Fixture()) {
            f.start();
            f.focus(AudioManager.AUDIOFOCUS_LOSS);
            assertFalse(f.player.getPlayWhenReady());
        }
    }
}
