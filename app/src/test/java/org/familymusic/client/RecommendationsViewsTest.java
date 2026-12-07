package org.familymusic.client;

import android.app.Application;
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
@Config(sdk = 28, application = Application.class)
public class RecommendationsViewsTest {
    private final List<String> covers = new ArrayList<>();
    private RecommendationsViews views() {
        Application context = RuntimeEnvironment.getApplication();
        return new RecommendationsViews(context, text -> {
            Button button = new Button(context); button.setText(text); return button;
        }, (path, target) -> covers.add(path));
    }
    private JSONObject section(JSONArray items) throws Exception {
        return new JSONObject().put("sections", new JSONArray().put(new JSONObject()
                .put("title", "Знакомое").put("subtitle", "Подборка").put("items", items)));
    }
    private JSONObject track(String id, String cover) throws Exception {
        return new JSONObject().put("id", id).put("title", id).put("artist", "Артист").put("cover_url", cover);
    }
    private TextView text(View root, String value) {
        if (root instanceof TextView view && value.contentEquals(view.getText())) return view;
        if (root instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) {
            TextView found = text(group.getChildAt(i), value); if (found != null) return found;
        }
        return null;
    }

    @Test public void emptyResponseShowsExplanationAndCloseDelegates() {
        int[] closes = {0};
        LinearLayout page = views().create(new JSONObject(), () -> closes[0]++, (tracks, index, source) -> fail());
        assertNotNull(text(page, "Послушайте несколько треков и поставьте сердечки — здесь появятся персональные подборки."));
        text(page, "‹").performClick();
        assertEquals(1, closes[0]);
    }

    @Test public void cardDelegatesWholeSectionWithSelectedIndexAndSource() throws Exception {
        List<Integer> indices = new ArrayList<>();
        LinearLayout page = views().create(section(new JSONArray().put(track("first", "")).put(track("second", "/cover"))),
                () -> fail(), (tracks, index, source) -> {
                    assertEquals(List.of("first", "second"), tracks.stream().map(track -> track.id).toList());
                    assertEquals("Для вас · Знакомое", source);
                    indices.add(index);
                });
        assertTrue(indices.isEmpty());
        ((View) text(page, "second").getParent()).performClick();
        assertEquals(List.of(1), indices);
        assertEquals(List.of("/cover"), covers);
    }

    @Test public void playAllStartsAtFirstTrackWithoutClosingOnItsOwn() throws Exception {
        int[] selected = {-1};
        LinearLayout page = views().create(section(new JSONArray().put(track("first", ""))),
                () -> fail(), (tracks, index, source) -> selected[0] = index);
        text(page, "▶").performClick();
        assertEquals(0, selected[0]);
    }

    @Test
    @Config(qualifiers = "w320dp-h540dp-night-mdpi")
    public void compactLayoutKeepsPlayActionVisibleAndCardsScrollable() throws Exception {
        LinearLayout page = views().create(section(new JSONArray()
                .put(track("first", "")).put(track("second", "")).put(track("third", ""))),
                () -> fail(), (tracks, index, source) -> {});
        page.measure(View.MeasureSpec.makeMeasureSpec(320, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(540, View.MeasureSpec.EXACTLY));
        page.layout(0, 0, 320, 540);
        TextView play = text(page, "▶");
        assertEquals(48, play.getWidth());
        assertTrue(play.getRight() <= ((View) play.getParent()).getWidth());
        View row = (View) text(page, "first").getParent().getParent();
        assertTrue(row.getWidth() > ((View) row.getParent()).getWidth());
    }

    @Test public void emptySectionDoesNotRequestPlaybackOrCovers() throws Exception {
        LinearLayout page = views().create(section(new JSONArray()), () -> fail(), (tracks, index, source) -> fail());
        text(page, "▶").performClick();
        assertTrue(covers.isEmpty());
        assertNotNull(text(page, "Знакомое"));
    }
}
