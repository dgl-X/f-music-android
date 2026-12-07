package org.familymusic.client;

import android.app.Application;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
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
public class CollectionPageViewsTest {
    private static final class Actions implements CollectionPageViews.Actions {
        int backs, downloads;final List<Boolean> plays = new ArrayList<>();
        public void back() { backs++; }
        public void download() { downloads++; }
        public void play(boolean shuffle) { plays.add(shuffle); }
    }
    private final List<String> loaded = new ArrayList<>();
    private CollectionPageViews views() {
        return new CollectionPageViews(RuntimeEnvironment.getApplication(), this::button, this::button, (url, target) -> loaded.add(url));
    }
    private Button button(String title) { Button button = new Button(RuntimeEnvironment.getApplication());button.setText(title);return button; }
    private Track track(String id, String cover, double seconds) throws Exception {
        return new Track(new JSONObject().put("id", id).put("title", id).put("cover_url", cover).put("duration_seconds", seconds));
    }
    private TextView text(View root, String value) {
        if (root instanceof TextView text && value.contentEquals(text.getText())) return text;
        if (root instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) {
            TextView found = text(group.getChildAt(i), value);if (found != null) return found;
        }
        return null;
    }
    private int dp(int value) { return Math.round(value * RuntimeEnvironment.getApplication().getResources().getDisplayMetrics().density); }

    private ViewGroup hero(CollectionPageViews.Page page) {
        ScrollView scroll = (ScrollView) page.screen.getChildAt(1);
        return (ViewGroup) ((ViewGroup) scroll.getChildAt(0)).getChildAt(0);
    }

    @Test public void albumKeepsCoverDurationAndReadableHeader() throws Exception {
        CollectionPageViews.Page page = views().create("Artist", "Album", List.of(track("a", "", 61.9), track("b", "/cover", 60.9)), false, new Actions());
        assertEquals(List.of("/cover"), loaded);
        assertNotNull(text(page.screen, "Artist · 2 трека · 2 мин."));
        ViewGroup header = (ViewGroup)page.screen.getChildAt(0);
        assertEquals(dp(48), header.getChildAt(0).getLayoutParams().width);
        assertEquals(2, header.getChildCount());
        assertEquals(1f, ((LinearLayout.LayoutParams)header.getChildAt(1).getLayoutParams()).weight, 0);
        ImageView artwork = (ImageView)hero(page).getChildAt(0);
        assertEquals(dp(200), artwork.getLayoutParams().width);assertTrue(artwork.getClipToOutline());
    }

    @Test public void albumActionsDelegateWithoutOwningPlayback() throws Exception {
        Actions actions = new Actions();CollectionPageViews.Page page = views().create("Artist", "Album", List.of(track("a", "", 10)), false, actions);
        text(page.screen, "▶ Слушать").performClick();text(page.screen, "Перемешать").performClick();
        text(page.screen, "↓  Скачать альбом").performClick();text(page.screen, "‹").performClick();
        assertEquals(List.of(false, true), actions.plays);assertEquals(1, actions.downloads);assertEquals(1, actions.backs);
    }

    @Test public void emptyCollectionDoesNotRequestPlayback() {
        Actions actions = new Actions();CollectionPageViews.Page page = views().create("Artist", "Album", List.of(), false, actions);
        text(page.screen, "▶ Слушать").performClick();text(page.screen, "Перемешать").performClick();
        assertTrue(actions.plays.isEmpty());assertNotNull(text(page.screen, "Artist · 0 треков"));
    }

    @Test public void artistHasRoundArtHiddenRelatedAlbumsAndNoAlbumDownload() throws Exception {
        CollectionPageViews.Page page = views().create("Artist", "", List.of(track("a", "", 0)), true, new Actions());
        ImageView artwork = (ImageView)hero(page).getChildAt(0);
        assertEquals(GradientDrawable.OVAL, ((GradientDrawable)artwork.getBackground()).getShape());
        assertSame(page.relatedAlbums, page.tracks.getChildAt(0));assertEquals(View.GONE, page.relatedAlbums.getVisibility());
        assertNull(text(page.screen, "↓  Скачать альбом"));assertTrue(loaded.isEmpty());
    }

    @Test public void albumMetadataUpdatesCoverBiographyAndArtistNavigation() throws Exception {
        CollectionPageViews views = views();CollectionPageViews.Page page = views.create("Original", "Album", List.of(track("a", "/fallback", 120)), false, new Actions());
        int[] opens = {0};views.bindAlbum(page, new JSONObject().put("artist", "Updated").put("year", 2024).put("bio", "Album biography").put("image_url", "/album-cover"), () -> opens[0]++);
        assertEquals(List.of("/fallback", "/album-cover"), loaded);
        TextView metadata = text(page.screen, "Updated · 1 трек · 2 мин. · 2024");assertNotNull(metadata);
        metadata.performClick();assertEquals(1, opens[0]);assertNotNull(text(page.screen, "Album biography"));
        ViewGroup info = (ViewGroup)hero(page).getChildAt(1);
        assertEquals("Album biography", ((TextView)info.getChildAt(2)).getText().toString());
    }

    @Test public void artistMetadataDoesNotCreateAlbumNavigationOrDropFallbackArtwork() throws Exception {
        CollectionPageViews views = views();CollectionPageViews.Page page = views.create("Artist", "", List.of(track("a", "/fallback", 10)), true, new Actions());
        views.bindArtist(page, new JSONObject().put("track_count", 5).put("album_count", 2).put("featured_count", 3).put("play_count", 9).put("bio", "Artist biography"));
        TextView metadata = text(page.screen, "5 треков · 2 альбомов · 3 feat. · 9 просл.");
        assertNotNull(metadata);assertFalse(metadata.hasOnClickListeners());
        assertEquals(List.of("/fallback"), loaded);assertNotNull(text(page.screen, "Artist biography"));
    }
    @Test public void metadataRefreshReplacesBiographyWithoutDuplicatingIt() throws Exception {
        CollectionPageViews views = views();
        CollectionPageViews.Page page = views.create("Artist", "Album", List.of(track("a", "", 120)), false, new Actions());
        views.bindAlbum(page, new JSONObject().put("artist", "Artist").put("bio", "First"), () -> {});
        views.bindAlbum(page, new JSONObject().put("artist", "Artist").put("bio", "Updated"), () -> {});
        assertNull(text(page.screen, "First"));
        assertNotNull(text(page.screen, "Updated"));
        ViewGroup info = (ViewGroup) hero(page).getChildAt(1);
        assertEquals(3, info.getChildCount());
        views.bindAlbum(page, new JSONObject().put("artist", "Artist").put("bio", ""), () -> {});
        assertEquals(View.GONE, info.getChildAt(2).getVisibility());
    }

    @Test @Config(qualifiers="w320dp-h540dp-mdpi")
    public void compactAlbumActionsStackWithoutLosingTheirCallbacks() throws Exception {
        Actions actions = new Actions();
        CollectionPageViews.Page page = views().create("Long Artist", "Album", List.of(track("a", "", 120)), false, actions);
        page.screen.measure(View.MeasureSpec.makeMeasureSpec(320, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(540, View.MeasureSpec.EXACTLY));
        page.screen.layout(0, 0, 320, 540);
        View play = text(page.screen, "▶ Слушать"), shuffle = text(page.screen, "Перемешать");
        assertEquals(LinearLayout.VERTICAL, ((LinearLayout) play.getParent()).getOrientation());
        assertEquals(play.getWidth(), shuffle.getWidth());
        play.performClick(); shuffle.performClick();
        assertEquals(List.of(false, true), actions.plays);
    }

}
