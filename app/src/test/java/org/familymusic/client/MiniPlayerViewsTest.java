package org.familymusic.client;

import android.app.Application;
import android.view.View;
import android.widget.ImageButton;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class MiniPlayerViewsTest {
    private MiniPlayerViews views() {
        Application context = RuntimeEnvironment.getApplication();
        return new MiniPlayerViews(context, (drawable, description, background) -> {
            ImageButton button = new ImageButton(context);
            button.setContentDescription(description);
            return button;
        });
    }

    @Test public void controlsDelegateSeparatelyFromOpeningFullPlayer() {
        int[] calls = new int[4];
        MiniPlayerViews.Page page = views().create(() -> calls[0]++, () -> calls[1]++, () -> calls[2]++, () -> calls[3]++);
        page.bar.getChildAt(2).performClick();
        page.playPause.performClick();
        page.bar.getChildAt(4).performClick();
        assertArrayEquals(new int[]{1, 1, 1, 0}, calls);
        page.bar.performClick();
        assertArrayEquals(new int[]{1, 1, 1, 1}, calls);
    }

    @Test public void returnedFieldsBelongToBarAndCanBeUpdatedByCaller() {
        MiniPlayerViews.Page page = views().create(() -> {}, () -> {}, () -> {}, () -> {});
        assertEquals("Выберите трек", page.title.getText().toString());
        assertEquals("", page.artist.getText().toString());
        assertSame(page.cover, page.bar.getChildAt(0));
        assertSame(page.playPause, page.bar.getChildAt(3));
        assertSame(page.bar, page.root.getChildAt(0));
        assertSame(page.progress, page.root.getChildAt(1));
        assertEquals(1000, page.progress.getMax());
        page.progress.setProgress(420);
        assertEquals(420, page.progress.getProgress());
        assertEquals("Воспроизвести", page.playPause.getContentDescription());
        page.title.setText("Трек");
        assertEquals("Трек", page.title.getText().toString());
        assertEquals(View.VISIBLE, page.cover.getVisibility());
    }
    @Test @Config(qualifiers="w320dp-h640dp-mdpi")
    public void compactPlayerAllowsLargeMetadataWithoutFixedHeightClipping() {
        Application context = RuntimeEnvironment.getApplication();
        android.content.res.Configuration config = new android.content.res.Configuration(context.getResources().getConfiguration());
        config.fontScale = 1.5f;
        context.getResources().updateConfiguration(config, context.getResources().getDisplayMetrics());
        MiniPlayerViews.Page page = views().create(() -> {}, () -> {}, () -> {}, () -> {});
        page.title.setText("Длинное название песни");page.artist.setText("Северный берег");
        page.root.measure(View.MeasureSpec.makeMeasureSpec(320, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(200, View.MeasureSpec.AT_MOST));
        page.root.layout(0, 0, 320, page.root.getMeasuredHeight());
        assertTrue(page.title.getHeight() >= page.title.getLayout().getHeight());
        assertTrue(page.artist.getHeight() >= page.artist.getLayout().getHeight());
        assertEquals(View.GONE, page.bar.getChildAt(2).getVisibility());
        assertTrue(page.title.getWidth() > 100);
        assertEquals(View.VISIBLE, page.playPause.getVisibility());
    }

    @Test @Config(qualifiers="w390dp-h844dp-mdpi")
    public void progressStaysAtBottomWhenPlayerHasSpareHeight() {
        Application context = RuntimeEnvironment.getApplication();
        for (float scale : new float[]{1f, 1.5f}) {
            android.content.res.Configuration config = new android.content.res.Configuration(context.getResources().getConfiguration());
            config.fontScale = scale;
            context.getResources().updateConfiguration(config, context.getResources().getDisplayMetrics());
            for (int width : new int[]{320, 390}) for (boolean exact : new boolean[]{false, true}) {
                MiniPlayerViews.Page page = views().create(() -> {}, () -> {}, () -> {}, () -> {});
                page.title.setText("Do I Wanna Know?");page.artist.setText("Arctic Monkeys");
                page.root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(100, exact ? View.MeasureSpec.EXACTLY : View.MeasureSpec.AT_MOST));
                page.root.layout(0, 0, width, page.root.getMeasuredHeight());
                assertEquals("Progress must retain only its bottom inset", 3, page.root.getHeight() - page.progress.getBottom());
                assertTrue(page.bar.getBottom() <= page.progress.getTop());
                assertTrue(page.bar.getHeight() >= page.cover.getHeight());
            }
        }
    }

}
