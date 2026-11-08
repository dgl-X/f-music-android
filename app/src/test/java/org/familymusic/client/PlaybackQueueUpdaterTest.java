package org.familymusic.client;

import android.app.Application;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Timeline;
import androidx.media3.exoplayer.ExoPlayer;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28, application=Application.class)
public class PlaybackQueueUpdaterTest {
    private MediaItem item(String id) { return new MediaItem.Builder().setMediaId(id).setUri("file:///"+id+".mp3").build(); }

    @Test public void catalogExpansionKeepsCurrentPeriodPositionAndPauseIntent() {
        for (boolean playing : new boolean[]{false,true}) {
            ExoPlayer player=new ExoPlayer.Builder(RuntimeEnvironment.getApplication()).build();
            try {
                player.setMediaItems(List.of(item("old"),item("current"),item("gone")),1,12500);
                player.setPlayWhenReady(playing);
                Object uid=player.getCurrentTimeline().getUidOfPeriod(player.getCurrentPeriodIndex());
                MediaItem current=player.getCurrentMediaItem();
                assertTrue(PlaybackQueueUpdater.retainCurrent(player,List.of(item("a"),item("b"),item("current"),item("c"))));
                assertSame(current,player.getCurrentMediaItem());
                assertEquals(uid,player.getCurrentTimeline().getUidOfPeriod(player.getCurrentPeriodIndex()));
                assertEquals(12500,player.getCurrentPosition());
                assertEquals(playing,player.getPlayWhenReady());
                assertEquals(2,player.getCurrentMediaItemIndex());
                assertEquals(4,player.getMediaItemCount());
                assertEquals("a",player.getMediaItemAt(0).mediaId);assertEquals("c",player.getMediaItemAt(3).mediaId);
            } finally {player.release();}
        }
    }

    @Test public void unchangedQueueDoesNotReplaceAnyPeriodAndMissingCurrentDoesNotMutateQueue() {
        ExoPlayer player=new ExoPlayer.Builder(RuntimeEnvironment.getApplication()).build();
        try {
            player.setMediaItems(List.of(item("a"),item("b")),0,900);
            Timeline before=player.getCurrentTimeline();
            assertTrue(PlaybackQueueUpdater.retainCurrent(player,List.of(item("a"),item("b"))));
            assertSame(before,player.getCurrentTimeline());
            assertFalse(PlaybackQueueUpdater.retainCurrent(player,List.of(item("other"))));
            assertSame(before,player.getCurrentTimeline());
            assertEquals(900,player.getCurrentPosition());
        } finally {player.release();}
    }
}
