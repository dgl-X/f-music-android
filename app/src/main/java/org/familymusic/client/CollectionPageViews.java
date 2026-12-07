package org.familymusic.client;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;
import org.json.JSONObject;

/** Collection header/hero presentation. The caller owns requests, dialog and playback. */
final class CollectionPageViews {
    interface Actions {
        void back();
        void play(boolean shuffle);
        void download();
    }

    static final class Page {
        final LinearLayout screen, tracks, relatedAlbums;
        private final ImageView artwork;
        private final LinearLayout info;
        private final TextView metadata;
        private TextView biography;
        private final String artist;
        private final int trackCount;
        private final long seconds;
        Page(LinearLayout screen, LinearLayout tracks, LinearLayout relatedAlbums, ImageView artwork,
             LinearLayout info, TextView metadata, String artist, int trackCount, long seconds) {
            this.screen = screen; this.tracks = tracks; this.relatedAlbums = relatedAlbums;
            this.artwork = artwork; this.info = info; this.metadata = metadata;
            this.artist = artist; this.trackCount = trackCount; this.seconds = seconds;
        }
    }

    private final Context context;
    private final Function<String, Button> primaryButton, secondaryButton;
    private final BiConsumer<String, ImageView> loadImage;

    CollectionPageViews(Context context, Function<String, Button> primaryButton,
                        Function<String, Button> secondaryButton, BiConsumer<String, ImageView> loadImage) {
        this.context = context; this.primaryButton = primaryButton;
        this.secondaryButton = secondaryButton; this.loadImage = loadImage;
    }

