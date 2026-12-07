package org.familymusic.client;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.ScrollView;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import org.json.JSONArray;
import org.json.JSONObject;

/** Download rows only. Store mutations, refresh timers and services stay with the caller. */
final class DownloadManagerViews {
    private final Context context;
    private final Function<String, Button> buttons;

    DownloadManagerViews(Context context, Function<String, Button> buttons) {
        this.context = context;
        this.buttons = buttons;
    }

    static final class Page {
        final LinearLayout screen, content;
        final Button close;
        Page(LinearLayout screen, LinearLayout content, Button close) {
            this.screen = screen; this.content = content; this.close = close;
        }
    }

    Page shell() {
        LinearLayout screen = column();
        screen.setPadding(dp(16), dp(8), dp(16), dp(18));
        LinearLayout top = new LinearLayout(context);
        top.setGravity(Gravity.CENTER_VERTICAL);
        Button close = buttons.apply("‹");
        close.setTextSize(28);
        TextView heading = label("Загрузки и офлайн", 21, context.getColor(R.color.signal_text));
        heading.setTypeface(null, android.graphics.Typeface.BOLD);
        heading.setGravity(Gravity.CENTER);
        ScreenHeader.bind(top, close, heading, null);

        screen.addView(top);
        ScrollView scroll = new ScrollView(context);
        LinearLayout content = column();
        content.setPadding(0, dp(8), 0, dp(12));
        scroll.addView(content);
        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        return new Page(screen, content, close);
    }

    void summaries(LinearLayout content, JSONArray history, SharedPreferences likes) {
        content.addView(sectionTitle("ПОСЛЕДНИЕ ЗАГРУЗКИ НА СЕРВЕР"));
        if (history.length() == 0) content.addView(note("История пока пуста"));
        for (int i = 0; i < Math.min(10, history.length()); i++) {
            JSONObject item = history.optJSONObject(i);
            if (item != null) content.addView(note(UploadHistoryPresentation.row(item, false)));
        }
        content.addView(sectionTitle("ВСЁ ИЗ «МНЕ НРАВИТСЯ»"));
        String message = likes.getString("message", "Массовое скачивание ещё не запускалось");
        int progress = likes.getInt("progress", 0);
        content.addView(note(likes.getString("status", "").equals("active") ? message + " · " + progress + "%" : message));
    }

    TextView sectionTitle(String text) {
        TextView view = label(text, 12, context.getColor(R.color.signal_muted));
        view.setPadding(dp(4), dp(14), 0, dp(8));
        return view;
    }

    TextView note(String text) {
        TextView view = label(text, 14, context.getColor(R.color.signal_muted));
        view.setPadding(dp(14), dp(14), dp(14), dp(14));
        GradientDrawable background = new GradientDrawable();
        background.setColor(context.getColor(R.color.signal_surface));
        background.setCornerRadius(dp(12));
        view.setBackground(background);
        return view;
    }

    private LinearLayout column() {
        LinearLayout view = new LinearLayout(context);
        view.setOrientation(LinearLayout.VERTICAL);
        view.setBackgroundColor(context.getColor(R.color.signal_background));
        return view;
    }

    void tasks(LinearLayout content, JSONArray tasks, BiConsumer<Track, Boolean> action) {
        for (int i = 0; i < tasks.length(); i++) {
            JSONObject task = tasks.optJSONObject(i);
            if (task == null) continue;
            JSONObject json = task.optJSONObject("track");
            if (json == null) continue;
            Track track = new Track(json);
            String state = task.optString("status"), error = task.optString("error");
            boolean downloading = state.equals("downloading");
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(dp(14), dp(11), dp(14), dp(11));
            GradientDrawable background = new GradientDrawable();
            background.setColor(context.getColor(R.color.signal_surface));
            background.setCornerRadius(dp(12));
            row.setBackground(background);
            row.addView(label(track.artist + " — " + track.title, 14, context.getColor(R.color.signal_text)));
            String message = downloading ? "Скачано " + task.optInt("progress") + "%"
                    : state.equals("paused") ? "Приостановлено" : error.isEmpty() ? state : error;
            row.addView(label(message, 12, context.getColor(R.color.signal_muted)));
            Button button = buttons.apply(downloading ? "Пауза" : "Повторить");
            button.setOnClickListener(view -> action.accept(track, downloading));
            button.setMinHeight(dp(48));
            row.addView(button, margin(-1, -2, 7, 0));
            content.addView(row, margin(-1, -2, 0, 8));
        }
    }

    void saved(LinearLayout content, List<Track> saved, Consumer<Track> remove) {
        for (Track track : saved) {
            LinearLayout row = new LinearLayout(context);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView name = label(track.artist + " — " + track.title, 14, context.getColor(R.color.signal_text));
            name.setMaxLines(2);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            Button button = buttons.apply("Убрать");
            button.setContentDescription("Убрать с устройства: " + track.artist + " — " + track.title);
            button.setMinHeight(dp(48));
            button.setOnClickListener(view -> remove.accept(track));
            name.setMinHeight(dp(56));
            row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
            row.addView(button, new LinearLayout.LayoutParams(dp(92), -2));
            content.addView(row);
        }
    }

    private TextView label(String text, int sp, int color) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(sp);
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    private int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private LinearLayout.LayoutParams margin(int width, int height, int top, int bottom) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(width, height);
        params.setMargins(0, dp(top), 0, dp(bottom));
        return params;
    }
}
