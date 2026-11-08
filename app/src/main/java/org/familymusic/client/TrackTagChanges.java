package org.familymusic.client;

import org.json.JSONObject;

/** Immutable submitted values; validation follows the ordinary track PATCH contract. */
final class TrackTagChanges {
    final String title, artist, album, genre;
    final Integer year;

    TrackTagChanges(String title, String artist, String album, String genre, String year) {
        this.title = clean(title);
        this.artist = clean(artist);
        this.album = clean(album);
        this.genre = clean(genre);
        if (this.title.isEmpty() || this.artist.isEmpty())
            throw new IllegalArgumentException("Название и исполнитель обязательны");
        String text = year.trim();
        if (text.isEmpty()) this.year = null;
        else {
            try {
                int parsed = Integer.parseInt(text);
                if (parsed < 1000 || parsed > 9999) throw new NumberFormatException();
                this.year = parsed;
            } catch (NumberFormatException invalid) {
                throw new IllegalArgumentException("Некорректный год");
            }
        }
    }

    JSONObject body() {
        JSONObject body = new JSONObject();
        try {
            body.put("title", title).put("artist", artist).put("album", album).put("genre", genre)
                    .put("year", year == null ? "" : String.valueOf(year));
        } catch (org.json.JSONException impossible) { throw new IllegalStateException(impossible); }
        return body;
    }

    void applyTo(Track track) {
        track.title = title;
        track.artist = artist;
        track.album = album;
        track.genre = genre;
        track.year = year;
    }

    private static String clean(String value) {
        String trimmed = value.trim();
        return trimmed.substring(0, Math.min(240, trimmed.length()));
    }
}
