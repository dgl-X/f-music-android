package org.familymusic.client;

import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

/** Animates player gestures; playback and dialog ownership stay with the caller. */
final class PlayerGestures {
    void attach(View card, View playerScreen, Runnable dismiss, Runnable previous, Runnable next) {
        final float[] start = new float[2];
        final boolean[] dragging = {false};
        final boolean[] horizontalDrag = {false};
        final boolean[] handedToScroll = {false};
        final int touchSlop = dp(10);
        card.setClickable(true);
        card.setOnTouchListener((view, event) -> {
            if (event.getPointerCount() > 1) return false;
            if (handedToScroll[0] && event.getActionMasked() != MotionEvent.ACTION_DOWN) return false;
            float dx = event.getRawX() - start[0];
            float dy = event.getRawY() - start[1];
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (view.getParent() != null) view.getParent().requestDisallowInterceptTouchEvent(true);
                    start[0] = event.getRawX();
                    start[1] = event.getRawY();
                    dragging[0] = false;
                    horizontalDrag[0] = false;
                    handedToScroll[0] = false;
                    view.animate().cancel();
                    playerScreen.animate().cancel();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (!dragging[0] && Math.hypot(dx, dy) >= touchSlop) {
                        dragging[0] = true;
                        horizontalDrag[0] = Math.abs(dx) > Math.abs(dy) * 1.15f;
                        android.widget.ScrollView scroll = enclosingScroll(view);
                        if (!horizontalDrag[0] && scroll != null && (dy < 0 || scroll.getScrollY() > 0)) {
                            // The full player can be taller than a short window. Let its
                            // ScrollView own vertical scrolling; dismiss only downward at top.
                            handedToScroll[0] = true;
                            dragging[0] = false;
                            restore(view, 0);
                            restore(playerScreen, 0);
                            view.getParent().requestDisallowInterceptTouchEvent(false);
                            return false;
                        }
                    }
                    if (!dragging[0]) return true;
                    float distance = horizontalDrag[0] ? Math.abs(dx) : Math.max(0, dy);
                    float extent = horizontalDrag[0] ? Math.max(1, view.getWidth()) : Math.max(1, playerScreen.getHeight());
                    float ratio = Math.min(1f, distance / extent);
                    View animatedView = horizontalDrag[0] ? view : playerScreen;
                    if (horizontalDrag[0]) {
                        restore(playerScreen, 0);
                        view.setTranslationX(dx);
                        view.setTranslationY(0);
                        view.setRotation(dx / Math.max(1, view.getWidth()) * 3f);
                    } else if (dy > 0) {
                        restore(view, 0);
                        playerScreen.setTranslationY(dy * .82f);
                        playerScreen.setTranslationX(0);
                        playerScreen.setRotation(0);
                    }
                    float scale = 1f - ratio * .045f;
                    animatedView.setScaleX(scale);
                    animatedView.setScaleY(scale);
                    animatedView.setAlpha(1f - ratio * .28f);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (view.getParent() != null) view.getParent().requestDisallowInterceptTouchEvent(false);
                    if (!dragging[0] || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                        restore(view);
                        restore(playerScreen);
                        return true;
                    }
                    boolean horizontalCommit = horizontalDrag[0]
                            && Math.abs(dx) > Math.max(dp(72), view.getWidth() * .20f);
                    boolean dismissCommit = !horizontalDrag[0]
                            && dy > Math.max(dp(96), playerScreen.getHeight() * .18f);
                    if (horizontalCommit) {
                        float direction = dx < 0 ? -1f : 1f;
                        view.animate().translationX(direction * (view.getWidth() + dp(32))).alpha(0f)
                                .rotation(direction * 4f).setDuration(150).setInterpolator(new DecelerateInterpolator())
                                .withEndAction(() -> {
                                    if (direction < 0) next.run(); else previous.run();
                                    view.setTranslationX(-direction * Math.max(dp(100), view.getWidth() * .35f));
                                    view.setTranslationY(0); view.setRotation(0); view.setScaleX(.97f); view.setScaleY(.97f);
                                    view.animate().translationX(0).scaleX(1).scaleY(1).alpha(1f).setDuration(230)
                                            .setInterpolator(new DecelerateInterpolator()).start();
                                }).start();
                    } else if (dismissCommit) {
                        playerScreen.animate().translationY(playerScreen.getHeight() + dp(80)).alpha(0f).scaleX(.94f).scaleY(.94f)
                                .setDuration(190).setInterpolator(new DecelerateInterpolator()).withEndAction(dismiss).start();
                    } else {
                        restore(view);
                        restore(playerScreen);
                    }
                    return true;
                default:
                    return true;
            }
        });
    }

    private android.widget.ScrollView enclosingScroll(View view) {
        android.view.ViewParent parent = view.getParent();
        while (parent != null) {
            if (parent instanceof android.widget.ScrollView scroll) return scroll;
            parent = parent.getParent();
        }
        return null;
    }

    private void restore(View view) {
        restore(view, 260);
    }

    private void restore(View view, long durationMs) {
        view.animate().translationX(0).translationY(0).rotation(0).scaleX(1).scaleY(1).alpha(1f)
                .setDuration(durationMs).setInterpolator(new OvershootInterpolator(.75f)).start();
    }

    private int dp(int value) {
        return Math.round(value * density);
    }

    private final float density;

    PlayerGestures(float density) {
        this.density = density;
    }
}
