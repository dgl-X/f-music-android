package org.familymusic.client;

import android.content.Context;
import android.content.res.ColorStateList;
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
        LinearLayout screen, gestureCard, content;
        android.widget.ScrollView scroll;
        Button close, connect, queue, undoFeedback;
        ImageView fullCover;
        TextView fullTitle, fullArtist, fullQuality, fullTime;
        ImageButton fullDislike, fullLike, fullShuffle, fullPlayPause, fullRepeat, previous, next;
        SeekBar fullSeek;
    }

    Page create(boolean connectEnabled) {
        Page page = new Page();
        LinearLayout screen = column();
        screen.setPadding(dp(20), dp(8), dp(20), dp(18));
        screen.setBackgroundColor(context.getColor(R.color.signal_background));

        page.screen = screen;
        header(page, connectEnabled);
        page.scroll = new android.widget.ScrollView(context);
        page.scroll.setFillViewport(true);
        page.scroll.setClipToPadding(false);
        page.content = column();
        page.scroll.addView(page.content, new android.widget.ScrollView.LayoutParams(-1, -2));
        screen.addView(page.scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        page.content.addView(new View(context), new LinearLayout.LayoutParams(1, 0, 1));
        artworkAndMetadata(page);
        page.undoFeedback = headers.create("Песня исключена · Отменить", "Отменить дизлайк");
        page.undoFeedback.setTextSize(13); page.undoFeedback.setVisibility(View.GONE);
        page.undoFeedback.setMinHeight(dp(48));
        page.content.addView(page.undoFeedback,new LinearLayout.LayoutParams(-1,-2));
        controls(page);
        page.content.addView(new View(context), new LinearLayout.LayoutParams(1, 0, 2));
        return page;
    }

    private void header(Page page, boolean connectEnabled) {
        LinearLayout top = new LinearLayout(context);
        top.setGravity(Gravity.CENTER_VERTICAL);
        Button close = headers.create("⌄", "Свернуть плеер");
        TextView caption = label("Сейчас играет", 13, context.getColor(R.color.signal_muted));
        caption.setTypeface(null, android.graphics.Typeface.BOLD);
        caption.setGravity(Gravity.CENTER);
        top.addView(close, new LinearLayout.LayoutParams(dp(48), dp(48)));
        caption.setMinHeight(dp(48));
        top.addView(caption, new LinearLayout.LayoutParams(0, -2, 1));
        Button connectButton = headers.create("▧", "Слушать на другом устройстве");
        connectButton.setVisibility(connectEnabled ? View.VISIBLE : View.GONE);
        top.addView(connectButton, new LinearLayout.LayoutParams(dp(48), dp(48)));
        page.fullDislike = icons.create(R.drawable.ic_player_dislike,"Не рекомендовать эту песню",Color.TRANSPARENT);
        page.fullDislike.setVisibility(View.GONE);
        top.addView(page.fullDislike,new LinearLayout.LayoutParams(dp(48),dp(48)));
        Button queueButton = headers.create("≡", "Открыть очередь");
        queueButton.setTextSize(23);
        queueButton.setContentDescription("Открыть очередь");
        top.addView(queueButton, new LinearLayout.LayoutParams(dp(48), dp(48)));
        for (Button action : new Button[]{close, connectButton, queueButton}) {
            action.setTextColor(context.getColor(R.color.signal_text));
        }
        page.screen.addView(top);
        page.close = close;
        page.connect = connectButton;
        page.queue = queueButton;

    }

    private void artworkAndMetadata(Page page) {
        LinearLayout gestureCard = column();
        gestureCard.setBackgroundColor(Color.TRANSPARENT);
        page.fullCover = new ImageView(context);
        page.fullCover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        page.fullCover.setImageResource(R.drawable.ic_music_note);
        page.fullCover.setBackground(round(context.getColor(R.color.signal_raised), 24));
        page.fullCover.setClipToOutline(true);
        page.fullCover.setElevation(0);
        int coverSize = Math.min(dp(340), context.getResources().getDisplayMetrics().widthPixels - dp(40));
        int availableHeight = context.getResources().getConfiguration().screenHeightDp;
        int metadataSpace = Math.max(0, Math.round((context.getResources().getConfiguration().fontScale - 1f) * 105));
        coverSize = Math.min(coverSize, dp(Math.max(120, availableHeight - 405 - metadataSpace)));
        LinearLayout.LayoutParams coverLayout = new LinearLayout.LayoutParams(coverSize, coverSize);
        coverLayout.gravity = Gravity.CENTER_HORIZONTAL;
        coverLayout.setMargins(0, dp(12), 0, dp(16));
        gestureCard.addView(page.fullCover, coverLayout);
        LinearLayout trackInfo = new LinearLayout(context);
        trackInfo.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout textInfo = new LinearLayout(context);
        textInfo.setOrientation(LinearLayout.VERTICAL);
        page.fullTitle = label("", 28, context.getColor(R.color.signal_text));
        page.fullTitle.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        page.fullTitle.setMaxLines(2);
        page.fullTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        page.fullTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        page.fullArtist = label("", 15, context.getColor(R.color.signal_muted));
        page.fullArtist.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        page.fullArtist.setSingleLine(true);
        page.fullArtist.setEllipsize(android.text.TextUtils.TruncateAt.END);
        page.fullQuality = label("", 12, context.getColor(R.color.signal_accent)); page.fullQuality.setSingleLine(true);
        textInfo.addView(page.fullTitle, new LinearLayout.LayoutParams(-1, -2));
        textInfo.addView(page.fullArtist, margin(-1, -2, 0, 3, 0, 0));
        textInfo.addView(page.fullQuality, margin(-1, -2, 0, 1, 0, 0));
        trackInfo.addView(textInfo, new LinearLayout.LayoutParams(0, -2, 1));
        page.fullLike = icons.create(R.drawable.ic_player_heart, "Добавить в Мне нравится", Color.TRANSPARENT);
        trackInfo.addView(page.fullLike, margin(dp(54), dp(54), 12, 0, 0, 0));
        gestureCard.addView(trackInfo, margin(-1, -2, 2, 0, 2, 12));
        page.content.addView(gestureCard, new LinearLayout.LayoutParams(-1, -2));
        page.gestureCard = gestureCard;

    }

    private void controls(Page page) {
        page.fullSeek = new SeekBar(context);
        ColorStateList accent = ColorStateList.valueOf(context.getColor(R.color.signal_accent));
        page.fullSeek.setProgressTintList(accent);
        page.fullSeek.setThumbTintList(accent);
        page.fullSeek.setSecondaryProgressTintList(ColorStateList.valueOf(context.getColor(R.color.signal_muted)));
        page.fullSeek.setProgressBackgroundTintList(ColorStateList.valueOf(context.getColor(R.color.signal_outline)));
        page.content.addView(page.fullSeek, new LinearLayout.LayoutParams(-1, dp(44)));
        page.fullTime = label("0:00   ·   0:00", 12, context.getColor(R.color.signal_muted));
        page.fullTime.setGravity(Gravity.CENTER_VERTICAL);
        page.content.addView(page.fullTime, new LinearLayout.LayoutParams(-1, dp(30)));
        LinearLayout controls = new LinearLayout(context);
        controls.setGravity(Gravity.CENTER);
        page.fullShuffle = icons.create(R.drawable.ic_player_shuffle, "Перемешать", Color.TRANSPARENT);
        ImageButton previous = icons.create(R.drawable.ic_player_previous, "Предыдущий трек", Color.TRANSPARENT);
        page.fullPlayPause = icons.create(R.drawable.ic_player_play, "Воспроизвести", context.getColor(R.color.signal_accent));
        ImageButton next = icons.create(R.drawable.ic_player_next, "Следующий трек", Color.TRANSPARENT);
        page.fullRepeat = icons.create(R.drawable.ic_player_repeat, "Режим повтора", Color.TRANSPARENT);
        int text = context.getColor(R.color.signal_text);
        previous.setColorFilter(text);
        next.setColorFilter(text);
        page.fullLike.setColorFilter(text);
        page.fullPlayPause.setColorFilter(context.getColor(R.color.signal_on_accent));
        controls.addView(page.fullShuffle, new LinearLayout.LayoutParams(0, dp(52), 1));
        controls.addView(previous, new LinearLayout.LayoutParams(0, dp(52), 1));
        controls.addView(page.fullPlayPause, new LinearLayout.LayoutParams(dp(70), dp(70)));
        controls.addView(next, new LinearLayout.LayoutParams(0, dp(52), 1));
        controls.addView(page.fullRepeat, new LinearLayout.LayoutParams(0, dp(52), 1));
        page.content.addView(controls, margin(-1, dp(76), 0, 4, 0, 0));
        page.previous = previous;
        page.next = next;
    }

    private TextView label(String text, int sp, int color) { TextView view = new TextView(context); view.setText(text); view.setTextSize(sp); view.setTextColor(color); view.setGravity(Gravity.CENTER_VERTICAL); view.setIncludeFontPadding(false); view.setLineSpacing(0, 1.1f); return view; }
    private LinearLayout column() { LinearLayout view = new LinearLayout(context); view.setOrientation(LinearLayout.VERTICAL); return view; }
    private GradientDrawable round(int color, int radiusDp) { GradientDrawable value = new GradientDrawable(); value.setColor(color); value.setCornerRadius(dp(radiusDp)); return value; }
    private int dp(int value) { return Math.round(value * context.getResources().getDisplayMetrics().density); }
    private LinearLayout.LayoutParams margin(int width, int height, int left, int top, int right, int bottom) { return margin(width, height, left, top, right, bottom, 0); }
    private LinearLayout.LayoutParams margin(int width, int height, int left, int top, int right, int bottom, float weight) { LinearLayout.LayoutParams value = new LinearLayout.LayoutParams(width, height, weight); value.setMargins(dp(left), dp(top), dp(right), dp(bottom)); return value; }
}
