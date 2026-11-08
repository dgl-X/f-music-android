package org.familymusic.client;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = android.app.Application.class)
public class TrackPlaylistChoicesTest {
    @Test public void localChoicesExcludeSourceAndKeepDistinctRequestSemantics() throws Exception {
        Track track = new Track(new JSONObject().put("id", "song"));
        JSONArray playlists = new JSONArray()
                .put(new JSONObject().put("id", "source").put("title", "Исходный"))
                .put(new JSONObject().put("id", "target").put("title", "Цель"));
        TrackPlaylistChoices choices = new TrackPlaylistChoices(track, "source", "Исходный", playlists);
        assertArrayEquals(new String[]{"Убрать из «Исходный»", "Добавить в «Цель»"}, choices.labels());
        assertEquals(TrackPlaylistChoices.Operation.REMOVE, choices.get(0).operation);
        assertEquals("/playlists/source/tracks/song", choices.get(0).path);
        assertEquals(TrackPlaylistChoices.Operation.ADD, choices.get(1).operation);
        assertEquals("/playlists/target/tracks", choices.get(1).path);
        assertEquals("song", choices.get(1).body().getString("track_id"));
    }

    @Test public void remoteChoicesEncodeReferenceAndSendEmptyBody() throws Exception {
        Track track = new Track(new JSONObject().put("id", "remote-song").put("remote", true)
                .put("remote_ref", "node/a?x=1&y=2"));
        TrackPlaylistChoices choices = new TrackPlaylistChoices(track, "source", "Исходный",
                new JSONArray().put(new JSONObject().put("id", "target").put("title", "Цель")));
        assertEquals("/playlists/source/remote?ref=node%2Fa%3Fx%3D1%26y%3D2", choices.get(0).path);
        assertEquals("/playlists/target/remote?ref=node%2Fa%3Fx%3D1%26y%3D2", choices.get(1).path);
        assertEquals(0, choices.get(1).body().length());
    }

    @Test public void snapshotsAreUnaffectedByJsonLabelsOrPayloadMutation() throws Exception {
        JSONObject playlist = new JSONObject().put("id", "target").put("title", "Цель");
        TrackPlaylistChoices choices = new TrackPlaylistChoices(new Track(new JSONObject().put("id", "song")),
                "", "", new JSONArray().put(playlist));
        playlist.put("id", "different").put("title", "Другое");
        choices.labels()[0] = "Changed";
        choices.get(0).body().put("track_id", "wrong");
        assertEquals("Добавить в «Цель»", choices.labels()[0]);
        assertEquals("/playlists/target/tracks", choices.get(0).path);
        assertEquals("song", choices.get(0).body().getString("track_id"));
    }

    @Test public void missingListCanStillOfferRemovalAndMalformedRowsAreSkipped() throws Exception {
        Track track = new Track(new JSONObject().put("id", "song"));
        assertTrue(new TrackPlaylistChoices(track, "", "", null).isEmpty());
        TrackPlaylistChoices choices = new TrackPlaylistChoices(track, "source", "Исходный",
                new JSONArray().put(JSONObject.NULL));
        assertFalse(choices.isEmpty());
        assertArrayEquals(new String[]{"Убрать из «Исходный»"}, choices.labels());
    }
}
