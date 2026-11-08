package org.familymusic.client;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

/** Full-player views only. Playback, gestures, seek guards and dialog lifecycle belong to the caller. */
final class FullPlayerViews {
    interface Headers { Button create(String text, String description); }
    interface Icons { ImageButton create(int drawable, String description, int background); }
    private final Context context;
    private final Headers headers;
    private final Icons icons;

    FullPlayerViews(Context context, Headers headers, Icons icons) {
        this.context = context;
        this.headers = headers;
        this.icons = icons;
    }

    static final class Page {
        LinearLayout screen, gestureCard;
        Button close, connect, queue;
        ImageView fullCover;
        TextView fullTitle, fullArtist, fullQuality, fullTime;
        ImageButton fullLike, fullShuffle, fullPlayPause, fullRepeat, previous, next;
        SeekBar fullSeek;
    }

    Page create(boolean connectEnabled) {
        Page page = new Page();
        LinearLayout screen = column();
        screen.setPadding(dp(20), dp(8), dp(20), dp(18));
        GradientDrawable playerBackground = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Color.rgb(57, 27, 43), Color.rgb(24, 22, 29), Color.rgb(14, 16, 20)});
        screen.setBackground(playerBackground);

        page.screen = screen;
        header(page, connectEnabled);
        artworkAndMetadata(page);
        controls(page);
        return page;
    }

    private void header(Page page, boolean connectEnabled) {
        LinearLayout top = new LinearLayout(context);
        top.setGravity(Gravity.CENTER_VERTICAL);
        Button close = headers.create("⌄", "Свернуть плеер");
        TextView caption = label("Сейчас играет", 13, Color.rgb(205, 193, 202));
        caption.setTypeface(null, android.graphics.Typeface.BOLD);
        caption.setGravity(Gravity.CENTER);
        top.addView(close, new LinearLayout.LayoutParams(dp(48), dp(48)));
        top.addView(caption, new LinearLayout.LayoutParams(0, dp(48), 1));
        Button connectButton = headers.create("▧", "Слушать на другом устройстве");
        connectButton.setVisibility(connectEnabled ? View.VISIBLE : View.GONE);
        top.addView(connectButton, new LinearLayout.LayoutParams(dp(48), dp(48)));
        Button queueButton = headers.create("≡", "Открыть очередь");
        queueButton.setTextSize(23);
        queueButton.setContentDescription("Открыть очередь");
        top.addView(queueButton, new LinearLayout.LayoutParams(dp(48), dp(48)));
        page.screen.addView(top);
        page.close = close;
        page.connect = connectButton;
        page.queue = queueButton;

    }

    private void artworkAndMetadata(Page page) {
        LinearLayout gestureCard = column();
        // The gesture surface must reveal the player's gradient. column() uses
        // the regular opaque page background, which otherwise appears as a
        // dark rectangle behind the artwork and track information.
        gestureCard.setBackgroundColor(Color.TRANSPARENT);
        page.fullCover = new ImageView(context);
        page.fullCover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        page.fullCover.setImageResource(R.drawable.ic_music_note);
        page.fullCover.setBackground(round(Color.rgb(38, 42, 52), 22));
        page.fullCover.setClipToOutline(true);
        page.fullCover.setElevation(dp(12));
        int coverSize = Math.min(dp(360), context.getResources().getDisplayMetrics().widthPixels - dp(40));
        coverSize = Math.min(coverSize, Math.round(context.getResources().getDisplayMetrics().heightPixels * .42f));
        LinearLayout.LayoutParams coverLayout = new LinearLayout.LayoutParams(coverSize, coverSize);
        coverLayout.gravity = Gravity.CENTER_HORIZONTAL;
        coverLayout.setMargins(0, dp(18), 0, dp(28));
        gestureCard.addView(page.fullCover, coverLayout);
        LinearLayout trackInfo = new LinearLayout(context);
        trackInfo.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout textInfo = new LinearLayout(context);
        textInfo.setOrientation(LinearLayout.VERTICAL);
        page.fullTitle = label("", 24, Color.WHITE);
        page.fullTitle.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        page.fullTitle.setMaxLines(2);
        page.fullTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        page.fullTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        page.fullArtist = label("", 15, Color.rgb(205, 193, 202));
        page.fullArtist.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        page.fullArtist.setSingleLine(true);
        page.fullArtist.setEllipsize(android.text.TextUtils.TruncateAt.END);
        page.fullQuality = label("", 12, Color.rgb(255, 77, 115)); page.fullQuality.setSingleLine(true);
        textInfo.addView(page.fullTitle, new LinearLayout.LayoutParams(-1, -2));
        textInfo.addView(page.fullArtist, margin(-1, dp(28), 0, 3, 0, 0));
        textInfo.addView(page.fullQuality, margin(-1, dp(24), 0, 1, 0, 0));
        trackInfo.addView(textInfo, new LinearLayout.LayoutParams(0, -2, 1));
        page.fullLike = icons.create(R.drawable.ic_player_heart, "Добавить в Мне нравится", Color.TRANSPARENT);
        trackInfo.addView(page.fullLike, margin(dp(54), dp(54), 12, 0, 0, 0));
        gestureCard.addView(trackInfo, margin(-1, -2, 2, 0, 2, 12));
        page.screen.addView(gestureCard, new LinearLayout.LayoutParams(-1, -2));
        page.gestureCard = gestureCard;

    }

    private void controls(Page page) {
        page.fullSeek = new SeekBar(context);
        page.screen.addView(page.fullSeek, new LinearLayout.LayoutParams(-1, dp(44)));
        page.fullTime = label("0:00                                      0:00", 12, Color.rgb(190, 181, 190));
        page.fullTime.setGravity(Gravity.CENTER_VERTICAL);
        page.screen.addView(page.fullTime, new LinearLayout.LayoutParams(-1, dp(30)));
        LinearLayout controls = new LinearLayout(context);
        controls.setGravity(Gravity.CENTER);
        page.fullShuffle = icons.create(R.drawable.ic_player_shuffle, "Перемешать", Color.TRANSPARENT);
        ImageButton previous = icons.create(R.drawable.ic_player_previous, "Предыдущий трек", Color.TRANSPARENT);
        page.fullPlayPause = icons.create(R.drawable.ic_player_play, "Воспроизвести", Color.rgb(255, 77, 115));
        ImageButton next = icons.create(R.drawable.ic_player_next, "Следующий трек", Color.TRANSPARENT);
        page.fullRepeat = icons.create(R.drawable.ic_player_repeat, "Режим повтора", Color.TRANSPARENT);
        controls.addView(page.fullShuffle, new LinearLayout.LayoutParams(0, dp(58), 1));
        controls.addView(previous, margin(dp(60), dp(66), 5, 0, 5, 0));
        controls.addView(page.fullPlayPause, margin(dp(76), dp(76), 7, 0, 7, 0));
        controls.addView(next, margin(dp(60), dp(66), 5, 0, 5, 0));
        controls.addView(page.fullRepeat, new LinearLayout.LayoutParams(0, dp(58), 1));
        page.screen.addView(controls, margin(-1, dp(80), 0, 8, 0, 0));
        page.previous = previous;
        page.next = next;
    }

    private TextView label(String text, int sp, int color) { TextView view = new TextView(context); view.setText(text); view.setTextSize(sp); view.setTextColor(color); view.setGravity(Gravity.CENTER_VERTICAL); return view; }
    private LinearLayout column() { LinearLayout view = new LinearLayout(context); view.setOrientation(LinearLayout.VERTICAL); view.setBackgroundColor(Color.rgb(14, 16, 20)); return view; }
    private GradientDrawable round(int color, int radiusDp) { GradientDrawable value = new GradientDrawable(); value.setColor(color); value.setCornerRadius(dp(radiusDp)); return value; }
    private int dp(int value) { return Math.round(value * context.getResources().getDisplayMetrics().density); }
    private LinearLayout.LayoutParams margin(int width, int height, int left, int top, int right, int bottom) { return margin(width, height, left, top, right, bottom, 0); }
    private LinearLayout.LayoutParams margin(int width, int height, int left, int top, int right, int bottom, float weight) { LinearLayout.LayoutParams value = new LinearLayout.LayoutParams(width, height, weight); value.setMargins(dp(left), dp(top), dp(right), dp(bottom)); return value; }
}
