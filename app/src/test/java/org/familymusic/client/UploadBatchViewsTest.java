package org.familymusic.client;

import android.app.Application;
import android.content.SharedPreferences;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class UploadBatchViewsTest {
    private final Application context = RuntimeEnvironment.getApplication();
    private SharedPreferences state;
    private final List<Boolean> modes = new ArrayList<>();
    private final List<Uri> removed = new ArrayList<>();
    private int cancelAll, refreshes;
    private final UploadBatchViews.Actions actions = new UploadBatchViews.Actions() {
        public void pauseOrResume(boolean stopped) { modes.add(stopped); }
        public void cancelAll() { cancelAll++; }
        public void remove(Uri uri) { removed.add(uri); }
    };
    @Before public void setup() {
        state = context.getSharedPreferences("upload_view_fixture", 0);
        state.edit().clear().commit();
    }
    private Button button(String text) { Button button = new Button(context); button.setText(text); return button; }
    private LinearLayout render(int[] page) {
        LinearLayout content = new LinearLayout(context);
        new UploadBatchViews(context, this::button, this::button, text -> {
            TextView note = new TextView(context); note.setText(text); return note;
        }).append(content, state, page, () -> refreshes++, actions);
        return content;
    }
    private void batch(int count) {
        List<Uri> uris = new ArrayList<>();
        for (int i = 0; i < count; i++) uris.add(Uri.parse("content://fixture/" + i));
        SharedPreferences.Editor edit = state.edit();
        UploadBatch.write(edit, uris); edit.commit();
    }
    private TextView text(View root, String value) {
        if (root instanceof TextView view && value.contentEquals(view.getText())) return view;
        if (root instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) {
            TextView found = text(group.getChildAt(i), value); if (found != null) return found;
        }
        return null;
    }
    private List<LinearLayout> rows(LinearLayout content) {
        List<LinearLayout> rows = new ArrayList<>();
        for (int i = 0; i < content.getChildCount(); i++) {
            if (content.getChildAt(i) instanceof LinearLayout row && row.getChildCount() == 2
                    && row.getChildAt(1) instanceof Button) rows.add(row);
        }
        return rows;
    }

    @Test public void emptyBatchShowsStatusWithoutActions() {
        state.edit().putString("error", "Нет доступа к файлу").commit();
        LinearLayout content = render(new int[]{0});
        assertEquals(1, content.getChildCount());
        assertNotNull(text(content, "Нет доступа к файлу"));
        assertNull(text(content, "Отменить всю очередь"));
    }

    @Test public void firstPageContainsTwentyFilesAndNavigationDelegatesRefresh() {
        batch(25); int[] page = {0};
        LinearLayout content = render(page);
        assertEquals(20, rows(content).size());
        assertFalse(text(content, "‹").isEnabled());
        text(content, "›").performClick();
        assertEquals(1, page[0]); assertEquals(1, refreshes);
        assertEquals(5, rows(render(page)).size());
    }

    @Test public void shrinkingBatchClampsPageAndDoesNotRemoveFiles() {
        batch(45); int[] page = {2};
        assertEquals(5, rows(render(page)).size());
        batch(3);
        assertEquals(3, rows(render(page)).size());
        assertEquals(0, page[0]);
        assertEquals(3, UploadBatch.read(state).size());
        assertTrue(removed.isEmpty());
    }

    @Test public void failedActiveFileDelegatesSkipWithExactUriAndResume() {
        batch(2); Uri active = Uri.parse("content://fixture/1");
        state.edit().putString("uri", active.toString()).putString("status", "failed")
                .putString("name", "broken.flac").commit();
        LinearLayout content = render(new int[]{0});
        assertNotNull(text(content, "Текущий · broken.flac"));
        text(content, "Пропустить").performClick();
        text(content, "Продолжить загрузку").performClick();
        assertEquals(List.of(active), removed);
        assertEquals(List.of(true), modes);
        assertEquals(2, UploadBatch.read(state).size());
    }

    @Test public void runningBatchPauseAndCancelAllHaveSeparateCallbacks() {
        batch(1); state.edit().putString("status", "uploading").commit();
        LinearLayout content = render(new int[]{0});
        text(content, "Приостановить загрузку").performClick();
        assertEquals(List.of(false), modes); assertEquals(0, cancelAll);
        text(content, "Отменить всю очередь").performClick();
        assertEquals(1, cancelAll);
        assertEquals(1, UploadBatch.read(state).size());
    }
}
