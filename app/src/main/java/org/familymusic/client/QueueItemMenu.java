package org.familymusic.client;

import java.util.ArrayList;
import java.util.List;

/** Snapshot of the selected row, not a playback queue or controller. */
final class QueueItemMenu {
    enum Action {
        PLAY("Играть сейчас"), REMOVE("Удалить из очереди"), UP("Поднять выше"), DOWN("Опустить ниже");
        final String label;
        Action(String label) { this.label = label; }
    }
    final int index;
    private final int count;
    private final String mediaId;
    private final List<Action> actions;

    QueueItemMenu(int index, int count, String mediaId) {
        if (index < 0 || index >= count) throw new IllegalArgumentException("Invalid queue index");
        this.index = index; this.count = count; this.mediaId = mediaId;
        List<Action> items = new ArrayList<>(List.of(Action.PLAY, Action.REMOVE));
        if (index > 0) items.add(Action.UP);
        if (index < count - 1) items.add(Action.DOWN);
        actions = List.copyOf(items);
    }

    boolean accepts(int currentCount, String currentId) {
        return count == currentCount && mediaId.equals(currentId);
    }
    Action get(int position) { return actions.get(position); }
    String[] labels() {
        String[] labels = new String[actions.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = actions.get(i).label;
        return labels;
    }
}
