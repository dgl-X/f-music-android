package org.familymusic.client;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Mini-player presentation; controller state and commands stay with the caller. */
final class MiniPlayerViews {
    interface Icons { ImageButton create(int drawable, String description, int background); }
    private final Context context;
    private final Icons icons;
    MiniPlayerViews(Context context, Icons icons) { this.context = context; this.icons = icons; }

    static final class Page {
        final LinearLayout bar;
        final ImageView cover;
        final TextView title, artist;
        final ImageButton playPause;
        Page(LinearLayout bar, ImageView cover, TextView title, TextView artist, ImageButton playPause) {
            this.bar = bar; this.cover = cover; this.title = title; this.artist = artist; this.playPause = playPause;
        }
    }

    Page create(Runnable previousAction, Runnable toggle, Runnable nextAction, Runnable open) {
        LinearLayout bar = new LinearLayout(context);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(10), dp(7), dp(8), dp(7));
        bar.setBackground(round(Color.rgb(31, 34, 42), 18));
        bar.setElevation(dp(8));
        ImageView nowCover = new ImageView(context);
        nowCover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        nowCover.setImageResource(R.drawable.ic_music_note);
        nowCover.setBackground(round(Color.rgb(38, 42, 52), 9));
        nowCover.setClipToOutline(true);
        bar.addView(nowCover, new LinearLayout.LayoutParams(dp(50), dp(50)));
        LinearLayout nowPlayingText = new LinearLayout(context);
        nowPlayingText.setOrientation(LinearLayout.VERTICAL);
        nowPlayingText.setGravity(Gravity.CENTER_VERTICAL);
        nowPlayingText.setPadding(dp(11), 0, dp(6), 0);
        TextView nowPlaying = label("Выберите трек", 14, Color.WHITE);
        nowPlaying.setTypeface(null, android.graphics.Typeface.BOLD);
        nowPlaying.setSingleLine(true);
        nowPlaying.setEllipsize(android.text.TextUtils.TruncateAt.END);
        TextView nowPlayingArtist = label("", 12, Color.rgb(167, 171, 182));
        nowPlayingArtist.setSingleLine(true);
        nowPlayingArtist.setEllipsize(android.text.TextUtils.TruncateAt.END);
        nowPlayingText.addView(nowPlaying, new LinearLayout.LayoutParams(-1, dp(23)));
        nowPlayingText.addView(nowPlayingArtist, new LinearLayout.LayoutParams(-1, dp(21)));
        bar.addView(nowPlayingText, new LinearLayout.LayoutParams(0, dp(54), 1));
        ImageButton previous = icons.create(R.drawable.ic_player_previous, "Предыдущий трек", Color.TRANSPARENT);
        ImageButton playPause = icons.create(R.drawable.ic_player_play, "Воспроизвести", Color.rgb(255, 77, 115));
        ImageButton next = icons.create(R.drawable.ic_player_next, "Следующий трек", Color.TRANSPARENT);
        bar.addView(previous, new LinearLayout.LayoutParams(dp(38), dp(46)));
        bar.addView(playPause, margin(dp(50), dp(50), 3, 0, 3, 0));
        bar.addView(next, new LinearLayout.LayoutParams(dp(38), dp(46)));
        previous.setOnClickListener(view -> previousAction.run());
        playPause.setOnClickListener(view -> toggle.run());
        next.setOnClickListener(view -> nextAction.run());
        bar.setOnClickListener(view -> open.run());
        return new Page(bar, nowCover, nowPlaying, nowPlayingArtist, playPause);

    }

    private TextView label(String text, int sp, int color) { TextView view = new TextView(context); view.setText(text); view.setTextSize(sp); view.setTextColor(color); view.setGravity(Gravity.CENTER_VERTICAL); return view; }
    private GradientDrawable round(int color, int radiusDp) { GradientDrawable value = new GradientDrawable(); value.setColor(color); value.setCornerRadius(dp(radiusDp)); return value; }
    private int dp(int value) { return Math.round(value * context.getResources().getDisplayMetrics().density); }
    private LinearLayout.LayoutParams margin(int width, int height, int left, int top, int right, int bottom) { return margin(width, height, left, top, right, bottom, 0); }
    private LinearLayout.LayoutParams margin(int width, int height, int left, int top, int right, int bottom, float weight) { LinearLayout.LayoutParams value = new LinearLayout.LayoutParams(width, height, weight); value.setMargins(dp(left), dp(top), dp(right), dp(bottom)); return value; }
}
