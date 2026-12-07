package org.familymusic.client;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.function.BiConsumer;
import java.util.function.DoubleFunction;
import java.util.function.Function;
import org.json.JSONArray;
import org.json.JSONObject;

/** Playlist presentation only. The caller owns requests, dialogs and navigation. */
final class PlaylistChooserViews {
    private final Context context;
    private final Function<String, Button> smallButton;
    private final BiConsumer<String, ImageView> imageLoader;
    private final DoubleFunction<String> duration;

    PlaylistChooserViews(Context context, Function<String, Button> smallButton,
            BiConsumer<String, ImageView> imageLoader, DoubleFunction<String> duration) {
        this.context = context;
        this.smallButton = smallButton;
        this.imageLoader = imageLoader;
        this.duration = duration;
    }

    LinearLayout create(JSONArray items, Runnable close, Runnable create,
            BiConsumer<String, String> open, BiConsumer<String, String> manage) {
        LinearLayout screen = column();
        screen.setBackgroundColor(context.getColor(R.color.signal_background));
        screen.setPadding(dp(16), dp(8), dp(16), dp(18));
        LinearLayout top = new LinearLayout(context);
        top.setGravity(Gravity.CENTER_VERTICAL);
        Button back = smallButton.apply("‹"); back.setTextSize(28); back.setContentDescription("Назад");
        TextView heading = label("Плейлисты", 26, context.getColor(R.color.signal_text));
        heading.setTypeface(null, Typeface.BOLD); heading.setGravity(Gravity.CENTER_VERTICAL);
        Button add = smallButton.apply("＋"); add.setTextSize(23); add.setContentDescription("Создать плейлист");
        ScreenHeader.bind(top, back, heading, add);
        screen.addView(top);
        ScrollView scroll = new ScrollView(context);
        LinearLayout content = column();
        content.setPadding(0, dp(12), 0, dp(12)); scroll.addView(content);
        int count = items == null ? 0 : items.length();
        if (count == 0) {
            add.setVisibility(android.view.View.GONE);
            LinearLayout empty = column();
            empty.setGravity(Gravity.CENTER_HORIZONTAL);
            empty.setPadding(dp(18), dp(26), dp(18), dp(20));
            empty.setBackground(round(context.getColor(R.color.signal_surface), 14));
            ImageView artwork = cover();
            artwork.setImageResource(R.drawable.ic_nav_playlist);
            artwork.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            artwork.setPadding(dp(12), dp(12), dp(12), dp(12));
            artwork.setColorFilter(context.getColor(R.color.signal_accent));
            empty.addView(artwork, new LinearLayout.LayoutParams(dp(64), dp(64)));
            TextView title = label("Пока нет плейлистов", 21, context.getColor(R.color.signal_text));
            title.setTypeface(null, Typeface.BOLD); title.setGravity(Gravity.CENTER);
            title.setPadding(0, dp(12), 0, dp(6)); empty.addView(title);
            TextView hint = label("Соберите любимые треки в своей подборке.", 14, context.getColor(R.color.signal_muted));
            hint.setGravity(Gravity.CENTER); hint.setPadding(0, 0, 0, dp(16)); empty.addView(hint);
            Button first = smallButton.apply("Создать плейлист");
            first.setTextColor(context.getColor(R.color.signal_on_accent));
            first.setBackground(round(context.getColor(R.color.signal_accent), 14));
            first.setMinHeight(dp(48)); first.setOnClickListener(view -> create.run());
            empty.addView(first, new LinearLayout.LayoutParams(-1, -2));
            content.addView(empty, new LinearLayout.LayoutParams(-1, -2));
        }
        for (int index = 0; index < count; index++) {
            JSONObject item = items.optJSONObject(index);
            if (item == null) continue;
            final String id = item.optString("id"), title = item.optString("title");
            LinearLayout card = new LinearLayout(context);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(dp(10), dp(10), dp(8), dp(10));
            card.setMinimumHeight(dp(84));
            card.setFocusable(true);
            card.setBackground(new android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(context.getColor(R.color.signal_selected)),
                    round(context.getColor(R.color.signal_surface), 16), null));
            ImageView cover = cover();
            String coverId = item.isNull("cover_track_id") ? "" : item.optString("cover_track_id");
            if (!coverId.isEmpty()) imageLoader.accept("/api/v1/tracks/" + coverId + "/cover", cover);
            card.addView(cover, new LinearLayout.LayoutParams(dp(60), dp(60)));
            LinearLayout info = column(); info.setPadding(dp(12), 0, dp(6), 0);
            TextView name = label(title, 16, context.getColor(R.color.signal_text)); name.setTypeface(null, Typeface.BOLD);
            TextView meta = label(item.optInt("track_count") + " " + MusicText.trackWord(item.optInt("track_count")) + " · "
                    + duration.apply(item.optDouble("duration_seconds")), 12, context.getColor(R.color.signal_muted));
            name.setMaxLines(2); name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            info.addView(name, new LinearLayout.LayoutParams(-1, -2));
            meta.setMaxLines(2); meta.setEllipsize(android.text.TextUtils.TruncateAt.END);
            meta.setPadding(0, dp(5), 0, 0);
            info.addView(meta, new LinearLayout.LayoutParams(-1, -2));
            card.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
            Button more = smallButton.apply("⋮"); more.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 22); more.setPadding(0, 0, 0, 0); more.setIncludeFontPadding(false); more.setContentDescription("Действия с плейлистом «" + title + "»");
            card.addView(more, new LinearLayout.LayoutParams(dp(48), dp(48)));
            card.setOnClickListener(view -> open.accept(id, title));
            more.setOnClickListener(view -> manage.accept(id, title));
            LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(-1, -2);
            layout.setMargins(0, 0, 0, dp(9)); content.addView(card, layout);
        }
        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        back.setOnClickListener(view -> close.run());
        add.setOnClickListener(view -> create.run());
        return screen;
    }

    private ImageView cover() {
        ImageView artwork = new ImageView(context);
        artwork.setScaleType(ImageView.ScaleType.CENTER_CROP);
        artwork.setImageResource(R.drawable.ic_music_note);
        artwork.setBackground(round(context.getColor(R.color.signal_raised), 10));
        artwork.setClipToOutline(true);
        artwork.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return artwork;
    }

    private LinearLayout column() {
        LinearLayout view = new LinearLayout(context); view.setOrientation(LinearLayout.VERTICAL); return view;
    }

    private TextView label(String text, int sp, int color) {
        TextView view = new TextView(context); view.setText(text); view.setTextSize(sp);
        view.setTextColor(color); view.setGravity(Gravity.CENTER_VERTICAL); return view;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable value = new GradientDrawable(); value.setColor(color);
        value.setCornerRadius(dp(radius)); return value;
    }

    private int dp(int value) { return Math.round(value * context.getResources().getDisplayMetrics().density); }
}
