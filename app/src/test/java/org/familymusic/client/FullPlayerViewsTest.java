package org.familymusic.client;

import android.app.Application;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class FullPlayerViewsTest {
    private final Application context = RuntimeEnvironment.getApplication();
    private FullPlayerViews.Page page(boolean connectEnabled) {
        return new FullPlayerViews(context, (text, description) -> {
            Button button = new Button(context);
            button.setText(text);
            button.setContentDescription(description);
            return button;
        }, (drawable, description, background) -> {
            ImageButton button = new ImageButton(context);
            button.setImageResource(drawable);
            button.setContentDescription(description);
            return button;
        }).create(connectEnabled);
    }

    @Test public void connectVisibilityDoesNotRemoveQueueOrCloseButtons() {
        FullPlayerViews.Page disabled = page(false);
        assertEquals(View.GONE, disabled.connect.getVisibility());
        assertEquals(View.VISIBLE, disabled.queue.getVisibility());
        assertEquals("Свернуть плеер", disabled.close.getContentDescription());
        assertEquals("Открыть очередь", disabled.queue.getContentDescription());
        assertEquals(View.VISIBLE, page(true).connect.getVisibility());
    }

    @Test public void gestureSurfaceIsTransparentAndContainsArtworkAndMetadataOnly() {
        FullPlayerViews.Page page = page(false);
        assertEquals(Color.TRANSPARENT, ((ColorDrawable) page.gestureCard.getBackground()).getColor());
        assertSame(page.gestureCard, page.fullCover.getParent());
        assertEquals(2, page.gestureCard.getChildCount());
        assertSame(page.content, page.gestureCard.getParent());
        assertSame(page.content, page.fullSeek.getParent());
        assertSame(page.content, page.fullTime.getParent());
        assertTrue(page.fullCover.getClipToOutline());
    }

    @Test public void metadataKeepsFlexibleTitleAndFixedRightLikeButton() {
        FullPlayerViews.Page page = page(false);
        assertEquals(2, page.fullTitle.getMaxLines());
        LinearLayout trackInfo = (LinearLayout) page.gestureCard.getChildAt(1);
        assertSame(page.fullLike, trackInfo.getChildAt(1));
        ViewGroup text = (ViewGroup) trackInfo.getChildAt(0);
        assertSame(page.fullTitle, text.getChildAt(0));
        assertSame(page.fullArtist, text.getChildAt(1));
        assertSame(page.fullQuality, text.getChildAt(2));
        assertEquals(1f, ((LinearLayout.LayoutParams) text.getLayoutParams()).weight, 0f);
        assertTrue(page.fullLike.getLayoutParams().width > 0);
    }

    @Test public void controlsKeepOrderAndDoNotOwnPlaybackOrSeekListeners() {
        FullPlayerViews.Page page = page(false);
        ViewGroup controls = (ViewGroup) page.fullPlayPause.getParent();
        View[] expected = {page.fullShuffle, page.previous, page.fullPlayPause, page.next, page.fullRepeat};
        assertEquals(expected.length, controls.getChildCount());
        for (int i = 0; i < expected.length; i++) {
            assertSame(expected[i], controls.getChildAt(i));
            assertFalse(expected[i].hasOnClickListeners());
        }
        assertFalse(page.close.hasOnClickListeners());
        assertFalse(page.queue.hasOnClickListeners());
        assertFalse(page.fullLike.hasOnClickListeners());
    }

    @Test
    @Config(qualifiers = "w320dp-h540dp-night-mdpi")
    public void narrowNightPlayerKeepsTransportVisibleBelowMetadata() {
        FullPlayerViews.Page page = page(false);
        page.fullTitle.setText("Длинное название композиции на несколько строк");
        int width = View.MeasureSpec.makeMeasureSpec(320, View.MeasureSpec.EXACTLY);
        int height = View.MeasureSpec.makeMeasureSpec(540, View.MeasureSpec.EXACTLY);
        page.screen.measure(width, height);
        page.screen.layout(0, 0, 320, 540);

        View controls = (View) page.fullPlayPause.getParent();
        assertEquals(page.gestureCard.getBottom(), page.fullSeek.getTop());
        assertEquals(context.getColor(R.color.signal_muted), page.fullSeek.getSecondaryProgressTintList().getDefaultColor());
        assertTrue(controls.getTop() >= page.fullTime.getBottom());
        assertTrue(controls.getBottom() <= page.screen.getHeight());
        assertTrue(page.previous.getWidth() >= 48);
        assertEquals(context.getColor(R.color.signal_background), ((ColorDrawable) page.screen.getBackground()).getColor());
    }

    @Test public void eachOpeningGetsIndependentViewsAndArtworkFitsDisplay() {
        FullPlayerViews.Page first = page(false), second = page(false);
        first.fullTitle.setText("Трек");
        first.fullSeek.setProgress(42);
        assertEquals("", second.fullTitle.getText().toString());
        assertNotSame(first.fullSeek, second.fullSeek);
        int size = first.fullCover.getLayoutParams().width;
        assertEquals(size, first.fullCover.getLayoutParams().height);
        assertTrue(size > 0);
        assertTrue(size <= context.getResources().getDisplayMetrics().widthPixels);
    }
    @Test @Config(qualifiers="w320dp-h480dp-night-mdpi")
    public void shortPlayerKeepsArtworkAndScrollableTransportAtLargeFont() {
        android.content.res.Configuration config = new android.content.res.Configuration(context.getResources().getConfiguration());
        config.fontScale = 1.5f;
        context.getResources().updateConfiguration(config, context.getResources().getDisplayMetrics());
        FullPlayerViews.Page page = page(true);
        page.fullTitle.setText("Очень длинное название любимой песни для вечерних прогулок");
        page.fullArtist.setText("Северный берег, Линии");
        page.screen.measure(View.MeasureSpec.makeMeasureSpec(320, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(480, View.MeasureSpec.EXACTLY));
        page.screen.layout(0, 0, 320, 480);
        assertTrue(page.fullCover.getHeight() >= 120);
        assertTrue(page.scroll.canScrollVertically(1));
        assertTrue(page.fullPlayPause.getHeight() <= ((View) page.fullPlayPause.getParent()).getHeight());
        assertTrue(page.close.getBottom() <= page.scroll.getTop());
        assertTrue(page.fullArtist.getHeight() >= page.fullArtist.getLayout().getHeight());
    }

}
