package org.familymusic.client;

import android.app.Application;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class DownloadManagerViewsTest {
    @Test public void shellKeepsSymmetricHeaderAndCallerOwnedBackAction() {
        DownloadManagerViews.Page page = views().shell();
        android.view.ViewGroup header = (android.view.ViewGroup) page.screen.getChildAt(0);
        assertSame(page.close, header.getChildAt(0));
        assertEquals(header.getChildAt(0).getLayoutParams().width, header.getChildAt(2).getLayoutParams().width);
        assertFalse(page.close.hasOnClickListeners());
        assertSame(page.content, ((android.widget.ScrollView) page.screen.getChildAt(1)).getChildAt(0));
    }

    @Test public void summariesLimitHistoryToTenAndKeepLikesProgress() throws Exception {
        LinearLayout content = new LinearLayout(context);
        JSONArray history = new JSONArray();
        for (int i = 0; i < 12; i++) history.put(new JSONObject().put("filename", "file-" + i).put("status", "ready"));
        android.content.SharedPreferences likes = context.getSharedPreferences("likes_view_fixture", 0);
        likes.edit().clear().putString("status", "active").putString("message", "Скачивание").putInt("progress", 42).commit();
        views().summaries(content, history, likes);
        assertEquals(13, content.getChildCount());
        assertEquals("file-9\nГотово", ((TextView) content.getChildAt(10)).getText().toString());
        assertEquals("Скачивание · 42%", ((TextView) content.getChildAt(12)).getText().toString());
    }

    @Test public void emptyHistoryAndInactiveLikesUseOriginalMessages() {
        LinearLayout content = new LinearLayout(context);
        android.content.SharedPreferences likes = context.getSharedPreferences("likes_view_fixture", 0);
        likes.edit().clear().commit();
        views().summaries(content, new JSONArray(), likes);
        assertEquals("История пока пуста", ((TextView) content.getChildAt(1)).getText().toString());
        assertEquals("Массовое скачивание ещё не запускалось", ((TextView) content.getChildAt(3)).getText().toString());
    }
    private final Application context = RuntimeEnvironment.getApplication();
    private DownloadManagerViews views() {
        return new DownloadManagerViews(context, text -> {
            Button button = new Button(context); button.setText(text); return button;
        });
    }
    private JSONObject track(String id) throws Exception {
        return new JSONObject().put("id", id).put("title", id).put("artist", "Артист");
    }
    private JSONObject task(String id, String status) throws Exception {
        return new JSONObject().put("track", track(id)).put("status", status).put("progress", 42);
    }

    @Test public void pauseAndRetryDelegateTrackAndSnapshotState() throws Exception {
        LinearLayout content = new LinearLayout(context);
        List<String> actions = new ArrayList<>();
        views().tasks(content, new JSONArray().put(task("active", "downloading")).put(task("paused", "paused")),
                (track, downloading) -> actions.add(track.id + ":" + downloading));
        assertTrue(actions.isEmpty());
        LinearLayout active = (LinearLayout) content.getChildAt(0);
        assertEquals("Скачано 42%", ((TextView) active.getChildAt(1)).getText().toString());
        active.getChildAt(2).performClick();
        ((LinearLayout) content.getChildAt(1)).getChildAt(2).performClick();
        assertEquals(List.of("active:true", "paused:false"), actions);
    }

    @Test public void failedTaskDisplaysErrorAndRetryLabel() throws Exception {
        LinearLayout content = new LinearLayout(context);
        views().tasks(content, new JSONArray().put(task("failed", "failed").put("error", "Нет сети")), (track, state) -> {});
        LinearLayout row = (LinearLayout) content.getChildAt(0);
        assertEquals("Нет сети", ((TextView) row.getChildAt(1)).getText().toString());
        assertEquals("Повторить", ((Button) row.getChildAt(2)).getText().toString());
    }

    @Test public void entriesWithoutTrackAreSkippedAndEmptyListAddsNothing() throws Exception {
        LinearLayout content = new LinearLayout(context);
        views().tasks(content, new JSONArray().put(JSONObject.NULL).put(new JSONObject()), (track, state) -> fail());
        views().saved(content, List.of(), track -> fail());
        assertEquals(0, content.getChildCount());
    }

    @Test public void savedTrackRemovalDelegatesExactTrackWithoutMutatingList() throws Exception {
        LinearLayout content = new LinearLayout(context);
        Track track = new Track(track("saved"));
        List<Track> saved = new ArrayList<>(List.of(track)), removed = new ArrayList<>();
        views().saved(content, saved, removed::add);
        ((LinearLayout) content.getChildAt(0)).getChildAt(1).performClick();
        assertSame(track, removed.get(0));
        assertEquals(1, saved.size());
    }
}
