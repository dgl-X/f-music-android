package org.familymusic.client;

import android.app.Application;
import android.os.Bundle;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class ProblemReportBuilderTest {
    @Test public void noCurrentItemProducesEmptyTrackState() throws Exception {
        assertEquals(0, ProblemReportBuilder.trackState(null, null).length());
    }
    @Test public void metadataAndDurationFallbackKeepOriginalPayloadShape() throws Exception {
        Bundle extras = new Bundle(); extras.putLong("server_duration_ms", 123456);
        MediaItem item = new MediaItem.Builder().setMediaId("fixture")
                .setMediaMetadata(new MediaMetadata.Builder().setTitle("Трек").setExtras(extras).build()).build();
        JSONObject state = ProblemReportBuilder.trackState(item, null);
        assertEquals("fixture", state.getString("id"));
        assertEquals("Трек", state.getString("title"));
        assertEquals("", state.getString("artist"));
        assertEquals(123.456, state.getDouble("server_duration_seconds"), .0001);
    }
    @Test public void resolvedTrackDurationTakesPriorityWithoutChangingMediaMetadata() throws Exception {
        Track track = new Track(new JSONObject().put("id", "resolved").put("duration_seconds", 180));
        MediaItem item = new MediaItem.Builder().setMediaId("playing").build();
        JSONObject state = ProblemReportBuilder.trackState(item, track);
        assertEquals("playing", state.getString("id"));
        assertEquals(180, state.getDouble("server_duration_seconds"), 0);
        assertEquals("", state.getString("title"));
    }
    @Test public void remoteReportUsesActiveQueueAndRetainsPhoneStateSeparately() throws Exception {
        JSONObject localPlayer = new JSONObject().put("playing", false).put("position_ms", 99);
        JSONObject localQueue = new JSONObject().put("count", 2300).put("shuffle", false);
        JSONObject details = new JSONObject().put("player", localPlayer).put("queue", localQueue);
        JSONObject remote = new JSONObject().put("track_id", "remote-song").put("playing", true)
                .put("is_playing", false).put("buffering", true).put("position_seconds", 12.5)
                .put("duration_seconds", 90).put("queue_source", "Remote album").put("shuffle", true)
                .put("queue", new org.json.JSONArray().put("other").put("remote-song"))
                .put("shuffle_order", new org.json.JSONArray().put("remote-song").put("other"))
                .put("repeat_mode", "all").put("playback_epoch", 5);
        Track stale = new Track(new JSONObject().put("id", "stale").put("title", "Old title"));
        ProblemReportBuilder.applyRemoteState(details, remote, stale);
        assertEquals("connect_remote", details.getString("playback_scope"));
        assertSame(localPlayer, details.getJSONObject("local_player"));
        assertSame(localQueue, details.getJSONObject("local_queue"));
        assertEquals("remote-song", details.getJSONObject("track").getString("id"));
        assertFalse(details.getJSONObject("track").has("title"));
        JSONObject queue = details.getJSONObject("queue"), player = details.getJSONObject("player");
        assertEquals(2, queue.getInt("count")); assertEquals(1, queue.getInt("index"));
        assertTrue(queue.getBoolean("shuffle")); assertEquals(2, queue.getInt("repeat")); assertEquals("all", queue.getString("repeat_mode"));
        assertEquals(2, queue.getInt("shuffle_order_count"));
        assertFalse(player.getBoolean("playing")); assertTrue(player.getBoolean("play_when_ready"));
        assertTrue(player.getBoolean("buffering")); assertEquals(12500, player.getLong("position_ms"));
    }

    @Test public void remoteReportResolvesMetadataOnlyForMatchingTrackAndHandlesMissingQueue() throws Exception {
        JSONObject details = new JSONObject();
        Track track = new Track(new JSONObject().put("id", "song").put("title", "Song"));
        ProblemReportBuilder.applyRemoteState(details, new JSONObject().put("track_id", "song"), track);
        assertEquals("Song", details.getJSONObject("track").getString("title"));
        assertEquals(0, details.getJSONObject("queue").getInt("count"));
        assertEquals(-1, details.getJSONObject("queue").getInt("index"));
    }

    @Test public void collectionFailurePreservesDescriptionAndDeviceEnvelope() throws Exception {
        Application context = RuntimeEnvironment.getApplication();
        JSONObject report = new ProblemReportBuilder(context, null, null, null)
                .build("Описание", null, null, "", false, null);
        assertEquals("Описание", report.getString("description"));
        assertTrue(report.has("app_version"));
        assertTrue(report.has("device"));
        assertTrue(report.has("android_version"));
        assertFalse(report.has("details"));
    }
}
