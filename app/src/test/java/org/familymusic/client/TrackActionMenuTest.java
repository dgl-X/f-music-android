package org.familymusic.client;

import org.junit.Test;
import static org.junit.Assert.*;

public class TrackActionMenuTest {
    @Test public void remoteMenuNeverOffersLocalEditOrDeletion() {
        var remote = TrackActionMenu.track(true);
        assertTrue(remote.contains(TrackActionMenu.Action.PLAY_NEXT));
        assertTrue(remote.contains(TrackActionMenu.Action.PLAYLIST));
        assertFalse(remote.contains(TrackActionMenu.Action.EDIT_TAGS));
        assertFalse(remote.contains(TrackActionMenu.Action.COVER));
        assertFalse(remote.contains(TrackActionMenu.Action.DELETE_TRACK));
        assertTrue(TrackActionMenu.track(false).contains(TrackActionMenu.Action.DELETE_TRACK));
    }

    @Test public void coverRemovalRequiresExistingCoverAndLabelsCannotMutateActions() {
        assertFalse(TrackActionMenu.cover(false).contains(TrackActionMenu.Action.REMOVE_COVER));
        var actions = TrackActionMenu.cover(true);
        assertTrue(actions.contains(TrackActionMenu.Action.REMOVE_COVER));
        String[] labels = TrackActionMenu.labels(actions);
        labels[0] = "Изменённая подпись";
        assertEquals("Выбрать из галереи", TrackActionMenu.labels(actions)[0]);
    }
}
