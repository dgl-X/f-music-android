package org.familymusic.client;

import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/** Immutable menu snapshot; no network, session state or dialog ownership. */
final class TrackPlaylistChoices {
    enum Operation { ADD, REMOVE }

    static final class Choice {
        final Operation operation;
        final String label, path;
        private final PlaylistTrackRequest request;

        private Choice(Operation operation, String playlistId, String title, Track track) {
            this.operation = operation;
            label = (operation == Operation.REMOVE ? "Убрать из «" : "Добавить в «") + title + "»";
            request = operation == Operation.REMOVE ? PlaylistTrackRequest.remove(playlistId, track)
                    : PlaylistTrackRequest.add(playlistId, track);
            path = request.path;
        }

        JSONObject body() {
            return request.body();
        }
    }

    private final List<Choice> choices;

    TrackPlaylistChoices(Track track, String sourceId, String sourceTitle, JSONArray playlists) {
        List<Choice> items = new ArrayList<>();
        if (!sourceId.isEmpty()) items.add(new Choice(Operation.REMOVE, sourceId, sourceTitle, track));
        for (PlaylistTargets.Target playlist : new PlaylistTargets(playlists).items) {
            if (!sourceId.equals(playlist.id)) items.add(new Choice(Operation.ADD, playlist.id, playlist.title, track));
        }
        choices = List.copyOf(items);
    }

    boolean isEmpty() { return choices.isEmpty(); }
    Choice get(int index) { return choices.get(index); }

    String[] labels() {
        String[] result = new String[choices.size()];
        for (int index = 0; index < result.length; index++) result[index] = choices.get(index).label;
        return result;
    }
}
