package org.familymusic.client;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

/** Mini-player presentation; controller state and commands stay with the caller. */
final class MiniPlayerViews {
    interface Icons { ImageButton create(int drawable, String description, int background); }
    private final Context context;
    private final Icons icons;
    MiniPlayerViews(Context context, Icons icons) { this.context = context; this.icons = icons; }

    static final class Page {
        final LinearLayout root, bar;
        final ImageView cover;
        final TextView title, artist;
        final ImageButton playPause;
        final ProgressBar progress;
        Page(LinearLayout root, LinearLayout bar, ImageView cover, TextView title, TextView artist, ImageButton playPause, ProgressBar progress) {
            this.root = root; this.bar = bar; this.cover = cover; this.title = title; this.artist = artist; this.playPause = playPause; this.progress = progress;
        }
    }

    Page create(Runnable previousAction, Runnable toggle, Runnable nextAction, Runnable open) {
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable surface = round(context.getColor(R.color.signal_surface), 14);
        surface.setStroke(dp(1), context.getColor(R.color.signal_outline));
        root.setBackground(surface);
        root.setClipToOutline(true);
        root.setElevation(0);
        root.setMinimumHeight(dp(76));
        LinearLayout bar = new LinearLayout(context);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(10), dp(5), dp(8), dp(3));
        ImageView nowCover = new ImageView(context);
        nowCover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        nowCover.setImageResource(R.drawable.ic_music_note);
        nowCover.setBackground(round(context.getColor(R.color.signal_raised), 12));
        nowCover.setClipToOutline(true);
        bar.addView(nowCover, new LinearLayout.LayoutParams(dp(50), dp(50)));
        LinearLayout nowPlayingText = new LinearLayout(context);
        nowPlayingText.setOrientation(LinearLayout.VERTICAL);
        nowPlayingText.setGravity(Gravity.CENTER_VERTICAL);
        nowPlayingText.setPadding(dp(11), 0, dp(6), 0);
        TextView nowPlaying = label("Выберите трек", 14, context.getColor(R.color.signal_text));
        nowPlaying.setTypeface(null, android.graphics.Typeface.BOLD);
        nowPlaying.setSingleLine(true);
        nowPlaying.setEllipsize(android.text.TextUtils.TruncateAt.END);
        TextView nowPlayingArtist = label("", 12, context.getColor(R.color.signal_muted));
        nowPlayingArtist.setSingleLine(true);
        nowPlayingArtist.setEllipsize(android.text.TextUtils.TruncateAt.END);
        nowPlayingText.addView(nowPlaying, new LinearLayout.LayoutParams(-1, -2));
        nowPlayingText.addView(nowPlayingArtist, new LinearLayout.LayoutParams(-1, -2));
        bar.addView(nowPlayingText, new LinearLayout.LayoutParams(0, -2, 1));
        ImageButton previous = icons.create(R.drawable.ic_player_previous, "Предыдущий трек", Color.TRANSPARENT);
        ImageButton playPause = icons.create(R.drawable.ic_player_play, "Воспроизвести", context.getColor(R.color.signal_accent));
        ImageButton next = icons.create(R.drawable.ic_player_next, "Следующий трек", Color.TRANSPARENT);
        previous.setColorFilter(context.getColor(R.color.signal_text));
        playPause.setColorFilter(context.getColor(R.color.signal_on_accent));
        next.setColorFilter(context.getColor(R.color.signal_text));
        previous.setVisibility(context.getResources().getConfiguration().screenWidthDp < 360
                || context.getResources().getConfiguration().fontScale > 1.25f ? android.view.View.GONE : android.view.View.VISIBLE);
        bar.addView(previous, new LinearLayout.LayoutParams(dp(48), dp(48)));
        bar.addView(playPause, margin(dp(48), dp(48), 3, 0, 3, 0));
        bar.addView(next, new LinearLayout.LayoutParams(dp(48), dp(48)));
        previous.setOnClickListener(view -> previousAction.run());
        playPause.setOnClickListener(view -> toggle.run());
        next.setOnClickListener(view -> nextAction.run());
        bar.setOnClickListener(view -> open.run());
        // Let controls absorb spare height so progress stays at the bottom edge.
        root.addView(bar, new LinearLayout.LayoutParams(-1, -2, 1));
        ProgressBar progress = new ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(1000);
        progress.setProgress(0);
        progress.setProgressTintList(ColorStateList.valueOf(context.getColor(R.color.signal_accent)));
        progress.setProgressBackgroundTintList(ColorStateList.valueOf(context.getColor(R.color.signal_raised)));
        root.addView(progress, margin(-1, dp(3), 14, 0, 14, 3));
        return new Page(root, bar, nowCover, nowPlaying, nowPlayingArtist, playPause, progress);

    }

    private TextView label(String text, int sp, int color) { TextView view = new TextView(context); view.setText(text); view.setTextSize(sp); view.setTextColor(color); view.setGravity(Gravity.CENTER_VERTICAL); view.setIncludeFontPadding(false); view.setLineSpacing(0, 1.12f); return view; }
    private GradientDrawable round(int color, int radiusDp) { GradientDrawable value = new GradientDrawable(); value.setColor(color); value.setCornerRadius(dp(radiusDp)); return value; }
    private int dp(int value) { return Math.round(value * context.getResources().getDisplayMetrics().density); }
    private LinearLayout.LayoutParams margin(int width, int height, int left, int top, int right, int bottom) { return margin(width, height, left, top, right, bottom, 0); }
    private LinearLayout.LayoutParams margin(int width, int height, int left, int top, int right, int bottom, float weight) { LinearLayout.LayoutParams value = new LinearLayout.LayoutParams(width, height, weight); value.setMargins(dp(left), dp(top), dp(right), dp(bottom)); return value; }
}
