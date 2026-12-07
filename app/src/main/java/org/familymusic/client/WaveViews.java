package org.familymusic.client;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/** A shared Wave page for the persistent library tab and the player's queue entry. */
final class WaveViews extends MusicUi {
    private final BiConsumer<String, ImageView> images;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Dialog dialog;
    private View page;
    private WaveArtworkView artwork;
    private Runnable refresh;
    private boolean checking;
    private boolean visible;

    WaveViews(android.app.Activity activity, BiConsumer<String, ImageView> images) { super(activity); this.images = images; }
    Dialog dialog() { return dialog; }
    boolean shown() { return page != null && page.isShown(); }
    void checking(boolean value) { checking = value; setVisible(visible); }

    View createEmbedded(Supplier<WavePlayback> service, Runnable start, Runnable player, Runnable toggle) {
        return createPage(service, start, player, toggle, true);
    }

    Dialog create(Supplier<WavePlayback> service, Runnable start, Runnable player,
            Runnable toggle, Runnable dismissed) {
        dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(createPage(service, start, player, toggle, false));
        dialog.setOnShowListener(ignored -> setVisible(true));
        dialog.setOnDismissListener(ignored -> { close(); dismissed.run(); });
        return dialog;
    }

    private View createPage(Supplier<WavePlayback> service, Runnable start, Runnable player,
            Runnable toggle, boolean embedded) {
        LinearLayout screen = new LinearLayout(activity) {
            @Override protected void onWindowVisibilityChanged(int visibility) {
                super.onWindowVisibilityChanged(visibility);
                if (visibility == View.VISIBLE) setVisible(visible);
                else { handler.removeCallbacksAndMessages(null); if (artwork != null) artwork.setMoving(false); }
            }
        };
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{activity.getColor(R.color.signal_surface), activity.getColor(R.color.signal_background)}));
        screen.setPadding(dp(16), 0, dp(16), dp(12));
        Button open = smallButton("Плеер");
        open.setContentDescription("Открыть плеер");
        open.setOnClickListener(view -> player.run());
        if (!embedded) {
            LinearLayout top = new LinearLayout(activity);
            top.setGravity(Gravity.CENTER_VERTICAL);
            Button back = headerButton("‹", "Назад"); back.setTextSize(30);
            TextView heading = label("Моя волна", 22, activity.getColor(R.color.signal_text)); heading.setGravity(Gravity.CENTER);
            top.addView(back, new LinearLayout.LayoutParams(dp(48), dp(56)));
            top.addView(heading, new LinearLayout.LayoutParams(0, dp(56), 1));
            top.addView(open, new LinearLayout.LayoutParams(dp(76), dp(44)));
            back.setOnClickListener(view -> dialog.dismiss());
            screen.addView(top);
        }
        ScrollView scroll = new ScrollView(activity); scroll.setFillViewport(true);
        LinearLayout content = column();
        content.setBackgroundColor(Color.TRANSPARENT);
        content.setGravity(Gravity.CENTER);
        content.setPadding(dp(12), dp(12), dp(12), dp(12));
        int width = getResources().getDisplayMetrics().widthPixels;
        int heightDp = Math.round(getResources().getDisplayMetrics().heightPixels / getResources().getDisplayMetrics().density);
        int size = Math.min(width - dp(64), dp(Math.max(180, Math.min(310, heightDp - (embedded ? 470 : 340)))));
        FrameLayout hero = new FrameLayout(activity);
        artwork = new WaveArtworkView(activity, false);
        hero.addView(artwork, new FrameLayout.LayoutParams(-1, -1));
        ImageButton play = iconButton(R.drawable.ic_player_play, "Слушать мою волну", activity.getColor(R.color.signal_accent));
        play.setColorFilter(activity.getColor(R.color.signal_on_accent));
        hero.addView(play, new FrameLayout.LayoutParams(dp(80), dp(80), Gravity.CENTER));
        content.addView(hero, new LinearLayout.LayoutParams(size, size));
        TextView source = label("Вся библиотека", 14, activity.getColor(R.color.signal_muted));
        source.setGravity(Gravity.CENTER);
        content.addView(source, margin(-1, dp(34), 0, 0, 0, 12));
        LinearLayout now = new LinearLayout(activity);
        now.setGravity(Gravity.CENTER_VERTICAL);
        now.setPadding(dp(12), dp(10), dp(12), dp(10));
        now.setBackground(round(activity.getColor(R.color.signal_surface), 18));
        now.setContentDescription("Открыть плеер"); now.setOnClickListener(view -> player.run());
        ImageView cover = new ImageView(activity); cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        cover.setBackground(round(activity.getColor(R.color.signal_raised), 10)); cover.setClipToOutline(true);
        cover.setImageResource(R.drawable.ic_music_note);
        now.addView(cover, new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout metadata = new LinearLayout(activity); metadata.setOrientation(LinearLayout.VERTICAL);
        TextView title = label("", 16, activity.getColor(R.color.signal_text)); title.setTypeface(null, Typeface.BOLD); title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        TextView artist = label("", 13, activity.getColor(R.color.signal_muted)); artist.setSingleLine(true); artist.setEllipsize(TextUtils.TruncateAt.END);
        metadata.addView(title); metadata.addView(artist);
        now.addView(metadata, margin(0, -2, 12, 0, 0, 0, 1));
        content.addView(now, margin(-1, -2, 0, 0, 0, 16));
        TextView status = label("", 14, activity.getColor(R.color.signal_muted)); status.setGravity(Gravity.CENTER);
        content.addView(status, margin(-1, -2, 0, 0, 0, 12));
        play.setOnClickListener(view -> {
            WavePlayback wave = service.get();
            if (wave != null && wave.active() && wave.currentTrack() != null) toggle.run(); else start.run();
        });
        scroll.addView(content); screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        final String[] previousCover = {""};
        final int[] previousIcon = {0};
        refresh = () -> {
            if (!visible || !screen.isAttachedToWindow() || screen.getWindowVisibility() != View.VISIBLE) return;
            WavePlayback wave = service.get();
            boolean active = wave != null && wave.active();
            boolean playing = active && wave.playWhenReady();
            Track track = wave == null ? null : wave.currentTrack();
            boolean enabled = wave != null && !wave.busy() && !checking;
            play.setEnabled(enabled);
            int icon = playing ? R.drawable.ic_player_pause : R.drawable.ic_player_play;
            if (previousIcon[0] != icon) { previousIcon[0] = icon; play.setImageResource(icon); }
            play.setContentDescription(playing ? "Приостановить волну" : active ? "Продолжить волну" : "Слушать мою волну");
            artwork.setMoving(active && wave.isPlaying());
            open.setEnabled(track != null); now.setVisibility(track == null ? View.INVISIBLE : View.VISIBLE);
            text(title, track == null ? "" : track.title); text(artist, track == null ? "" : track.artist);
            String message = wave == null ? "Плеер подключается…" : wave.status();
            text(status, message); status.setVisibility(message.isEmpty() ? View.GONE : View.VISIBLE);
            String image = track == null ? "" : track.coverUrl;
            if (!image.equals(previousCover[0])) {
                previousCover[0] = image;
                if (image.isEmpty()) { cover.setTag(""); cover.setImageResource(R.drawable.ic_music_note); }
                else images.accept(image, cover);
            }
            handler.postDelayed(refresh, 500);
        };
        page = screen;
        screen.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            public void onViewAttachedToWindow(View view) { if (visible) setVisible(true); }
            public void onViewDetachedFromWindow(View view) { handler.removeCallbacksAndMessages(null); artwork.setMoving(false); }
        });
        if (!embedded) applySystemInsets(screen);
        return screen;
    }

    private void text(TextView view, String value) { if (!TextUtils.equals(view.getText(), value)) view.setText(value); }

    void setVisible(boolean value) {
        visible = value; handler.removeCallbacksAndMessages(null);
        if (value && refresh != null && page.isAttachedToWindow()) refresh.run();
        else if (artwork != null) artwork.setMoving(false);
    }

    void close() { setVisible(false); }

    void show() {
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(-1, -1);
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }
    }
}
