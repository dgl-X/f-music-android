package org.familymusic.client;

import android.app.Application;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class CollectionTrackViewsTest {
    private Track track(String id, String role, int disc, int number) throws Exception {
        return new Track(new JSONObject().put("id", id).put("title", id).put("artist", "Fixture artist")
                .put("year", 2020).put("artist_role", role).put("disc_number", disc).put("track_number", number));
    }
    private LinearLayout target() { return new LinearLayout(RuntimeEnvironment.getApplication()); }
    private CollectionTrackViews views() { return new CollectionTrackViews(RuntimeEnvironment.getApplication()); }
    private View button(Track track) { Button button = new Button(RuntimeEnvironment.getApplication());button.setTag(track);return button; }
    private List<String> texts(View view) {
        List<String> values = new ArrayList<>();
        if (view instanceof TextView text) values.add(text.getText().toString());
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) values.addAll(texts(group.getChildAt(i)));
        return values;
    }
    private List<String> headings(LinearLayout target) {
        List<String> headings = new ArrayList<>();
        for (int i = 0; i < target.getChildCount(); i++) if (target.getChildAt(i) instanceof TextView text) headings.add(text.getText().toString());
        return headings;
    }
    private void append(LinearLayout target, List<Track> tracks, boolean album) {
        views().append(target, tracks, album, this::button, this::button, (track, position) -> {});
    }

    @Test public void artistCreditGroupingIsStableAndDoesNotMutateInput() throws Exception {
        Track f1 = track("feat-1", "featured", 1, 1), p1 = track("primary-1", "primary", 1, 2);
        Track f2 = track("feat-2", "featured", 1, 3), p2 = track("primary-2", "primary", 1, 4);
        List<Track> source = List.of(f1, p1, f2, p2);
        assertEquals(List.of(p1, p2, f1, f2), CollectionTrackViews.order(source, true));
        assertEquals(List.of(f1, p1, f2, p2), source);
        assertEquals(source, CollectionTrackViews.order(source, false));
        assertNotSame(source, CollectionTrackViews.order(source, false));
    }

    @Test public void albumRetainsDiscAndTrackNumbersWithoutFeaturedSections() throws Exception {
        LinearLayout list = target();
        append(list, List.of(track("a", "primary", 1, 7), track("b", "featured", 1, 8), track("c", "primary", 2, 1)), true);
        assertEquals(List.of("Треки", "ДИСК 1", "ДИСК 2"), headings(list));
        assertEquals("7", ((TextView)((ViewGroup)list.getChildAt(2)).getChildAt(0)).getText().toString());
        assertEquals("1", ((TextView)((ViewGroup)list.getChildAt(5)).getChildAt(0)).getText().toString());
    }

    @Test public void singleDiscAndMissingTrackNumberUseOnlyPositionFallback() throws Exception {
        LinearLayout list = target();append(list, List.of(track("a", "primary", 0, 0), track("b", "primary", 1, 0)), true);
        assertEquals(List.of("Треки"), headings(list));
        assertEquals("2", ((TextView)((ViewGroup)list.getChildAt(2)).getChildAt(0)).getText().toString());
    }

    @Test public void artistRowsHaveOneFeaturedBoundaryAndGlobalPositions() throws Exception {
        LinearLayout list = target();
        append(list, List.of(track("a", "primary", 2, 99), track("b", "featured", 2, 8), track("c", "featured", 3, 2)), false);
        assertEquals(List.of("Популярные треки", "С участием исполнителя"), headings(list));
        assertEquals("2", ((TextView)((ViewGroup)list.getChildAt(3)).getChildAt(0)).getText().toString());
    }

    @Test public void featuredOnlyAndEmptyArtistDoNotDuplicateHeading() throws Exception {
        LinearLayout list = target();append(list, List.of(track("a", "featured", 1, 1)), false);
        assertEquals(List.of("С участием исполнителя"), headings(list));
        LinearLayout empty = target();append(empty, List.of(), false);
        assertEquals(List.of("С участием исполнителя"), headings(empty));
    }

    @Test public void rowKeepsWeightsLabelsAndOriginalSelectedTrack() throws Exception {
        Track a = track("a", "primary", 1, 1), b = track("b", "primary", 1, 2);
        LinearLayout list = target();List<Track> selected = new ArrayList<>();List<Integer> indices = new ArrayList<>();
        views().append(list, List.of(a, b), true, this::button, this::button, (track, index) -> { selected.add(track);indices.add(index); });
        ViewGroup row = (ViewGroup)list.getChildAt(2);float density = list.getResources().getDisplayMetrics().density;
        assertTrue(texts(row).contains("Fixture artist · 2020"));
        assertEquals(1f, ((LinearLayout.LayoutParams)row.getChildAt(1).getLayoutParams()).weight, 0);
        assertEquals(Math.round(48*density), row.getChildAt(2).getLayoutParams().width);
        assertEquals(Math.round(48*density), row.getChildAt(3).getLayoutParams().width);
        assertSame(b, row.getChildAt(2).getTag());row.performClick();
        assertSame(b, selected.get(0));assertEquals(List.of(1), indices);
    }

    @Test public void childActionsDoNotStartPlaybackOrGetReplacedByRenderer() throws Exception {
        LinearLayout list = target();int[] likes = {0}, downloads = {0}, play = {0};
        Track track = track("a", "primary", 1, 1);
        views().append(list, List.of(track), true,
                item -> { View button = button(item);button.setOnClickListener(view -> likes[0]++);return button; },
                item -> { View button = button(item);button.setOnClickListener(view -> downloads[0]++);return button; },
                (item, index) -> play[0]++);
        ViewGroup row = (ViewGroup)list.getChildAt(1);
        row.getChildAt(2).performClick();row.getChildAt(3).performClick();
        assertEquals(1, likes[0]);assertEquals(1, downloads[0]);assertEquals(0, play[0]);
    }
}
