package org.familymusic.client;

import android.app.Activity;
import android.app.Application;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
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
public class NavigationHubViewsTest {
    @Test public void libraryKeepsEveryExistingDestinationAccessible() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        List<String> routes = new ArrayList<>();
        NavigationHubViews views = new NavigationHubViews(activity, routes::add, value -> {});
        views.show("library");
        for (String title : new String[]{"Мне нравится", "Все треки", "Альбомы", "Исполнители",
                "Плейлисты", "Офлайн", "История", "Загрузить музыку", "Мои загрузки"}) {
            View label = find(views.screen, title);
            assertNotNull(title, label);
            ((View) label.getParent().getParent()).performClick();
        }
        assertEquals(java.util.Arrays.asList("liked", "all", "albums", "artists", "playlists",
                "downloaded", "history", "upload", "uploads"), routes);
        activity.finish();
    }

    @Test public void searchSubmitsOnlyExplicitNonEmptyQuery() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        List<String> queries = new ArrayList<>();
        NavigationHubViews views = new NavigationHubViews(activity, value -> {}, queries::add);
        views.show("search");
        find(views.screen, "Найти в библиотеке").performClick();
        assertTrue(queries.isEmpty());
        EditText field = edit(views.screen);
        field.setText("  Scorpions  ");
        assertTrue(queries.isEmpty());
        find(views.screen, "Найти в библиотеке").performClick();
        assertEquals(java.util.Collections.singletonList("Scorpions"), queries);
        activity.finish();
    }

    @Test public void narrowScreenAndLargeTextKeepContentWithinWidth() throws Exception {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        android.content.res.Configuration config = new android.content.res.Configuration(activity.getResources().getConfiguration());
        config.fontScale = 1.5f;
        activity.getResources().updateConfiguration(config, activity.getResources().getDisplayMetrics());
        NavigationHubViews views = new NavigationHubViews(activity, value -> {}, value -> {});
        for (String page : new String[]{"listen", "library", "search"}) {
            views.show(page);
            if (page.equals("listen")) views.homeShelf("history", new JSONObject(), (path, image) -> {}, (tracks, index, source) -> {});
            int width = Math.round(320 * activity.getResources().getDisplayMetrics().density);
            views.screen.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(640, View.MeasureSpec.EXACTLY));
            views.screen.layout(0, 0, width, 640);
            checkWidths(views.screen);
        }
        activity.finish();
    }

    @Test public void homeShelfKeepsTheWholeShelfWhenSelectingATrack() throws Exception {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        List<String> routes = new ArrayList<>();
        NavigationHubViews views = new NavigationHubViews(activity, routes::add, query -> {});
        views.show("listen");
        assertTrue(routes.isEmpty());
        assertNotNull(find(views.screen, "Моя волна"));
        find(views.screen, "▶  Слушать").performClick();
        assertEquals(java.util.Collections.singletonList("wave-play"), routes);
        ((View) find(views.screen, "Для вас").getParent().getParent()).performClick();
        assertEquals(java.util.Arrays.asList("wave-play", "recommendations"), routes);
        org.json.JSONArray items = new org.json.JSONArray().put(new JSONObject().put("id", "one").put("title", "Первый"))
                .put(new JSONObject().put("id", "two").put("title", "Второй"));
        int[] calls = {0};
        views.homeShelf("history", new JSONObject().put("items", items), (path, image) -> {}, (tracks, index, source) -> {
            assertEquals(2, tracks.size()); assertEquals(1, index); assertEquals("two", tracks.get(index).id); calls[0]++;
        });
        assertEquals(0, calls[0]);
        ((View) find(views.screen, "Второй").getParent()).performClick();
        assertEquals(1, calls[0]);
        activity.finish();
    }

    private static void checkWidths(View view) {
        if (!(view instanceof ViewGroup group)) return;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            assertTrue("Overflow: " + child, child.getRight() <= group.getWidth());
            checkWidths(child);
        }
    }

    private static View find(View view, String text) {
        if (view instanceof TextView label && text.contentEquals(label.getText())) return view;
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) {
            View result = find(group.getChildAt(i), text);
            if (result != null) return result;
        }
        return null;
    }

    private static EditText edit(View view) {
        if (view instanceof EditText field) return field;
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) {
            EditText result = edit(group.getChildAt(i));
            if (result != null) return result;
        }
        return null;
    }
}
