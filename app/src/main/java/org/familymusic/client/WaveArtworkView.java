package org.familymusic.client;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.LinearInterpolator;

/** Lightweight procedural artwork shared by the Wave page and its navigation item. */
final class WaveArtworkView extends View {
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ribbon = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final boolean compact;
    private ValueAnimator animator;
    private boolean moving;
    private float phase;

    WaveArtworkView(Context context, boolean compact) {
        super(context);
        this.compact = compact;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        ribbon.setStyle(Paint.Style.STROKE);
        ribbon.setStrokeCap(Paint.Cap.ROUND);
    }

    void setMoving(boolean value) {
        if (moving == value) return;
        moving = value;
        updateAnimation();
    }

    private void updateAnimation() {
        boolean animate = moving && !compact && isAttachedToWindow() && isShown() && getWindowVisibility() == VISIBLE && ValueAnimator.areAnimatorsEnabled();
        if (!animate) {
            if (animator != null) { animator.cancel(); animator = null; }
            return;
        }
        if (animator != null) return;
        animator = ValueAnimator.ofFloat(phase, phase + (float) (2 * Math.PI));
        animator.setDuration(16000);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(value -> { phase = (float) value.getAnimatedValue(); invalidate(); });
        animator.start();
    }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); updateAnimation(); }
    @Override protected void onDetachedFromWindow() {
        if (animator != null) { animator.cancel(); animator = null; }
        super.onDetachedFromWindow();
    }
    @Override protected void onWindowVisibilityChanged(int visibility) { super.onWindowVisibilityChanged(visibility); updateAnimation(); }
    @Override protected void onVisibilityChanged(View changedView, int visibility) { super.onVisibilityChanged(changedView, visibility); updateAnimation(); }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        float size = Math.min(width, height);
        if (size <= 0) return;
        int accent = getContext().getColor(R.color.signal_accent);
        glow.setShader(new RadialGradient(width * .5f, height * .5f, size * .5f,
                new int[]{(accent & 0x00ffffff) | 0x30000000, (accent & 0x00ffffff) | 0x12000000, Color.TRANSPARENT}, null, Shader.TileMode.CLAMP));
        ribbon.setShader(new LinearGradient(width * .12f, height * .1f, width * .85f, height * .9f,
                new int[]{getContext().getColor(R.color.signal_muted), accent, getContext().getColor(R.color.signal_muted)}, null, Shader.TileMode.CLAMP));
        ribbon.setStrokeWidth(size * (compact ? .038f : .014f));
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float size = Math.min(getWidth(), getHeight());
        float centerX = getWidth() * .5f, centerY = getHeight() * .5f;
        canvas.drawCircle(centerX, centerY, size * .5f, glow);
        int layers = compact ? 5 : 9;
        int points = compact ? 48 : 96;
        for (int layer = 0; layer < layers; layer++) {
            path.reset();
            float radius = size * (.23f + layer * (compact ? .035f : .019f));
            for (int point = 0; point <= points; point++) {
                double angle = point * 2 * Math.PI / points;
                double ripple = Math.sin(3 * angle + phase + layer * .31) * size * .035;
                float x = centerX + (float) ((radius + ripple) * Math.cos(angle));
                float y = centerY + (float) ((radius + ripple) * Math.sin(angle) * .84
                        + Math.sin(2 * angle - phase + layer * .19) * size * .025);
                if (point == 0) path.moveTo(x, y); else path.lineTo(x, y);
            }
            path.close();
            canvas.drawPath(path, ribbon);
        }
    }
}
