package org.familymusic.client;

import android.view.View;
import android.view.ViewGroup;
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
@Config(sdk = 28, application = android.app.Application.class)
public class PlaylistChooserViewsTest {
    private final List<String> events = new ArrayList<>();
    private final List<String> covers = new ArrayList<>();

    private LinearLayout page(JSONArray items) {
        var context = RuntimeEnvironment.getApplication();
        PlaylistChooserViews views = new PlaylistChooserViews(context, title -> {
            Button button = new Button(context); button.setText(title); return button;
        }, (url, target) -> covers.add(url), seconds -> "duration=" + seconds);
        return views.create(items, () -> events.add("close"), () -> events.add("create"),
                (id, title) -> events.add("open:" + id + ":" + title),
                (id, title) -> events.add("manage:" + id + ":" + title));
    }

    @Test public void emptyPageKeepsSeparateCloseAndCreateActions() {
        View root = page(null);
        assertNotNull(find(root, "Пока нет плейлистов"));
        find(root, "‹").performClick(); find(root, "Создать плейлист").performClick();
        assertEquals(List.of("close", "create"), events);
        assertTrue(covers.isEmpty());
    }

    @Test public void rowActionsKeepRenderedIdentityAndSeparateManageFromOpen() throws Exception {
        JSONObject item = new JSONObject().put("id", "one").put("title", "Первый")
                .put("cover_track_id", "cover").put("track_count", 3).put("duration_seconds", 120);
        View root = page(new JSONArray().put(item));
        item.put("id", "other").put("title", "Другой");
        assertEquals(List.of("/api/v1/tracks/cover/cover"), covers);
        assertNotNull(find(root, "3 трека · duration=120.0"));
        View title = find(root, "Первый");
        ((View) title.getParent().getParent()).performClick();
        find(root, "⋮").performClick();
        assertEquals(List.of("open:one:Первый", "manage:one:Первый"), events);
    }

    @Test
    @Config(qualifiers = "w320dp-h540dp-mdpi")
    public void emptyStateActionFitsOnCompactScreen() {
        LinearLayout root = page(null);
        root.measure(View.MeasureSpec.makeMeasureSpec(320, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(540, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, 320, 540);
        View create = find(root, "Создать плейлист");
        assertEquals(View.VISIBLE, create.getVisibility());
        assertTrue(create.getWidth() <= 320);
        assertTrue(create.getHeight() >= 48);
    }

    @Test public void malformedRowsAreSkippedAndMissingCoverDoesNotLoad() throws Exception {
        View root = page(new JSONArray().put(JSONObject.NULL)
                .put(new JSONObject().put("id", "one").put("title", "Без обложки").put("cover_track_id", JSONObject.NULL)));
        assertNotNull(find(root, "Без обложки"));
        assertTrue(covers.isEmpty());
    }

    private View find(View root, String text) {
        if (root instanceof TextView view && text.contentEquals(view.getText())) return view;
        if (root instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) {
            View match = find(group.getChildAt(i), text); if (match != null) return match;
        }
        return null;
    }
}
