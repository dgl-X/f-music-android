package org.familymusic.client;

import android.app.Activity;
import android.app.Application;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import java.time.Duration;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class PlayerGesturesTest {
    private View card;
    private FrameLayout screen;
    private int dismisses, previous, next;

    @Before public void setUp() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().visible().get();
        screen = new FrameLayout(activity);
        card = new View(activity);
        screen.addView(card, new FrameLayout.LayoutParams(300, 300));
        activity.setContentView(screen);
        screen.layout(0, 0, 400, 800);
        card.layout(0, 0, 300, 300);
        new PlayerGestures(1).attach(card, screen, () -> dismisses++, () -> previous++, () -> next++);
    }

    private void touch(int action, float x, float y) {
        MotionEvent event = MotionEvent.obtain(0, 10, action, x, y, 0);
        try { assertTrue(card.dispatchTouchEvent(event)); }
        finally { event.recycle(); }
    }

    private void finishAnimations() {
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2));
    }

    @Test public void downwardDragMovesWholeScreenInsteadOfOnlyCover() {
        touch(MotionEvent.ACTION_DOWN, 150, 100);
        touch(MotionEvent.ACTION_MOVE, 150, 220);
        assertEquals(98.4f, screen.getTranslationY(), .01f);
        assertEquals(0f, card.getTranslationY(), 0f);
        assertTrue(screen.getAlpha() < 1f);
        assertEquals(1f, card.getAlpha(), 0f);
        assertEquals(0, dismisses + previous + next);
    }

    @Test public void horizontalDragMovesCoverAndLeavesScreenInPlace() {
        touch(MotionEvent.ACTION_DOWN, 200, 100);
        touch(MotionEvent.ACTION_MOVE, 80, 110);
        assertEquals(-120f, card.getTranslationX(), .01f);
        assertEquals(0f, screen.getTranslationY(), 0f);
        assertTrue(card.getRotation() < 0);
    }

    @Test public void canceledDragRestoresBothViewsWithoutPlaybackAction() {
        touch(MotionEvent.ACTION_DOWN, 150, 100);
        touch(MotionEvent.ACTION_MOVE, 150, 300);
        touch(MotionEvent.ACTION_CANCEL, 150, 300);
        finishAnimations();
        assertEquals(0f, screen.getTranslationY(), .01f);
        assertEquals(1f, screen.getAlpha(), .01f);
        assertEquals(0, dismisses + previous + next);
    }

    @Test public void completedDownwardSwipeOnlyDismisses() {
        touch(MotionEvent.ACTION_DOWN, 150, 100);
        touch(MotionEvent.ACTION_MOVE, 150, 300);
        touch(MotionEvent.ACTION_UP, 150, 300);
        finishAnimations();
        assertEquals(1, dismisses);
        assertEquals(0, previous + next);
    }

    @Test public void horizontalSwipesCallCorrectPlaybackDirection() {
        swipe(220, 100);
        assertEquals(1, next);
        assertEquals(0, previous);
        swipe(100, 220);
        assertEquals(1, next);
        assertEquals(1, previous);
        assertEquals(0, dismisses);
    }

    private void swipe(float from, float to) {
        touch(MotionEvent.ACTION_DOWN, from, 100);
        touch(MotionEvent.ACTION_MOVE, to, 100);
        touch(MotionEvent.ACTION_UP, to, 100);
        finishAnimations();
    }

    @Test public void shortGestureDoesNotSwitchOrDismiss() {
        touch(MotionEvent.ACTION_DOWN, 100, 100);
        touch(MotionEvent.ACTION_MOVE, 130, 100);
        touch(MotionEvent.ACTION_UP, 130, 100);
        finishAnimations();
        assertEquals(0, dismisses + previous + next);
        assertEquals(0f, card.getTranslationX(), .01f);
    }

    private static final class ScrollHost extends android.widget.ScrollView {
        boolean interceptDisallowed;
        ScrollHost(android.content.Context context) { super(context); }
        @Override public void requestDisallowInterceptTouchEvent(boolean disallowed) {
            interceptDisallowed = disallowed;
            super.requestDisallowInterceptTouchEvent(disallowed);
        }
    }

    private ScrollHost useScrollableCard(int scrollY) {
        android.content.Context context = screen.getContext();
        screen.removeAllViews();
        ScrollHost scroll = new ScrollHost(context);
        card = new View(context);
        // ScrollView measures its child with an unspecified height; model real intrinsic content.
        card.setMinimumHeight(1200);
        scroll.addView(card, new android.widget.ScrollView.LayoutParams(300, 1200));
        screen.addView(scroll, new FrameLayout.LayoutParams(300, 400));
        scroll.measure(View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY));
        scroll.layout(0, 0, 300, 400);
        scroll.scrollTo(0, scrollY);
        new PlayerGestures(1).attach(card, screen, () -> dismisses++, () -> previous++, () -> next++);
        return scroll;
    }

    @Test public void upwardDragFromArtworkHandsVerticalScrollingBackToParent() {
        ScrollHost scroll = useScrollableCard(0);
        touch(MotionEvent.ACTION_DOWN, 150, 200);
        assertTrue(scroll.interceptDisallowed);
        touch(MotionEvent.ACTION_MOVE, 150, 100);
        assertFalse(scroll.interceptDisallowed);
        touch(MotionEvent.ACTION_UP, 150, 100);
        finishAnimations();
        assertEquals(0f, screen.getTranslationY(), .01f);
        assertEquals(0, dismisses + previous + next);
    }

    @Test public void downwardDragWhileScrolledDoesNotDismissThePlayer() {
        ScrollHost scroll = useScrollableCard(160);
        assertTrue(scroll.getScrollY() > 0);
        touch(MotionEvent.ACTION_DOWN, 150, 100);
        touch(MotionEvent.ACTION_MOVE, 150, 350);
        assertFalse(scroll.interceptDisallowed);
        touch(MotionEvent.ACTION_UP, 150, 350);
        finishAnimations();
        assertEquals(0f, screen.getTranslationY(), .01f);
        assertEquals(0, dismisses + previous + next);
    }

    @Test public void horizontalSwipeKeepsPlaybackGestureEvenInsideScrolledPlayer() {
        ScrollHost scroll = useScrollableCard(160);
        touch(MotionEvent.ACTION_DOWN, 220, 100);
        touch(MotionEvent.ACTION_MOVE, 80, 105);
        assertTrue(scroll.interceptDisallowed);
        touch(MotionEvent.ACTION_UP, 80, 105);
        finishAnimations();
        assertFalse(scroll.interceptDisallowed);
        assertEquals(1, next);
        assertEquals(0, dismisses + previous);
    }

}
