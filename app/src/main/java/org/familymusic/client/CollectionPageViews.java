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
        screen.addView(header(title, actions::back));
        LinearLayout hero = new LinearLayout(context);hero.setGravity(Gravity.CENTER_VERTICAL);
        hero.setPadding(dp(14), dp(16), dp(14), dp(16));
        int start = isAlbum ? Color.rgb(76, 52, 43) : Color.rgb(82, 42, 49);
        hero.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{start, Color.rgb(24, 24, 29)}));
        ImageView artwork = artwork(isAlbum);
        for (Track track : tracks) if (!track.coverUrl.isEmpty()) { loadImage.accept(track.coverUrl, artwork);break; }
        long seconds = 0;for (Track track : tracks) seconds += (long)track.durationSeconds;
        LinearLayout info = column();info.setBackgroundColor(Color.TRANSPARENT);
        TextView name = label(title, 22, Color.WHITE);name.setTypeface(null, Typeface.BOLD);
        TextView metadata = label((isAlbum ? artist : "Исполнитель") + " · " + tracks.size()
                + " треков · " + Math.max(1, seconds / 60) + " мин.", 13, Color.rgb(205, 199, 202));
        LinearLayout controls = new LinearLayout(context);
        Button play = primaryButton.apply("▶ Слушать"), shuffle = secondaryButton.apply("Перемешать");
        boolean playable = !tracks.isEmpty();
        play.setOnClickListener(view -> { if (playable) actions.play(false); });
        shuffle.setOnClickListener(view -> { if (playable) actions.play(true); });
        controls.addView(play, new LinearLayout.LayoutParams(0, dp(46), 1));
        controls.addView(shuffle, margin(dp(125), dp(46), 8, 0, 0, 0));
        info.addView(name);info.addView(metadata, margin(-1, -2, 0, 5, 0, 8));info.addView(controls);
        hero.addView(artwork, new LinearLayout.LayoutParams(dp(112), dp(112)));
        LinearLayout.LayoutParams infoSize = new LinearLayout.LayoutParams(0, -2, 1);
        infoSize.setMargins(dp(14), 0, 0, 0);hero.addView(info, infoSize);
        screen.addView(hero, margin(-1, -2, 0, 8, 0, 12));
        if (isAlbum) {
            Button download = secondaryButton.apply("↓  Скачать альбом");
            download.setOnClickListener(view -> actions.download());
            screen.addView(download, margin(-1, dp(46), 0, 0, 0, 8));
        }
        LinearLayout list = column(), related = column();
        if (showRelated) { related.setVisibility(View.GONE);list.addView(related); }
        ScrollView scroll = new ScrollView(context);scroll.addView(list);
        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        return new Page(screen, list, related, artwork, info, metadata, artist, tracks.size(), seconds);
    }

    void bindArtist(Page page, JSONObject card) {
        updateArtwork(page, card);
        page.metadata.setText(card.optInt("track_count") + " треков · " + card.optInt("album_count")
                + " альбомов · " + card.optInt("featured_count") + " feat. · " + card.optLong("play_count") + " просл.");
        bio(page, card.optString("bio"), Color.rgb(220, 211, 214));
    }

    void bindAlbum(Page page, JSONObject card, Runnable openArtist) {
        updateArtwork(page, card);int year = card.optInt("year");
        page.metadata.setText(card.optString("artist", page.artist) + " · " + page.trackCount + " треков · "
                + Math.max(1, page.seconds / 60) + " мин." + (year > 0 ? " · " + year : ""));
        page.metadata.setTextColor(Color.rgb(255, 170, 188));
        page.metadata.setOnClickListener(view -> openArtist.run());
        bio(page, card.optString("bio"), Color.rgb(196, 199, 208));
    }

    private View header(String title, Runnable back) {
        LinearLayout top = new LinearLayout(context);top.setGravity(Gravity.CENTER_VERTICAL);
        Button close = secondaryButton.apply("‹");close.setTextSize(28);close.setOnClickListener(view -> back.run());
        TextView name = label(title, 21, Color.WHITE);name.setTypeface(null, Typeface.BOLD);name.setGravity(Gravity.CENTER);
        top.addView(close, new LinearLayout.LayoutParams(dp(52), dp(52)));
        top.addView(name, new LinearLayout.LayoutParams(0, dp(52), 1));
        top.addView(new View(context), new LinearLayout.LayoutParams(dp(52), dp(52)));return top;
    }
    private ImageView artwork(boolean album) {
        ImageView artwork = new ImageView(context);artwork.setScaleType(ImageView.ScaleType.CENTER_CROP);
        artwork.setImageResource(R.drawable.ic_music_note);
        GradientDrawable background = new GradientDrawable();background.setColor(Color.rgb(38, 42, 52));
        if (album) background.setCornerRadius(dp(14));else background.setShape(GradientDrawable.OVAL);
        artwork.setBackground(background);artwork.setClipToOutline(true);return artwork;
    }
    private void updateArtwork(Page page, JSONObject card) {
        String image = card.optString("image_url");if (!image.isEmpty()) loadImage.accept(image, page.artwork);
    }
    private void bio(Page page, String text, int color) {
        if (!text.isEmpty()) page.info.addView(label(text, 13, color), 2, margin(-1, -2, 0, 0, 0, 9));
    }
    private LinearLayout column() {
        LinearLayout view = new LinearLayout(context);view.setOrientation(LinearLayout.VERTICAL);
        view.setBackgroundColor(Color.rgb(14, 16, 20));return view;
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
