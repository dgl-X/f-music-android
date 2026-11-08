package org.familymusic.client;

import org.junit.Test;
import static org.junit.Assert.*;

public class QueueItemMenuTest {
    @Test public void boundariesOfferOnlyValidMovesInOriginalOrder() {
        assertArrayEquals(new String[]{"Играть сейчас", "Удалить из очереди"}, new QueueItemMenu(0, 1, "a").labels());
        assertArrayEquals(new String[]{"Играть сейчас", "Удалить из очереди", "Опустить ниже"}, new QueueItemMenu(0, 3, "a").labels());
        assertEquals(QueueItemMenu.Action.UP, new QueueItemMenu(1, 3, "b").get(2));
        assertEquals(QueueItemMenu.Action.DOWN, new QueueItemMenu(1, 3, "b").get(3));
        assertArrayEquals(new String[]{"Играть сейчас", "Удалить из очереди", "Поднять выше"}, new QueueItemMenu(2, 3, "c").labels());
    }

    @Test public void changedCountOrSelectedIdentityRejectsStaleMenu() {
        QueueItemMenu menu = new QueueItemMenu(1, 3, "b");
        assertTrue(menu.accepts(3, "b"));
        assertFalse(menu.accepts(2, "b"));
        assertFalse(menu.accepts(4, "b"));
        assertFalse(menu.accepts(3, "other"));
        assertThrows(IllegalArgumentException.class, () -> new QueueItemMenu(-1, 3, "a"));
        assertThrows(IllegalArgumentException.class, () -> new QueueItemMenu(3, 3, "a"));
    }
}
