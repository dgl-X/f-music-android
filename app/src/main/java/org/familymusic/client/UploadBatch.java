package org.familymusic.client;

import android.content.SharedPreferences;
import android.net.Uri;
import org.json.JSONArray;
import java.util.ArrayList;
import java.util.List;

/** Ordered journal: the active file remains here until the server confirms completion. */
final class UploadBatch {
    private static final String KEY = "batch_uris";

    static List<Uri> read(SharedPreferences state) {
        List<Uri> result = new ArrayList<>();
        java.util.Set<Uri> seen = new java.util.HashSet<>();
        try {
            JSONArray values = new JSONArray(state.getString(KEY, "[]"));
            for (int i = 0; i < values.length(); i++) {
                String value = values.getString(i);
                Uri uri = Uri.parse(value);
                if ("content".equals(uri.getScheme()) && seen.add(uri)) result.add(uri);
            }
        } catch (Exception ignored) { /* Keep the separately persisted active file recoverable. */ }
        String active = state.getString("uri", "");
        if (!active.isEmpty() && !"done".equals(state.getString("status", ""))) {
            Uri uri = Uri.parse(active);
            if ("content".equals(uri.getScheme())) { result.remove(uri); result.add(0, uri); }
        }
        return result;
    }

    static void write(SharedPreferences.Editor editor, List<Uri> batch) {
        JSONArray values = new JSONArray();
        for (Uri uri : batch) values.put(uri.toString());
        editor.putString(KEY, values.toString());
    }

    static int total(SharedPreferences state) {
        return Math.max(state.getInt("batch_total", 0), read(state).size()
                + state.getInt("batch_done", 0) + state.getInt("batch_removed", 0));
    }

    static int progress(SharedPreferences state) {
        int total = total(state);
        if (total == 0) return 0;
        int finished = state.getInt("batch_done", 0) + state.getInt("batch_removed", 0);
        int active = state.getString("uri", "").isEmpty() ? 0 : Math.max(0, Math.min(100, state.getInt("progress", 0)));
        return (int) Math.min(100, (finished * 100L + active) / total);
    }

    static String summary(SharedPreferences state) {
        return "Готово " + state.getInt("batch_done", 0) + " из " + total(state)
                + " · пропущено " + state.getInt("batch_removed", 0)
                + " · осталось " + read(state).size();
    }

    private UploadBatch() {}
}
