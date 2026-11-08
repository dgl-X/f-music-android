package org.familymusic.client;

import android.app.Application;
import androidx.media3.common.PlaybackException;
import java.net.SocketTimeoutException;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class RemotePlaybackTimeoutTest {
    @Test public void timedOutRemoteSourceGetsOneRetryThenSkip() {
        PlaybackException error = new PlaybackException("read timed out", new SocketTimeoutException(),
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT);
        assertTrue(PlaybackService.isUnavailableRemote(error, "remote:track"));
        PlaybackRetryGuard guard = new PlaybackRetryGuard();
        guard.transition("remote:track");
        int budget = PlaybackService.isUnavailableRemote(error, "remote:track") ? 1 : PlaybackRetryGuard.MAX_ATTEMPTS;
        assertTrue(guard.onError("remote:track", budget).retry);
        assertFalse(guard.onError("remote:track", budget).retry);
    }

    @Test public void nestedSocketTimeoutIsRecognizedButLocalMusicKeepsItsNormalRetryBudget() {
        PlaybackException error = new PlaybackException("network", new java.io.IOException(new SocketTimeoutException()),
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED);
        assertTrue(PlaybackService.isUnavailableRemote(error, "remote:track"));
        assertFalse(PlaybackService.isUnavailableRemote(error, "local-track"));
        assertFalse(PlaybackService.isUnavailableRemote(error, null));
    }

    @Test public void unrelatedRemoteDecodeFailureIsNotMistakenForAnUnavailableNode() {
        PlaybackException error = new PlaybackException("decode failed", null,
                PlaybackException.ERROR_CODE_DECODING_FAILED);
        assertFalse(PlaybackService.isUnavailableRemote(error, "remote:track"));
    }
}
