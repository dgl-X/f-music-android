package org.familymusic.client;

import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class TrackTagChangesTest {
    @Test public void submittedValuesAreTrimmedAndApplyOnlyWhenRequested() throws Exception {
        Track track = new Track(new JSONObject().put("id", "fixture").put("title", "Исходное"));
        TrackTagChanges changes = new TrackTagChanges(" Трек ", " Артист ", " Альбом ", " Жанр ", "2024");
        assertEquals("Исходное", track.title);
        assertEquals("Трек", changes.body().getString("title"));
        changes.applyTo(track);
        assertEquals("Трек", track.title);
        assertEquals("Артист", track.artist);
        assertEquals("Альбом", track.album);
        assertEquals("Жанр", track.genre);
        assertEquals(Integer.valueOf(2024), track.year);
    }

    @Test public void emptyOptionalFieldsClearMetadataUsingExistingPayloadShape() throws Exception {
        Track track = new Track(new JSONObject().put("id", "fixture").put("year", 2024));
        TrackTagChanges changes = new TrackTagChanges("Трек", "Артист", " ", " ", " ");
        assertEquals("", changes.body().getString("year"));
        changes.applyTo(track);
        assertNull(track.year);
        assertEquals("", track.album);
        assertEquals("", track.genre);
    }

    @Test public void fieldLengthMatchesServerUtf16LimitInPayloadAndLocalCopy() throws Exception {
        String longText = "Я".repeat(300);
        TrackTagChanges changes = new TrackTagChanges(longText, longText, longText, longText, "1000");
        JSONObject body = changes.body();
        for (String field : new String[]{"title", "artist", "album", "genre"}) assertEquals(240, body.getString(field).length());
        Track track = new Track(new JSONObject().put("id", "fixture"));
        changes.applyTo(track);
        assertEquals(body.getString("album"), track.album);
        assertEquals(Integer.valueOf(1000), track.year);
    }

    @Test public void invalidYearIsRejectedBeforeRequestIncludingOverflow() {
        for (String year : new String[]{"999", "10000", "9999999999999999999", "abc", "2024.5"}) {
            try { new TrackTagChanges("Трек", "Артист", "", "", year); fail(year); }
            catch (IllegalArgumentException expected) { assertEquals("Некорректный год", expected.getMessage()); }
        }
        assertEquals(Integer.valueOf(9999), new TrackTagChanges("Трек", "Артист", "", "", "9999").year);
    }

    @Test public void requiredFieldsAreCheckedAndPayloadMutationCannotChangeSnapshot() throws Exception {
        try { new TrackTagChanges(" ", "Артист", "", "", ""); fail(); }
        catch (IllegalArgumentException expected) { assertEquals("Название и исполнитель обязательны", expected.getMessage()); }
        TrackTagChanges changes = new TrackTagChanges("Трек", "Артист", "Альбом", "", "");
        changes.body().put("album", "Чужое значение");
        assertEquals("Альбом", changes.body().getString("album"));
    }
}
