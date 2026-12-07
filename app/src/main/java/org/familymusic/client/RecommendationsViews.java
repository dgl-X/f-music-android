package org.familymusic.client;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;
import org.json.JSONArray;
import org.json.JSONObject;

/** Recommendation presentation. Requests, navigation scope and playback remain with the caller. */
final class RecommendationsViews {
    interface Play {
        void play(List<Track> tracks, int index, String sourceName);
    }

    private final Context context;
    private final Function<String, Button> smallButton;
    private final BiConsumer<String, ImageView> imageLoader;

    RecommendationsViews(Context context, Function<String, Button> smallButton,
            BiConsumer<String, ImageView> imageLoader) {
        this.context = context;
        this.smallButton = smallButton;
        this.imageLoader = imageLoader;
    }

    LinearLayout create(JSONObject json, Runnable dismiss, Play play) {
        LinearLayout screen = column();
        screen.setPadding(dp(14), dp(8), dp(14), dp(18));
        LinearLayout top = new LinearLayout(context);
        top.setGravity(Gravity.CENTER_VERTICAL);
        Button close = smallButton.apply("‹");
        close.setTextSize(28);
        close.setContentDescription("Назад");
        TextView heading = label("Для вас", 26, context.getColor(R.color.signal_text));
        heading.setTypeface(null, android.graphics.Typeface.BOLD);
        heading.setGravity(Gravity.CENTER);
        ScreenHeader.bind(top, close, heading, null);

        screen.addView(top);
        ScrollView scroll = new ScrollView(context);
        LinearLayout content = column();
        content.setPadding(0, dp(8), 0, dp(20));
        scroll.addView(content);
        JSONArray sections = json.optJSONArray("sections");
        if (sections == null || sections.length() == 0) {
            TextView empty = label("Послушайте несколько треков и поставьте сердечки — здесь появятся персональные подборки.",
                    16, context.getColor(R.color.signal_muted));
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(20), dp(32), dp(20), dp(32));
            empty.setBackground(round(context.getColor(R.color.signal_surface), 14));
            content.addView(empty, new LinearLayout.LayoutParams(-1, -2));
            Button browse = smallButton.apply("Вернуться к музыке");
            browse.setMinHeight(dp(48)); browse.setOnClickListener(view -> dismiss.run());
            content.addView(browse, margin(-1, -2, 0, 12, 0, 0));
        } else {
            for (int i = 0; i < sections.length(); i++) {
                addSection(content, sections.optJSONObject(i), i == 0, play);
            }
        }
        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        close.setOnClickListener(view -> dismiss.run());
        return screen;
    }

    void addSection(LinearLayout content, JSONObject section, boolean first, Play play) {
        if (section == null) return;
        JSONArray source = section.optJSONArray("items");
        List<Track> tracks = new ArrayList<>();
        if (source != null) {
            for (int i = 0; i < source.length(); i++) {
                JSONObject item = source.optJSONObject(i);
                if (item != null) tracks.add(new Track(item));
            }
        }
        LinearLayout head = new LinearLayout(context);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout text = column();
        TextView title = label(section.optString("title"), first ? 23 : 21, context.getColor(R.color.signal_text));
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        TextView subtitle = label(section.optString("subtitle"), 13, context.getColor(R.color.signal_muted));
        text.addView(title);
        text.addView(subtitle, margin(-1, -2, 0, 3, 0, 0));
        head.addView(text, new LinearLayout.LayoutParams(0, -2, 1));
        Button playAll = smallButton.apply("▶");
        playAll.setContentDescription("Слушать подборку «" + section.optString("title") + "»");
        playAll.setEnabled(!tracks.isEmpty());
        playAll.setTextSize(18);
        playAll.setPadding(0, 0, 0, 0);
        playAll.setTextColor(context.getColor(R.color.signal_on_accent));
        playAll.setBackground(round(context.getColor(R.color.signal_accent), 14));
        head.addView(playAll, margin(dp(48), dp(48), 8, 0, 0, 0));
        content.addView(head, margin(-1, -2, 2, first ? 4 : 22, 2, 10));
        HorizontalScrollView horizontal = new HorizontalScrollView(context);
        horizontal.setHorizontalScrollBarEnabled(false);
        horizontal.setContentDescription(section.optString("title"));
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        horizontal.addView(row);
        String sourceName = "Для вас · " + section.optString("title");
        for (int i = 0; i < tracks.size(); i++) {
            final int index = i;
            int cardWidth = context.getResources().getConfiguration().fontScale >= 1.3f ? 180 : first ? 164 : 144;
            View card = card(tracks.get(i), cardWidth);
            card.setOnClickListener(view -> play.play(tracks, index, sourceName));
            row.addView(card, margin(dp(cardWidth), -2, 0, 0, 14, 0));
        }
        playAll.setOnClickListener(view -> {
            if (!tracks.isEmpty()) play.play(tracks, 0, sourceName);
        });
        if (tracks.isEmpty()) {
            TextView empty = label("В этой подборке пока нет треков", 14, context.getColor(R.color.signal_muted));
            empty.setPadding(dp(4), dp(12), dp(4), dp(20));
            content.addView(empty);
        } else content.addView(horizontal, new LinearLayout.LayoutParams(-1, -2));
    }

    private View card(Track track, int cardWidth) {
        LinearLayout card = column();
        int artworkSize = cardWidth - 16;
        card.setPadding(dp(8), dp(8), dp(8), dp(10));
        card.setBackground(round(context.getColor(R.color.signal_surface), 15));
        ImageView cover = new ImageView(context);
        cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        cover.setImageResource(R.drawable.ic_music_note);
        cover.setBackground(round(context.getColor(R.color.signal_raised), 13));
        cover.setClipToOutline(true);
        cover.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        if (!track.coverUrl.isEmpty()) imageLoader.accept(track.coverUrl, cover);
        TextView name = label("", 14, context.getColor(R.color.signal_text));
        name.setText(TrackTitle.format(track.title, context.getColor(R.color.signal_muted)));
        name.setTypeface(null, android.graphics.Typeface.BOLD);
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        TextView artist = label(track.artist, 12, context.getColor(R.color.signal_muted));
        artist.setMaxLines(2);
        artist.setEllipsize(android.text.TextUtils.TruncateAt.END);
        card.addView(cover, new LinearLayout.LayoutParams(dp(artworkSize), dp(artworkSize)));
        card.addView(name, margin(-1, -2, 2, 8, 2, 0));
        card.addView(artist, margin(-1, -2, 2, 3, 2, 0));
        card.setFocusable(true);
        card.setContentDescription("Слушать «" + track.title + "», " + track.artist);
        return card;
    }

    private LinearLayout column() {
        LinearLayout view = new LinearLayout(context);
        view.setOrientation(LinearLayout.VERTICAL);
        view.setBackgroundColor(context.getColor(R.color.signal_background));
        return view;
    }

    private TextView label(String text, int sp, int color) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(sp);
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    private GradientDrawable round(int color, int radiusDp) {
        GradientDrawable value = new GradientDrawable();
        value.setColor(color);
        value.setCornerRadius(dp(radiusDp));
        return value;
    }

    private int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private LinearLayout.LayoutParams margin(int width, int height, int left, int top, int right, int bottom) {
        LinearLayout.LayoutParams value = new LinearLayout.LayoutParams(width, height);
        value.setMargins(dp(left), dp(top), dp(right), dp(bottom));
        return value;
    }
}
