package org.familymusic.client;

import java.util.Locale;
import org.junit.Test;
import static org.junit.Assert.*;

public class MusicTextTest {
    @Test public void playbackTimePreservesMinuteFormatAndClampsNegativePosition() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.US);
            assertEquals("0:00", MusicText.formatTime(-1));
            assertEquals("1:05", MusicText.formatTime(65999));
            assertEquals("60:00", MusicText.formatTime(3600000));
        } finally { Locale.setDefault(previous); }
    }

    @Test public void durationPreservesExistingRoundingAndHourBoundary() {
        assertEquals("0 мин", MusicText.formatDuration(-10));
        assertEquals("0 мин", MusicText.formatDuration(59.4));
        assertEquals("1 мин", MusicText.formatDuration(59.5));
        assertEquals("1 ч 0 мин", MusicText.formatDuration(3600));
        assertEquals("1 ч 1 мин", MusicText.formatDuration(3660));
    }

    @Test public void russianTrackCountHandlesTeensAndRepeatedDecades() {
        int[] counts = {0, 1, 2, 4, 5, 11, 12, 14, 21, 22, 25, 101, 111};
        String[] expected = {"треков", "трек", "трека", "трека", "треков", "треков", "треков", "треков", "трек", "трека", "треков", "трек", "треков"};
        for (int i = 0; i < counts.length; i++) assertEquals("count=" + counts[i], expected[i], MusicText.trackWord(counts[i]));
    }
}
