package org.familymusic.client;

import android.app.Application;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class QueueViewsTest {
    private final Application context = RuntimeEnvironment.getApplication();
    private QueueViews views() {
        return new QueueViews(context, this::button, this::button);
    }
    private Button button(String text) { Button button = new Button(context); button.setText(text); return button; }
    private MediaItem item(String id, String title, String artist) {
        return new MediaItem.Builder().setMediaId(id).setMediaMetadata(new MediaMetadata.Builder()
                .setTitle(title).setArtist(artist).build()).build();
    }
    private ViewGroup localRows(QueueViews.Local page) {
        return (ViewGroup) ((ScrollView) page.screen.getChildAt(1)).getChildAt(0);
    }
    private ConnectRemoteQueue.Page remotePage(int offset, int total, List<ConnectRemoteQueue.Row> rows,
            boolean loading, String error) {
        return new ConnectRemoteQueue.Page(offset, total, offset, rows, loading, error);
    }

    @Test public void localQueueKeepsOrderAndDelegatesOriginalIndex() {
        List<MediaItem> items = List.of(item("a", "Первый", "Артист"), item("b", "Второй", "Другой"));
        List<Integer> selected = new ArrayList<>();
        QueueViews.Local page = views().local("Альбом", items.size(), 1, items::get, selected::add);
        ViewGroup rows = localRows(page);
        assertEquals("Первый\nАртист", ((Button) rows.getChildAt(0)).getText().toString());
        assertEquals("▶   Второй\nДругой", ((Button) rows.getChildAt(1)).getText().toString());
        assertTrue(selected.isEmpty());
        rows.getChildAt(1).performClick();
        assertEquals(List.of(1), selected);
        assertFalse(page.close.hasOnClickListeners());
        assertFalse(page.shuffleAll.hasOnClickListeners());
        assertFalse(page.keep.hasOnClickListeners());
    }

    @Test public void absentLocalMetadataKeepsExistingFallbackWithoutNullArtist() {
        QueueViews.Local page = views().local("Очередь", 1, 0, index -> item("a", null, null), index -> {});
        assertEquals("▶   Без названия", ((Button) localRows(page).getChildAt(0)).getText().toString());
    }

    @Test public void remoteQueueIsReadOnlyAndUsesAbsoluteRowNumbers() {
        QueueViews views = views(); QueueViews.Remote page = views.remote();
        views.bindRemote(page, remotePage(50, 100,
                List.of(new ConnectRemoteQueue.Row("a", "Трек", "Артист", true)), false, ""));
        TextView row = (TextView) page.content.getChildAt(0);
        assertEquals("▶   51. Трек\nАртист", row.getText().toString());
        assertFalse(row.hasOnClickListeners());
        assertFalse(row.isClickable());
        assertTrue(page.previous.isEnabled());
        assertTrue(page.next.isEnabled());
        assertEquals("51–51 из 100", page.stateLabel.getText().toString());
    }

    @Test public void remoteErrorTakesPriorityOverLoadingAndRetainsAvailableRows() {
        QueueViews views = views(); QueueViews.Remote page = views.remote();
        views.bindRemote(page, remotePage(0, 1,
                List.of(new ConnectRemoteQueue.Row("a", "Трек", "", false)), true, "Нет сети"));
        assertEquals("Нет сети", page.stateLabel.getText().toString());
        assertEquals("1. Трек", ((TextView) page.content.getChildAt(0)).getText().toString());
        assertFalse(page.previous.isEnabled());
        assertFalse(page.next.isEnabled());
    }

    @Test public void remoteRebindReplacesRowsAndEmptyQueueDisablesPaging() {
        QueueViews views = views(); QueueViews.Remote page = views.remote();
        views.bindRemote(page, remotePage(0, 2,
                List.of(new ConnectRemoteQueue.Row("a", "Трек", "", false)), true, ""));
        assertTrue(page.stateLabel.getText().toString().contains("загружаем"));
        views.bindRemote(page, remotePage(0, 0, List.of(), false, ""));
        assertEquals(0, page.content.getChildCount());
        assertEquals("Очередь пуста", page.stateLabel.getText().toString());
        assertFalse(page.previous.isEnabled());
        assertFalse(page.next.isEnabled());
    }

    @Test public void remoteNavigationButtonsHaveNoModelCommandsUntilBoundByCaller() {
        QueueViews.Remote page = views().remote();
        for (Button button : List.of(page.previous, page.next, page.current, page.refresh, page.close)) {
            assertFalse(button.hasOnClickListeners());
        }
    }
}
