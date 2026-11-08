package org.familymusic.client;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import org.json.JSONArray;
import org.json.JSONObject;

/** Catalog widgets only: no HTTP, dialog ownership, playback state or private executor. */
final class CatalogCardViews {
    private static final int SURFACE = Color.rgb(25, 28, 35);
    private static final int MUTED = Color.rgb(167, 171, 182);
    private final Context context;
    private final BiConsumer<String, ImageView> loadImage;

    CatalogCardViews(Context context, BiConsumer<String, ImageView> loadImage) {
        this.context = context; this.loadImage = loadImage;
    }

    View album(JSONObject item, Runnable open) {
        LinearLayout row = row(14);
        row.setPadding(dp(6), dp(6), dp(12), dp(6));
        ImageView cover = artwork(item, 11, false);
        LinearLayout text = column();
        text.addView(name(item.optString("name"), 16));
        int count = item.optInt("track_count"), year = item.optInt("year");
        TextView meta = label(item.optString("artist") + " · " + count + " " + trackWord(count)
                + (year > 0 ? " · " + year : ""), 12, MUTED);
        singleLine(meta); text.addView(meta);
        row.addView(cover, size(68, 68));
        LinearLayout.LayoutParams words = new LinearLayout.LayoutParams(0, dp(68), 1);
        words.setMargins(dp(13), 0, 0, 0); row.addView(text, words);
        row.setOnClickListener(view -> open.run()); return row;
    }

    View artist(JSONObject item, Runnable open) {
        LinearLayout row = row(14);
        row.setPadding(dp(6), dp(6), dp(12), dp(6));
        ImageView image = artwork(item, 0, true);
        LinearLayout text = column(); text.addView(name(item.optString("name"), 16));
        int count = item.optInt("track_count"), featured = item.optInt("featured_count");
        text.addView(label(count + " " + trackWord(count) + (featured > 0 ? " · " + featured + " feat." : ""), 12, MUTED));
        row.addView(image, size(68, 68));
        LinearLayout.LayoutParams words = new LinearLayout.LayoutParams(0, dp(68), 1);
        words.setMargins(dp(13), 0, 0, 0); row.addView(text, words);
        row.setOnClickListener(view -> open.run()); return row;
    }

    View artistAlbum(JSONObject item, Runnable open) {
        LinearLayout card = column();
        card.setPadding(dp(5), dp(5), dp(5), dp(8)); card.setBackground(round(SURFACE, 15));
        int total = item.optInt("track_count"), credited = item.optInt("credited_track_count"), year = item.optInt("year");
        String detail = (year > 0 ? year + " · " : "") + total + " " + trackWord(total)
                + (item.optString("artist_role").equals("featured") && credited > 0 && credited < total
                ? " · " + credited + " с участием" : "");
        TextView meta = label(detail, 12, MUTED); meta.setSingleLine(true);
        card.addView(artwork(item, 12, false), size(126, 126));
        card.addView(name(item.optString("name"), 14), margin(126, 24, 2, 7, 2, 0));
        card.addView(meta, margin(126, 22, 2, 0, 2, 0));
        card.setOnClickListener(view -> open.run()); return card;
    }

    void artistAlbumSection(LinearLayout target, JSONArray items, String role, String title, Consumer<JSONObject> open) {
        LinearLayout cards = new LinearLayout(context);
        for (int i = 0; items != null && i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item == null || !role.equals(item.optString("artist_role", "primary"))) continue;
            cards.addView(artistAlbum(item, () -> open.accept(item)), margin(136, 190, 0, 0, 10, 0));
        }
        if (cards.getChildCount() == 0) return;
        TextView heading = label(title, 12, Color.rgb(145, 149, 160));
        heading.setPadding(dp(4), dp(14), 0, dp(8)); target.addView(heading);
        HorizontalScrollView scroll = new HorizontalScrollView(context);
        scroll.setHorizontalScrollBarEnabled(false); scroll.addView(cards);
        target.addView(scroll, new LinearLayout.LayoutParams(-1, dp(196)));
    }

    View compact(JSONObject item, boolean album, Runnable open) {
        LinearLayout row = row(13);
        LinearLayout text = column(); text.setBackgroundColor(Color.rgb(14, 16, 20));
        TextView title = label(item.optString("name"), 16, Color.WHITE); title.setTypeface(null, Typeface.BOLD);
        int year = item.optInt("year");
        text.addView(title);
        text.addView(label((album ? item.optString("artist") + " · " : "") + item.optInt("track_count")
                + " треков" + (year > 0 ? " · " + year : ""), 12, MUTED));
        row.addView(artwork(item, 11, false), size(58, 58));
        LinearLayout.LayoutParams words = new LinearLayout.LayoutParams(0, dp(66), 1);
        words.setMargins(dp(12), 0, 0, 0); row.addView(text, words);
        row.setOnClickListener(view -> open.run()); return row;
    }

    private ImageView artwork(JSONObject item, int radius, boolean circular) {
        ImageView image = new ImageView(context);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP); image.setImageResource(R.drawable.ic_music_note);
        GradientDrawable background = round(Color.rgb(38, 42, 52), radius);
        if (circular) background.setShape(GradientDrawable.OVAL);
        image.setBackground(background); image.setClipToOutline(true);
        String url = item.optString("image_url"), coverId = item.optString("cover_track_id");
        if (!url.isEmpty()) loadImage.accept(url, image);
        else if (!coverId.isEmpty()) loadImage.accept("/api/v1/tracks/" + coverId + "/cover", image);
        return image;
    }

    private LinearLayout row(int radius) {
        LinearLayout row = new LinearLayout(context); row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(round(SURFACE, radius)); return row;
    }

    private LinearLayout column() {
        LinearLayout column = new LinearLayout(context); column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    private TextView name(String value, int size) {
        TextView name = label(value, size, Color.WHITE); name.setTypeface(null, Typeface.BOLD);
        singleLine(name); return name;
    }

    private TextView label(String value, int size, int color) {
        TextView view = new TextView(context); view.setText(value); view.setTextSize(size); view.setTextColor(color); return view;
    }

    private void singleLine(TextView view) { view.setSingleLine(true); view.setEllipsize(TextUtils.TruncateAt.END); }
    private int dp(int value) { return Math.round(value * context.getResources().getDisplayMetrics().density); }
    private LinearLayout.LayoutParams size(int width, int height) { return new LinearLayout.LayoutParams(dp(width), dp(height)); }
    private LinearLayout.LayoutParams margin(int width, int height, int left, int top, int right, int bottom) {
        LinearLayout.LayoutParams value = size(width, height); value.setMargins(dp(left), dp(top), dp(right), dp(bottom)); return value;
    }
    private GradientDrawable round(int color, int radius) {
        GradientDrawable value = new GradientDrawable(); value.setColor(color); value.setCornerRadius(dp(radius)); return value;
    }
    private String trackWord(int count) {
        int mod100 = count % 100, mod10 = count % 10;
        return mod100 >= 11 && mod100 <= 14 ? "треков" : mod10 == 1 ? "трек" : mod10 >= 2 && mod10 <= 4 ? "трека" : "треков";
    }
}
