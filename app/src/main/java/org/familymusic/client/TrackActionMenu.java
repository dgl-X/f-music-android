package org.familymusic.client;

import java.util.List;

/** Available UI actions, not authorization: the server still checks every mutation. */
final class TrackActionMenu {
    enum Action {
        PLAY_NEXT("Играть следующим"),
        PLAYLIST("Добавить или убрать из плейлиста"),
        EDIT_TAGS("Редактировать теги"),
        COVER("Изменить обложку"),
        DELETE_TRACK("Удалить из общей библиотеки"),
        PICK_COVER("Выбрать из галереи"),
        REMOVE_COVER("Удалить обложку");

        final String label;
        Action(String label) { this.label = label; }
    }

    private TrackActionMenu() {}

    static List<Action> track(boolean remote) {
        return remote ? List.of(Action.PLAY_NEXT, Action.PLAYLIST)
                : List.of(Action.PLAY_NEXT, Action.PLAYLIST, Action.EDIT_TAGS, Action.COVER, Action.DELETE_TRACK);
    }

    static List<Action> cover(boolean hasCover) {
        return hasCover ? List.of(Action.PICK_COVER, Action.REMOVE_COVER) : List.of(Action.PICK_COVER);
    }

    static String[] labels(List<Action> actions) {
        String[] labels = new String[actions.size()];
        for (int i = 0; i < actions.size(); i++) labels[i] = actions.get(i).label;
        return labels;
    }
}
