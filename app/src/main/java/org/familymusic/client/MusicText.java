package org.familymusic.client;

import java.util.Locale;

/** Existing display rules, independent of Activity and player state. */
final class MusicText {
    private MusicText() {}

    static String formatTime(long millis) {
        long seconds = Math.max(0, millis) / 1000;
        return String.format(Locale.getDefault(), "%d:%02d", seconds / 60, seconds % 60);
    }

    static String formatDuration(double seconds) {
        long minutes = Math.max(0, Math.round(seconds)) / 60;
        return minutes >= 60 ? (minutes / 60) + " ч " + (minutes % 60) + " мин" : minutes + " мин";
    }

    static String trackWord(int count) {
        int mod100 = count % 100, mod10 = count % 10;
        return mod100 >= 11 && mod100 <= 14 ? "треков"
                : mod10 == 1 ? "трек" : mod10 >= 2 && mod10 <= 4 ? "трека" : "треков";
    }
}
