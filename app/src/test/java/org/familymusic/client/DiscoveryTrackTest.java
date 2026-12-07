package org.familymusic.client;

import android.app.Application;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class DiscoveryTrackTest {
    @Test public void externalStreamSurvivesMetadataRoundTripWithoutBecomingFederation() throws Exception {
        Track track = new Track(new JSONObject().put("id","hitmos:123")
                .put("source_id","123").put("discovery_external",true)
                .put("title","Track").put("stream_url","/api/v1/hitmos/stream?source_id=123"));
        Track restored = new Track(track.toJson());
        assertTrue(restored.external);
        assertFalse(restored.remote);
        assertEquals("123",restored.sourceId);
        assertEquals("/api/v1/hitmos/stream?source_id=123",restored.streamPath("aac_192"));
    }
}
