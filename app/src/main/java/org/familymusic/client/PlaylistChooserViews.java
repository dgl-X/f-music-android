package org.familymusic.client;

import android.content.Context;
import android.graphics.Color;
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
        screen.setBackgroundColor(Color.rgb(14, 16, 20));
        screen.setPadding(dp(16), dp(8), dp(16), dp(18));
        LinearLayout top = new LinearLayout(context);
        top.setGravity(Gravity.CENTER_VERTICAL);
        Button back = smallButton.apply("‹"); back.setTextSize(28);
        TextView heading = label("Плейлисты", 22, Color.WHITE);
        heading.setTypeface(null, Typeface.BOLD); heading.setGravity(Gravity.CENTER);
        Button add = smallButton.apply("＋"); add.setTextSize(23);
        top.addView(back, new LinearLayout.LayoutParams(dp(52), dp(52)));
        top.addView(heading, new LinearLayout.LayoutParams(0, dp(52), 1));
        top.addView(add, new LinearLayout.LayoutParams(dp(52), dp(52)));
        screen.addView(top);
        ScrollView scroll = new ScrollView(context);
        LinearLayout content = column();
        content.setPadding(0, dp(12), 0, dp(12)); scroll.addView(content);
        int count = items == null ? 0 : items.length();
        if (count == 0) {
            TextView empty = label("Здесь появятся ваши плейлисты\nНажмите ＋, чтобы создать первый", 16, Color.rgb(167, 171, 182));
            empty.setGravity(Gravity.CENTER);
            content.addView(empty, new LinearLayout.LayoutParams(-1, dp(180)));
        }
        for (int index = 0; index < count; index++) {
            JSONObject item = items.optJSONObject(index);
            if (item == null) continue;
            final String id = item.optString("id"), title = item.optString("title");
            LinearLayout card = new LinearLayout(context);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(dp(8), dp(8), dp(8), dp(8));
            card.setBackground(round(Color.rgb(25, 28, 35), 15));
            ImageView cover = new ImageView(context);
            cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
            cover.setImageResource(R.drawable.ic_music_note);
            cover.setBackground(round(Color.rgb(38, 42, 52), 10)); cover.setClipToOutline(true);
            String coverId = item.optString("cover_track_id");
            if (!coverId.isEmpty()) imageLoader.accept("/api/v1/tracks/" + coverId + "/cover", cover);
            card.addView(cover, new LinearLayout.LayoutParams(dp(58), dp(58)));
            LinearLayout info = column(); info.setPadding(dp(12), 0, dp(6), 0);
            TextView name = label(title, 16, Color.WHITE); name.setTypeface(null, Typeface.BOLD);
            TextView meta = label(item.optInt("track_count") + " треков · "
                    + duration.apply(item.optDouble("duration_seconds")), 12, Color.rgb(167, 171, 182));
            info.addView(name, new LinearLayout.LayoutParams(-1, 0, 1));
            info.addView(meta, new LinearLayout.LayoutParams(-1, 0, 1));
            card.addView(info, new LinearLayout.LayoutParams(0, dp(58), 1));
            Button more = smallButton.apply("⋮"); more.setTextSize(22);
            card.addView(more, new LinearLayout.LayoutParams(dp(46), dp(50)));
            card.setOnClickListener(view -> open.accept(id, title));
            more.setOnClickListener(view -> manage.accept(id, title));
            LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(-1, dp(74));
            layout.setMargins(0, 0, 0, dp(9)); content.addView(card, layout);
        }
        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        back.setOnClickListener(view -> close.run());
        add.setOnClickListener(view -> create.run());
        return screen;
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
