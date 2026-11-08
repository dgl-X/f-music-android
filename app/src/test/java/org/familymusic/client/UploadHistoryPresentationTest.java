package org.familymusic.client;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class UploadHistoryPresentationTest {
    private JSONObject upload(String state, long received, long total) throws Exception {
        return new JSONObject().put("filename", "track.flac").put("status", state)
                .put("received_bytes", received).put("total_bytes", total);
    }

    @Test public void uploadProgressUsesReceivedBytesAndClampsAtOneHundred() throws Exception {
        assertEquals("track.flac\nЗагружается · 25%", UploadHistoryPresentation.row(upload("uploading", 25, 100), true));
        assertEquals("track.flac\nЗагружается · 100%", UploadHistoryPresentation.row(upload("uploading", 200, 100), true));
        assertEquals("track.flac\nЗагружается · 0%", UploadHistoryPresentation.row(upload("uploading", 20, 0), true));
    }

    @Test public void managerSummaryOmitsProgressAndRetainsFailure() throws Exception {
        assertEquals("track.flac\nЗагружается", UploadHistoryPresentation.row(upload("uploading", 25, 100), false));
        assertEquals("track.flac\nОшибка · Не удалось прочитать файл",
                UploadHistoryPresentation.row(upload("failed", 0, 100).put("error", "Не удалось прочитать файл"), false));
    }

    @Test public void completedAndUnknownStatusesNeverShowUploadProgress() throws Exception {
        assertEquals("track.flac\nГотово", UploadHistoryPresentation.row(upload("ready", 100, 100), true));
        assertEquals("track.flac\nfuture_status", UploadHistoryPresentation.row(upload("future_status", 50, 100), true));
        assertEquals("Обрабатывается", UploadHistoryPresentation.status("processing"));
        assertEquals("Уже было в библиотеке", UploadHistoryPresentation.status("duplicate"));
    }

    @Test public void rowsKeepServerOrderAndHandleAbsentHistory() throws Exception {
        assertEquals(0, UploadHistoryPresentation.rows(null).length);
        assertEquals(0, UploadHistoryPresentation.rows(new JSONArray()).length);
        String[] rows = UploadHistoryPresentation.rows(new JSONArray().put(upload("ready", 10, 10))
                .put(upload("processing", 10, 10).put("filename", "second.mp3")));
        assertArrayEquals(new String[]{"track.flac\nГотово", "second.mp3\nОбрабатывается"}, rows);
    }
}
