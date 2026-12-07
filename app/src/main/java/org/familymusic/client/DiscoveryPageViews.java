package org.familymusic.client;

import android.app.Activity;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Discovery presentation only: service owns the queue and host owns importing likes. */
final class DiscoveryPageViews extends MusicUi {
    interface Like { void set(Track track, boolean liked, Runnable completed); }
    interface Feedback { void set(Track track, boolean blocked, java.util.function.Consumer<String> completed); }
    private Feedback feedback;
    private Track currentTrack, lastDisliked;
    private final ImageButton dislike;
    private Button undo;
    final LinearLayout screen;
    final Button close;
    private final Button play;
    private final ImageView artwork;
    private final TextView name, artist, status, count;
    private final LinearLayout rows;
    private final BiConsumer<String, ImageView> images;
    private final Consumer<Track> select;
    private final Like like;
    private String listKey = "", coverKey = "";
    private boolean feedbackPending;

    DiscoveryPageViews(Activity activity, Runnable start, Runnable openPlayer,
            BiConsumer<String, ImageView> images, Consumer<Track> select, Like like) {
        super(activity);
        this.images = images; this.select = select; this.like = like;
        screen = column();
        screen.setPadding(dp(16), dp(8), dp(16), dp(16));
        close = smallButton("‹");
        close.setContentDescription("Назад");
        LinearLayout header = new LinearLayout(activity);
        ScreenHeader.bind(header, close, label("Открытия", 24, activity.getColor(R.color.signal_text)), null);
        screen.addView(header);
        ScrollView scroll = new ScrollView(activity);
        LinearLayout content = column(); content.setPadding(0, dp(12), 0, dp(24)); scroll.addView(content);
        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        TextView intro = label("Новая музыка по вашим любимым трекам", 16, activity.getColor(R.color.signal_muted));
        content.addView(intro, margin(-1, -2, 4, 0, 4, 16));
        LinearLayout hero = column();
        hero.setPadding(dp(16), dp(16), dp(16), dp(16));
        hero.setBackground(round(activity.getColor(R.color.signal_surface), 24));
        LinearLayout current = new LinearLayout(activity); current.setGravity(Gravity.CENTER_VERTICAL);
        boolean stacked = activity.getResources().getConfiguration().fontScale >= 1.3f;
        if (stacked) { current.setOrientation(LinearLayout.VERTICAL); current.setGravity(Gravity.CENTER_HORIZONTAL); }
        artwork = cover(18);
        artwork.setContentDescription("Открыть полный плеер");
        artwork.setFocusable(true); artwork.setOnClickListener(v -> openPlayer.run());
        current.addView(artwork, new LinearLayout.LayoutParams(dp(88), dp(88)));
        LinearLayout info = column(); info.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        TextView source = label("Из внешних источников", 12, activity.getColor(R.color.signal_accent));
        name = label("Найдём что-то новое", 21, activity.getColor(R.color.signal_text));
        name.setTypeface(null, Typeface.BOLD); name.setMaxLines(3); name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        artist = label("Начните слушать — подборка появится ниже", 14, activity.getColor(R.color.signal_muted));
        info.addView(source); info.addView(name, margin(-1, -2, 0, 6, 0, 4)); info.addView(artist);
        current.addView(info, stacked ? margin(-1, -2, 0, 16, 0, 0) : margin(0, -2, 16, 0, 0, 0, 1));
        hero.addView(current);
        play = button("Слушать открытия"); play.setMinHeight(dp(52));
        play.setOnClickListener(v -> start.run());
        LinearLayout actions = new LinearLayout(activity); actions.setGravity(Gravity.CENTER_VERTICAL);
        actions.addView(play, new LinearLayout.LayoutParams(0,-2,1));
        dislike = iconButton(R.drawable.ic_player_dislike,"Не рекомендовать эту песню",android.graphics.Color.TRANSPARENT);
        dislike.setOnClickListener(v -> {
            if (feedbackPending || feedback == null || currentTrack == null) return;
            Track selected = currentTrack; feedbackPending = true; dislike.setEnabled(false);
            feedback.set(selected,true,message -> {
                feedbackPending = false; dislike.setEnabled(currentTrack != null && feedback != null);
                if (!message.isEmpty()) { message(message); return; }
                lastDisliked = selected; undo.setVisibility(View.VISIBLE);
            });
        });
        actions.addView(dislike, margin(dp(48),dp(52),8,0,0,0));
        hero.addView(actions, margin(-1,-2,0,16,0,0));
        content.addView(hero);
        TextView hint = label("Сердечко добавит песню в вашу библиотеку. Нажмите на обложку, чтобы открыть плеер.",
                13, activity.getColor(R.color.signal_muted));
        content.addView(hint, margin(-1, -2, 4, 12, 4, 0));
        status = label("", 14, activity.getColor(R.color.signal_muted));
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        content.addView(status, margin(-1, -2, 4, 12, 4, 0));
        count = label("В этой подборке", 22, activity.getColor(R.color.signal_text));
        count.setTypeface(null, Typeface.BOLD);
        content.addView(count, margin(-1, -2, 4, 24, 4, 12));
        undo = smallButton("Песня исключена · Отменить"); undo.setVisibility(View.GONE);
        undo.setOnClickListener(v -> {
            if (feedback == null || lastDisliked == null) return;
            undo.setEnabled(false);
            feedback.set(lastDisliked,false,message -> {
                undo.setEnabled(true);
                if (message.isEmpty()) undo.setVisibility(View.GONE); else message(message);
            });
        });
        content.addView(undo, margin(-1,-2,0,0,0,12));
        rows = column(); content.addView(rows);
    }

