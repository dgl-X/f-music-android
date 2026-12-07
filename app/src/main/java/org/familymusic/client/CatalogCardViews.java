package org.familymusic.client;

import android.content.Context;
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
    private final Context context;
    private final BiConsumer<String, ImageView> loadImage;

    CatalogCardViews(Context context, BiConsumer<String, ImageView> loadImage) {
        this.context = context; this.loadImage = loadImage;
    }

    View album(JSONObject item, Runnable open) {
        LinearLayout row = row(14);
        row.setPadding(dp(10), dp(10), dp(14), dp(10));
        ImageView cover = artwork(item, 11, false);
        LinearLayout text = column();
        text.addView(name(item.optString("name"), 16));
        int count = item.optInt("track_count"), year = item.optInt("year");
        TextView meta = label(item.optString("artist") + " · " + count + " " + trackWord(count)
                + (year > 0 ? " · " + year : ""), 12, context.getColor(R.color.signal_muted));
        meta.setMaxLines(2); meta.setEllipsize(TextUtils.TruncateAt.END);
        meta.setPadding(0, dp(4), 0, 0); text.addView(meta);
        row.addView(cover, size(56, 56));
        LinearLayout.LayoutParams words = new LinearLayout.LayoutParams(0, -2, 1);
        words.setMargins(dp(13), 0, 0, 0); row.addView(text, words);
        row.setOnClickListener(view -> open.run()); return row;
    }

    View artist(JSONObject item, Runnable open) {
        LinearLayout row = row(14);
        row.setPadding(dp(10), dp(10), dp(14), dp(10));
        ImageView image = artwork(item, 0, true);
        LinearLayout text = column(); text.addView(name(item.optString("name"), 16));
        int count = item.optInt("track_count"), featured = item.optInt("featured_count");
        text.addView(label(count + " " + trackWord(count) + (featured > 0 ? " · " + featured + " feat." : ""), 12, context.getColor(R.color.signal_muted)));
        row.addView(image, size(56, 56));
        LinearLayout.LayoutParams words = new LinearLayout.LayoutParams(0, -2, 1);
        words.setMargins(dp(13), 0, 0, 0); row.addView(text, words);
        row.setOnClickListener(view -> open.run()); return row;
    }

    View artistAlbum(JSONObject item, Runnable open) {
        LinearLayout card = column();
        card.setPadding(dp(5), dp(5), dp(5), dp(8)); card.setBackground(round(context.getColor(R.color.signal_surface), 15));
        int total = item.optInt("track_count"), credited = item.optInt("credited_track_count"), year = item.optInt("year");
        String detail = (year > 0 ? year + " · " : "") + total + " " + trackWord(total)
                + (item.optString("artist_role").equals("featured") && credited > 0 && credited < total
                ? " · " + credited + " с участием" : "");
        TextView meta = label(detail, 12, context.getColor(R.color.signal_muted)); meta.setMaxLines(2);
        card.addView(artwork(item, 12, false), size(126, 126));
        TextView title = name(item.optString("name"), 14);
        title.setMaxLines(2);
        card.addView(title, margin(126, -2, 2, 7, 2, 0));
        card.addView(meta, margin(126, -2, 2, 4, 2, 0));
        card.setFocusable(true);
        card.setContentDescription("Открыть альбом «" + item.optString("name") + "»");
        card.setOnClickListener(view -> open.run()); return card;
    }

    void artistAlbumSection(LinearLayout target, JSONArray items, String role, String title, Consumer<JSONObject> open) {
        LinearLayout cards = new LinearLayout(context);
        for (int i = 0; items != null && i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item == null || !role.equals(item.optString("artist_role", "primary"))) continue;
            cards.addView(artistAlbum(item, () -> open.accept(item)), margin(136, -2, 0, 0, 10, 0));
        }
        if (cards.getChildCount() == 0) return;
        TextView heading = label(title, 18, context.getColor(R.color.signal_text));
        heading.setTypeface(null, Typeface.BOLD);
        heading.setPadding(dp(4), dp(14), 0, dp(8)); target.addView(heading);
        HorizontalScrollView scroll = new HorizontalScrollView(context);
        scroll.setHorizontalScrollBarEnabled(false); scroll.addView(cards);
        target.addView(scroll, new LinearLayout.LayoutParams(-1, -2));
    }

    View compact(JSONObject item, boolean album, Runnable open) {
        LinearLayout row = row(13);
        LinearLayout text = column();
        TextView title = name(item.optString("name"), 16);
        int year = item.optInt("year");
        text.addView(title);
        text.addView(label((album ? item.optString("artist") + " · " : "") + item.optInt("track_count")
                + " " + trackWord(item.optInt("track_count")) + (year > 0 ? " · " + year : ""), 12, context.getColor(R.color.signal_muted)));
        row.addView(artwork(item, 11, !album), size(58, 58));
        LinearLayout.LayoutParams words = new LinearLayout.LayoutParams(0, -2, 1);
        words.setMargins(dp(12), 0, 0, 0); row.addView(text, words);
        row.setOnClickListener(view -> open.run()); return row;
    }

    private ImageView artwork(JSONObject item, int radius, boolean circular) {
        ImageView image = new ImageView(context);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP); image.setImageResource(R.drawable.ic_music_note);
        GradientDrawable background = round(context.getColor(R.color.signal_raised), radius);
        if (circular) background.setShape(GradientDrawable.OVAL);
        image.setBackground(background); image.setClipToOutline(true);
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        String url = item.isNull("image_url") ? "" : item.optString("image_url");
        String coverId = item.isNull("cover_track_id") ? "" : item.optString("cover_track_id");
        if (!url.isEmpty()) loadImage.accept(url, image);
        else if (!coverId.isEmpty()) loadImage.accept("/api/v1/tracks/" + coverId + "/cover", image);
        return image;
    }

    private LinearLayout row(int radius) {
        LinearLayout row = new LinearLayout(context); row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(80));
        row.setFocusable(true);
        row.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(context.getColor(R.color.signal_selected)),
                round(context.getColor(R.color.signal_surface), radius), null)); return row;
    }

    private LinearLayout column() {
        LinearLayout column = new LinearLayout(context); column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    private TextView name(String value, int size) {
        TextView name = label(value, size, context.getColor(R.color.signal_text)); name.setTypeface(null, Typeface.BOLD);
        name.setMaxLines(2); name.setEllipsize(TextUtils.TruncateAt.END); return name;
    }

    private TextView label(String value, int size, int color) {
        TextView view = new TextView(context); view.setText(value); view.setTextSize(size); view.setTextColor(color); return view;
    }

    private int dp(int value) { return Math.round(value * context.getResources().getDisplayMetrics().density); }
    private LinearLayout.LayoutParams size(int width, int height) { return new LinearLayout.LayoutParams(width < 0 ? width : dp(width), height < 0 ? height : dp(height)); }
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
