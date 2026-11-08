package org.familymusic.client;

import org.json.JSONArray;
import org.json.JSONObject;

/** Text for server upload history; no storage, requests or upload ownership. */
final class UploadHistoryPresentation {
    private UploadHistoryPresentation() {}

    static String status(String value) {
        return switch (value) {
            case "uploading" -> "Загружается";
            case "processing" -> "Обрабатывается";
            case "ready" -> "Готово";
            case "duplicate" -> "Уже было в библиотеке";
            case "failed" -> "Ошибка";
            default -> value;
        };
    }

    static String row(JSONObject item, boolean showProgress) {
        String state = item.optString("status");
        String error = item.optString("error", "");
        String progress = "";
        if (showProgress && state.equals("uploading")) {
            long total = item.optLong("total_bytes"), received = item.optLong("received_bytes");
            int percent = total <= 0 ? 0 : (int) Math.min(100, received * 100 / total);
            progress = " · " + percent + "%";
        }
        return item.optString("filename") + "\n" + status(state) + progress
                + (error.isEmpty() ? "" : " · " + error);
    }

    static String[] rows(JSONArray items) {
        int count = items == null ? 0 : items.length();
        String[] rows = new String[count];
        for (int i = 0; i < count; i++) rows[i] = row(items.optJSONObject(i), true);
        return rows;
    }
}