    void setFeedback(Feedback value) { feedback = value; }

    void startListening() { play.performClick(); }

    void message(String text) { status.setText(text); }

    void bind(List<Track> tracks, Track current, boolean playing, boolean loading, String message) {
        currentTrack = current;
        dislike.setEnabled(!feedbackPending && current != null && feedback != null);
        status.setText(message);
        status.setVisibility(message.isEmpty() ? View.GONE : View.VISIBLE);
        play.setEnabled(!loading || playing);
        play.setText(loading ? playing ? "Пауза" : "Ищем музыку…"
                : playing ? "Пауза" : current == null ? "Слушать открытия" : message.isEmpty() ? "Продолжить" : "Поискать ещё");
        artwork.setEnabled(current != null);
        if (current != null) {
            name.setText(TrackTitle.format(current.title,activity.getColor(R.color.signal_muted))); artist.setText(current.artist);
        } else {
            name.setText("Найдём что-то новое");
            artist.setText("Начните слушать — подборка появится ниже");
        }
        String imageKey = current == null ? "" : current.id + current.coverUrl;
        if (!imageKey.equals(coverKey)) {
            coverKey = imageKey;
            artwork.setImageResource(R.drawable.ic_music_note);
            if (current != null && !current.coverUrl.isEmpty()) images.accept(current.coverUrl, artwork);
        }
        StringBuilder key = new StringBuilder(current == null ? "" : current.id);
        for (Track track : tracks) key.append('|').append(track.id).append(':').append(track.liked);
        if (key.toString().equals(listKey) && rows.getChildCount() > 0) return;
        listKey = key.toString(); rows.removeAllViews();
        count.setText(tracks.isEmpty() ? "В этой подборке" : "В этой подборке · " + tracks.size());
        if (tracks.isEmpty()) {
            TextView empty = label("Здесь появятся найденные композиции. Их можно выбирать и сохранять сердечком.",
                    15, activity.getColor(R.color.signal_muted));
            empty.setPadding(dp(16), dp(20), dp(16), dp(20));
            empty.setBackground(round(activity.getColor(R.color.signal_surface), 16));
            rows.addView(empty); return;
        }
        for (Track track : tracks) addTrack(track, current != null && current.id.equals(track.id));
    }

    private void addTrack(Track track, boolean current) {
        LinearLayout row = new LinearLayout(activity); row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(8), dp(10), dp(4), dp(10)); row.setMinimumHeight(dp(80));
        row.setBackground(round(activity.getColor(current ? R.color.signal_selected : R.color.signal_surface), 16));
        ImageView image = cover(12);
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        if (!track.coverUrl.isEmpty()) images.accept(track.coverUrl, image);
        row.addView(image, new LinearLayout.LayoutParams(dp(52), dp(52)));
        LinearLayout info = column(); info.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        TextView title = label("", 16, activity.getColor(R.color.signal_text));
        title.setText(TrackTitle.format(track.title, activity.getColor(R.color.signal_muted)));
        title.setTypeface(null, Typeface.BOLD); title.setMaxLines(2); title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        info.addView(title);
        TextView detail = label(track.artist + (current ? " · Текущий трек" : ""), 13, activity.getColor(R.color.signal_muted));
        detail.setMaxLines(2); detail.setEllipsize(android.text.TextUtils.TruncateAt.END); detail.setPadding(0, dp(4), 0, 0); info.addView(detail);
        row.addView(info, margin(0, -2, 12, 0, 8, 0, 1));
        ImageButton heart = iconButton(track.liked ? R.drawable.ic_player_heart_filled : R.drawable.ic_player_heart,
                track.liked ? "Убрать из Мне нравится" : "Добавить в библиотеку", android.graphics.Color.TRANSPARENT);
        heart.setColorFilter(activity.getColor(track.liked ? R.color.signal_accent : R.color.signal_muted));
        row.addView(heart, new LinearLayout.LayoutParams(dp(48), dp(48)));
        heart.setOnClickListener(v -> {
            like.set(track, !track.liked, () -> {});
        });
        row.setFocusable(true); row.setOnClickListener(v -> select.accept(track));
        rows.addView(row, margin(-1, -2, 0, 0, 0, 8));
    }

    private ImageView cover(int radius) {
        ImageView view = new ImageView(activity);
        view.setImageResource(R.drawable.ic_music_note);
        view.setScaleType(ImageView.ScaleType.CENTER_CROP);
        view.setBackground(round(activity.getColor(R.color.signal_raised), radius));
        view.setClipToOutline(true); return view;
    }
}
