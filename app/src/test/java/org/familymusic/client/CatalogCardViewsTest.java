package org.familymusic.client;

import android.app.Application;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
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
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class CatalogCardViewsTest {
    private final List<String> loaded = new ArrayList<>();
    private CatalogCardViews cards() { return new CatalogCardViews(RuntimeEnvironment.getApplication(), (path, image) -> loaded.add(path)); }
    private int dp(int n) { return Math.round(n * RuntimeEnvironment.getApplication().getResources().getDisplayMetrics().density); }
    private List<String> texts(View view) {
        List<String> values = new ArrayList<>();
        if (view instanceof TextView text) values.add(text.getText().toString());
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) values.addAll(texts(group.getChildAt(i)));
        return values;
    }

    @Test public void albumKeepsMetadataCoverPriorityAndClickCallback() throws Exception {
        JSONObject item = new JSONObject().put("name", "Альбом").put("artist", "Артист").put("track_count", 21)
                .put("year", 2020).put("image_url", "/album-cover").put("cover_track_id", "fallback");
        int[] opens = {0};LinearLayout card = (LinearLayout)cards().album(item, () -> opens[0]++);
        assertEquals(List.of("Альбом", "Артист · 21 трек · 2020"), texts(card));
        assertEquals(List.of("/album-cover"), loaded);
        assertEquals(dp(56), card.getChildAt(0).getLayoutParams().width);
        assertEquals(1f, ((LinearLayout.LayoutParams)card.getChildAt(1).getLayoutParams()).weight, 0);
        card.performClick();assertEquals(1, opens[0]);
    }

    @Test public void artistUsesCircleAndTrackCoverFallback() throws Exception {
        JSONObject item = new JSONObject().put("name", "Артист").put("track_count", 12).put("featured_count", 3).put("cover_track_id", "track-id");
        LinearLayout card = (LinearLayout)cards().artist(item, () -> {});
        assertEquals(List.of("Артист", "12 треков · 3 feat."), texts(card));
        ImageView image = (ImageView)card.getChildAt(0);
        assertEquals(GradientDrawable.OVAL, ((GradientDrawable)image.getBackground()).getShape());
        assertTrue(image.getClipToOutline());assertEquals(List.of("/api/v1/tracks/track-id/cover"), loaded);
    }

    @Test public void missingArtworkKeepsPlaceholderWithoutAnImageRequest() throws Exception {
        LinearLayout card = (LinearLayout)cards().album(new JSONObject().put("name", "No artwork").put("image_url", JSONObject.NULL).put("cover_track_id", JSONObject.NULL), () -> {});
        assertTrue(loaded.isEmpty());
        assertEquals(R.drawable.ic_music_note, Shadows.shadowOf(((ImageView)card.getChildAt(0)).getDrawable()).getCreatedFromResId());
    }

    @Test public void featuredSectionKeepsOnlyItsRoleAndPassesOriginalItem() throws Exception {
        JSONObject primary = new JSONObject().put("name", "Primary");
        JSONObject featured = new JSONObject().put("name", "Featured").put("artist_role", "featured")
                .put("track_count", 10).put("credited_track_count", 2).put("year", 2021);
        LinearLayout target = new LinearLayout(RuntimeEnvironment.getApplication());List<JSONObject> clicked = new ArrayList<>();
        cards().artistAlbumSection(target, new JSONArray().put(primary).put(JSONObject.NULL).put(featured), "featured", "С УЧАСТИЕМ", clicked::add);
        assertEquals(2, target.getChildCount());
        ViewGroup scroll = (ViewGroup)target.getChildAt(1), row = (ViewGroup)scroll.getChildAt(0);
        assertEquals(1, row.getChildCount());assertEquals(dp(136), row.getChildAt(0).getLayoutParams().width);
        assertEquals(List.of("С УЧАСТИЕМ", "Featured", "2021 · 10 треков · 2 с участием"), texts(target));
        row.getChildAt(0).performClick();assertSame(featured, clicked.get(0));
    }

    @Test public void emptySectionDoesNotCreateHeadingOrScroll() {
        LinearLayout target = new LinearLayout(RuntimeEnvironment.getApplication());
        cards().artistAlbumSection(target, null, "primary", "АЛЬБОМЫ", item -> fail("Empty section clicked"));
        assertEquals(0, target.getChildCount());
    }

    @Test public void compactRowKeepsLegacyTextAndCallback() throws Exception {
        JSONObject item = new JSONObject().put("name", "Album").put("artist", "Artist").put("track_count", 2);
        int[] opens = {0};View album = cards().compact(item, true, () -> opens[0]++);
        assertEquals(List.of("Album", "Artist · 2 трека"), texts(album));
        assertEquals(List.of("Album", "2 трека"), texts(cards().compact(item, false, () -> {})));
        album.performClick();assertEquals(1, opens[0]);
    }

    @Test
    @Config(qualifiers = "xxhdpi")
    public void artistAlbumCardKeepsWrapContentOnDenseScreens() throws Exception {
        ViewGroup card = (ViewGroup) cards().artistAlbum(new JSONObject()
                .put("name", "Длинное название альбома с дополнительным описанием")
                .put("year", 2026).put("track_count", 24), () -> {});
        // Negative layout constants must not be multiplied by display density.
        assertEquals(ViewGroup.LayoutParams.WRAP_CONTENT, card.getChildAt(1).getLayoutParams().height);
        assertEquals(ViewGroup.LayoutParams.WRAP_CONTENT, card.getChildAt(2).getLayoutParams().height);
        assertEquals(2, ((TextView) card.getChildAt(1)).getMaxLines());
    }
}
