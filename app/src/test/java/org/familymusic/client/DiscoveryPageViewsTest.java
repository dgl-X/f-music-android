package org.familymusic.client;

import android.app.Activity;
import android.app.Application;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class, qualifiers = "w320dp-h640dp")
public class DiscoveryPageViewsTest {
    @Test public void openingScreenDoesNotStartMusicAndStableRefreshKeepsRows() throws Exception {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        int[] starts = {0};
        List<Track> selected = new ArrayList<>();
        DiscoveryPageViews page = new DiscoveryPageViews(activity, () -> starts[0]++, () -> {},
                (path, image) -> {}, selected::add, (track, liked, done) -> {});
        page.bind(List.of(), null, false, false, "");
        assertEquals(0, starts[0]);
        find(page.screen, "Слушать открытия").performClick();
        assertEquals(1, starts[0]);
        Track one = track("1", "Первый"), two = track("2", "Второй");
        page.bind(List.of(one, two), one, true, false, "");
        View title = find(page.screen, "Второй");
        ((View) title.getParent().getParent()).performClick();
        assertSame(two, selected.get(0));
        page.bind(List.of(one, two), one, false, false, "");
        assertSame(title, find(page.screen, "Второй"));
        assertEquals(1, starts[0]);
        activity.finish();
    }

    @Test public void heartUsesImportCallbackWithoutReplacingTheQueue() throws Exception {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        Track track = track("1", "Трек");
        List<Boolean> likes = new ArrayList<>();
        DiscoveryPageViews page = new DiscoveryPageViews(activity, () -> {}, () -> {}, (path, image) -> {},
                selected -> fail("Heart must not select playback"), (item, liked, done) -> {
                    assertSame(track, item); likes.add(liked);
                });
        page.bind(List.of(track), track, false, false, "");
        heart(page.screen).performClick();
        assertEquals(List.of(true), likes);
        assertFalse(track.liked);
        activity.finish();
    }

    @Test public void refreshDoesNotReenableDislikeUntilFeedbackCompletes() throws Exception {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        Track track = track("1", "Трек");
        DiscoveryPageViews page = new DiscoveryPageViews(activity, () -> {}, () -> {}, (path, image) -> {},
                selected -> {}, (item, liked, done) -> {});
        java.util.List<java.util.function.Consumer<String>> pending = new ArrayList<>();
        page.setFeedback((item, blocked, completed) -> pending.add(completed));
        page.bind(List.of(track), track, true, false, "");
        ImageButton dislike = described(page.screen, "Не рекомендовать эту песню");
        dislike.performClick();
        assertFalse(dislike.isEnabled());
        page.bind(List.of(track), track, true, false, "");
        assertFalse(dislike.isEnabled());
        assertEquals(1, pending.size());
        pending.get(0).accept("Временная ошибка");
        assertTrue(dislike.isEnabled());
        activity.finish();
    }

    private static ImageButton described(View view, String description) {
        if (view instanceof ImageButton button && description.contentEquals(button.getContentDescription())) return button;
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) {
            ImageButton result = described(group.getChildAt(i), description); if (result != null) return result;
        }
        return null;
    }

    private static Track track(String id, String title) throws Exception {
        return new Track(new JSONObject().put("id", "hitmos:" + id).put("title", title)
                .put("artist", "Исполнитель").put("discovery_external", true));
    }
    private static View find(View view, String value) {
        if (view instanceof TextView text && value.contentEquals(text.getText())) return view;
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) {
            View result = find(group.getChildAt(i), value); if (result != null) return result;
        }
        return null;
    }
    private static ImageButton heart(View view) {
        if (view instanceof ImageButton button && "Добавить в библиотеку".contentEquals(button.getContentDescription())) return button;
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) {
            ImageButton result = heart(group.getChildAt(i)); if (result != null) return result;
        }
        return null;
    }
}
