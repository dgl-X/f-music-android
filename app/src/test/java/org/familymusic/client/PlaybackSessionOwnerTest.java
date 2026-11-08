package org.familymusic.client;

import android.app.Application;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class PlaybackSessionOwnerTest {
    @Test public void liveServiceQueueBelongsToItsCapturedServerAndSession()throws Exception {
        // Do not create ExoPlayer: this test covers the ownership boundary only.
        PlaybackService service=Robolectric.buildService(PlaybackService.class).get();
        var active=PlaybackService.class.getDeclaredField("activeInstance");active.setAccessible(true);
        Object previous=active.get(null);
        var origin=PlaybackService.class.getDeclaredField("ownerOrigin");origin.setAccessible(true);
        var cookie=PlaybackService.class.getDeclaredField("cookie");cookie.setAccessible(true);
        origin.set(service,"https://music.example.com");cookie.set(service,"session-a");
        try {
            active.set(null,service);
            assertTrue(PlaybackService.ownsSession("https://music.example.com","session-a"));
            assertFalse(PlaybackService.ownsSession("https://other.example.com","session-a"));
            assertFalse(PlaybackService.ownsSession("https://music.example.com","session-b"));
            assertFalse(PlaybackService.ownsSession("https://music.example.com",""));
            active.set(null,null);
            assertFalse(PlaybackService.ownsSession("https://music.example.com","session-a"));
        } finally {active.set(null,previous);}
    }
}