    Page create(String artist, String album, List<Track> tracks, boolean showRelated, Actions actions) {
        boolean isAlbum = !album.isEmpty();String title = isAlbum ? album : artist;
        LinearLayout screen = column();screen.setPadding(dp(14), dp(8), dp(14), dp(18));
        screen.addView(header(isAlbum ? "Альбом" : "Исполнитель", actions::back));
        LinearLayout hero = new LinearLayout(context);hero.setOrientation(LinearLayout.VERTICAL);hero.setGravity(Gravity.CENTER_HORIZONTAL);
        hero.setPadding(dp(22), dp(24), dp(22), dp(22));
        GradientDrawable panel = new GradientDrawable();
        panel.setColor(context.getColor(R.color.signal_surface));
        panel.setCornerRadius(dp(24));
        panel.setStroke(dp(1), context.getColor(R.color.signal_outline));
        hero.setBackground(panel);
        ImageView artwork = artwork(isAlbum);
        for (Track track : tracks) if (!track.coverUrl.isEmpty()) { loadImage.accept(track.coverUrl, artwork);break; }
        long seconds = 0;for (Track track : tracks) seconds += (long)track.durationSeconds;
        LinearLayout info = column();info.setBackgroundColor(Color.TRANSPARENT);
        TextView name = label(title, 30, context.getColor(R.color.signal_text));name.setTypeface(null, Typeface.BOLD);name.setGravity(Gravity.CENTER);name.setMaxLines(3);name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        TextView metadata = label((isAlbum ? artist : "Исполнитель") + " · " + tracks.size()
                + " " + MusicText.trackWord(tracks.size()) + (tracks.isEmpty() ? "" : " · " + Math.max(1, seconds / 60) + " мин."), 14, context.getColor(R.color.signal_muted));metadata.setGravity(Gravity.CENTER);
        LinearLayout controls = new LinearLayout(context);
        boolean stacked = context.getResources().getConfiguration().fontScale >= 1.3f
                || context.getResources().getConfiguration().screenWidthDp < 360;
        controls.setOrientation(stacked ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        Button play = primaryButton.apply("▶ Слушать"), shuffle = secondaryButton.apply("Перемешать");
        styleAction(play, true);
        styleAction(shuffle, false);
        boolean playable = !tracks.isEmpty();
        play.setEnabled(playable);
        shuffle.setEnabled(playable);
        play.setOnClickListener(view -> { if (playable) actions.play(false); });
        shuffle.setOnClickListener(view -> { if (playable) actions.play(true); });
        controls.addView(play, stacked ? new LinearLayout.LayoutParams(-1, -2) : new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams shuffleSize = stacked ? margin(-1, -2, 0, 8, 0, 0) : margin(0, -2, 8, 0, 0, 0);
        if (!stacked) shuffleSize.weight = 1;
        controls.addView(shuffle, shuffleSize);
        info.addView(name);
        info.addView(metadata, margin(-1, -2, 0, 7, 0, 0));
        hero.addView(artwork, new LinearLayout.LayoutParams(dp(200), dp(200)));
        LinearLayout.LayoutParams infoSize = margin(-1, -2, 0, 20, 0, 0);
        hero.addView(info, infoSize);
        LinearLayout content = column(), list = column(), related = column();
        content.addView(hero, margin(-1, -2, 0, 8, 0, 12));
        content.addView(controls, margin(-1, -2, 0, 0, 0, 10));
        if (isAlbum) {
            Button download = secondaryButton.apply("↓  Скачать альбом");
            styleAction(download, false);
            download.setEnabled(playable);
            download.setOnClickListener(view -> { if (playable) actions.download(); });
            content.addView(download, margin(-1, -2, 0, 0, 0, 8));
        }
        if (showRelated) { related.setVisibility(View.GONE);list.addView(related); }
        content.addView(list);
        ScrollView scroll = new ScrollView(context);scroll.addView(content);
        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        return new Page(screen, list, related, artwork, info, metadata, artist, tracks.size(), seconds);
    }

    void bindArtist(Page page, JSONObject card) {
        updateArtwork(page, card);
        page.metadata.setText(card.optInt("track_count") + " треков · " + card.optInt("album_count")
                + " альбомов · " + card.optInt("featured_count") + " feat. · " + card.optLong("play_count") + " просл.");
        bio(page, card.optString("bio"), context.getColor(R.color.signal_muted));
    }

    void bindAlbum(Page page, JSONObject card, Runnable openArtist) {
        updateArtwork(page, card);int year = card.optInt("year");
        page.metadata.setText(card.optString("artist", page.artist) + " · " + page.trackCount + " " + MusicText.trackWord(page.trackCount)
                + (page.trackCount == 0 ? "" : " · " + Math.max(1, page.seconds / 60) + " мин.") + (year > 0 ? " · " + year : ""));
        page.metadata.setTextColor(context.getColor(R.color.signal_accent));
        page.metadata.setMinimumHeight(dp(48));
        page.metadata.setContentDescription("Открыть исполнителя «" + card.optString("artist", page.artist) + "»");
        page.metadata.setFocusable(true);
        page.metadata.setOnClickListener(view -> openArtist.run());
        bio(page, card.optString("bio"), context.getColor(R.color.signal_muted));
    }

    private View header(String title, Runnable back) {
        LinearLayout top = new LinearLayout(context);top.setGravity(Gravity.CENTER_VERTICAL);
        Button close = secondaryButton.apply("‹");close.setTextSize(28);styleAction(close, false);close.setContentDescription("Назад");close.setOnClickListener(view -> back.run());
        TextView name = label(title, 21, context.getColor(R.color.signal_text));name.setTypeface(null, Typeface.BOLD);name.setGravity(Gravity.CENTER);
        ScreenHeader.bind(top, close, name, null);
        return top;
    }
    private void styleAction(Button button, boolean primary) {
        GradientDrawable background = new GradientDrawable();
        background.setCornerRadius(dp(14));
        background.setColor(context.getColor(primary ? R.color.signal_accent : R.color.signal_surface));
        if (!primary) background.setStroke(dp(1), context.getColor(R.color.signal_outline));
        button.setBackground(background);
        button.setTextColor(context.getColor(primary ? R.color.signal_on_accent : R.color.signal_text));
        button.setMinHeight(dp(48));
    }

    private ImageView artwork(boolean album) {
        ImageView artwork = new ImageView(context);artwork.setScaleType(ImageView.ScaleType.CENTER_CROP);
        artwork.setImageResource(R.drawable.ic_music_note);
        GradientDrawable background = new GradientDrawable();background.setColor(context.getColor(R.color.signal_raised));
        if (album) background.setCornerRadius(dp(22));else background.setShape(GradientDrawable.OVAL);
        artwork.setBackground(background);artwork.setClipToOutline(true);
        artwork.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);return artwork;
    }
    private void updateArtwork(Page page, JSONObject card) {
        String image = card.isNull("image_url") ? "" : card.optString("image_url");if (!image.isEmpty()) loadImage.accept(image, page.artwork);
    }
    private void bio(Page page, String text, int color) {
        if (page.biography == null) {
            page.biography = label("", 14, color);
            page.biography.setLineSpacing(dp(3), 1);
            page.info.addView(page.biography, margin(-1, -2, 0, 12, 0, 0));
        }
        page.biography.setText(text);
        page.biography.setVisibility(text.isEmpty() ? View.GONE : View.VISIBLE);
    }
    private LinearLayout column() {
        LinearLayout view = new LinearLayout(context);view.setOrientation(LinearLayout.VERTICAL);
        view.setBackgroundColor(context.getColor(R.color.signal_background));return view;
    }
    private TextView label(String text, int size, int color) {
        TextView view = new TextView(context);view.setText(text);view.setTextSize(size);view.setTextColor(color);return view;
    }
    private int dp(int value) { return Math.round(value * context.getResources().getDisplayMetrics().density); }
    private LinearLayout.LayoutParams margin(int width, int height, int left, int top, int right, int bottom) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(width, height);
        params.setMargins(dp(left), dp(top), dp(right), dp(bottom));return params;
    }
}
