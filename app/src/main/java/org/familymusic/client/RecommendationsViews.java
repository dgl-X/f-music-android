package org.familymusic.client;

import android.content.Context;
import android.graphics.Color;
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
        TextView heading = label("Для вас", 22, Color.WHITE);
        heading.setTypeface(null, android.graphics.Typeface.BOLD);
        heading.setGravity(Gravity.CENTER);
        top.addView(close, new LinearLayout.LayoutParams(dp(52), dp(52)));
        top.addView(heading, new LinearLayout.LayoutParams(0, dp(52), 1));
        top.addView(new View(context), new LinearLayout.LayoutParams(dp(52), dp(52)));
        screen.addView(top);
        ScrollView scroll = new ScrollView(context);
        LinearLayout content = column();
        content.setPadding(0, dp(8), 0, dp(20));
        scroll.addView(content);
        JSONArray sections = json.optJSONArray("sections");
        if (sections == null || sections.length() == 0) {
            TextView empty = label("Послушайте несколько треков и поставьте сердечки — здесь появятся персональные подборки.",
                    16, Color.rgb(167, 171, 182));
            empty.setGravity(Gravity.CENTER);
            content.addView(empty, new LinearLayout.LayoutParams(-1, dp(220)));
        } else {
            for (int i = 0; i < sections.length(); i++) {
                addSection(content, sections.optJSONObject(i), i == 0, play);
            }
        }
        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        close.setOnClickListener(view -> dismiss.run());
        return screen;
    }

    private void addSection(LinearLayout content, JSONObject section, boolean first, Play play) {
        JSONArray source = section.optJSONArray("items");
        List<Track> tracks = new ArrayList<>();
        if (source != null) {
            for (int i = 0; i < source.length(); i++) tracks.add(new Track(source.optJSONObject(i)));
        }
        LinearLayout head = new LinearLayout(context);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout text = column();
        TextView title = label(section.optString("title"), 19, Color.WHITE);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        TextView subtitle = label(section.optString("subtitle"), 12, Color.rgb(167, 171, 182));
        text.addView(title);
        text.addView(subtitle, margin(-1, -2, 0, 3, 0, 0));
        head.addView(text, new LinearLayout.LayoutParams(0, -2, 1));
        Button playAll = smallButton.apply("▶  Слушать");
        head.addView(playAll, new LinearLayout.LayoutParams(dp(112), dp(44)));
        content.addView(head, margin(-1, -2, 2, first ? 4 : 14, 2, 8));
        HorizontalScrollView horizontal = new HorizontalScrollView(context);
        horizontal.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        horizontal.addView(row);
        String sourceName = "Для вас · " + section.optString("title");
        for (int i = 0; i < tracks.size(); i++) {
            final int index = i;
            View card = card(tracks.get(i));
            card.setOnClickListener(view -> play.play(tracks, index, sourceName));
            row.addView(card, margin(dp(138), dp(192), 0, 0, 10, 0));
        }
        playAll.setOnClickListener(view -> {
            if (!tracks.isEmpty()) play.play(tracks, 0, sourceName);
        });
        content.addView(horizontal, new LinearLayout.LayoutParams(-1, dp(198)));
    }

    private View card(Track track) {
        LinearLayout card = column();
        card.setPadding(dp(5), dp(5), dp(5), dp(8));
        card.setBackground(round(Color.rgb(25, 28, 35), 15));
        ImageView cover = new ImageView(context);
        cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        cover.setImageResource(R.drawable.ic_music_note);
        cover.setBackground(round(Color.rgb(38, 42, 52), 13));
        cover.setClipToOutline(true);
        if (!track.coverUrl.isEmpty()) imageLoader.accept(track.coverUrl, cover);
        TextView name = label(track.title, 14, Color.WHITE);
        name.setTypeface(null, android.graphics.Typeface.BOLD);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        TextView artist = label(track.artist, 12, Color.rgb(167, 171, 182));
        artist.setSingleLine(true);
        artist.setEllipsize(android.text.TextUtils.TruncateAt.END);
        card.addView(cover, new LinearLayout.LayoutParams(dp(128), dp(128)));
        card.addView(name, margin(dp(128), dp(24), 2, 8, 2, 0));
        card.addView(artist, margin(dp(128), dp(22), 2, 0, 2, 0));
        return card;
    }

    private LinearLayout column() {
        LinearLayout view = new LinearLayout(context);
        view.setOrientation(LinearLayout.VERTICAL);
        view.setBackgroundColor(Color.rgb(14, 16, 20));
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
