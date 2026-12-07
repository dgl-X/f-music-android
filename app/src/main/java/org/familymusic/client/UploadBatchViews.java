package org.familymusic.client;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.List;
import java.util.function.Function;

/** Upload batch presentation and paging; service commands and confirmation belong to the caller. */
final class UploadBatchViews {
    interface Actions {
        void pauseOrResume(boolean stopped);
        void cancelAll();
        void remove(Uri uri);
    }

    private final Context context;
    private final Function<String, Button> buttons, menuRows;
    private final Function<String, TextView> notes;

    UploadBatchViews(Context context, Function<String, Button> buttons,
            Function<String, Button> menuRows, Function<String, TextView> notes) {
        this.context = context; this.buttons = buttons; this.menuRows = menuRows; this.notes = notes;
    }

    void append(LinearLayout content, SharedPreferences state, int[] page, Runnable render, Actions actions) {
        List<Uri> batch = UploadBatch.read(state);
        String status = state.getString("status", "");
        content.addView(notes.apply(state.getString("error", "").isEmpty()
                ? state.getString("last_message", "Нет активной загрузки") : state.getString("error", "")));
        if (batch.isEmpty()) return;
        content.addView(notes.apply(UploadBatch.summary(state) + " · " + UploadBatch.progress(state) + "%"));
        android.widget.ProgressBar progress = new android.widget.ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100); progress.setProgress(UploadBatch.progress(state));
        content.addView(progress, margin(-1, dp(10), 8, 8, 8, 8));
        boolean stopped = status.equals("paused") || status.equals("failed");
        Button action = menuRows.apply(stopped ? "Продолжить загрузку" : "Приостановить загрузку");
        action.setOnClickListener(view -> actions.pauseOrResume(stopped));
        content.addView(action);
        Button clear = menuRows.apply("Отменить всю очередь");
        clear.setOnClickListener(view -> actions.cancelAll());
        content.addView(clear);
        int pages = (batch.size() + 19) / 20; page[0] = Math.max(0, Math.min(page[0], pages - 1));
        for (int i = page[0] * 20; i < Math.min(batch.size(), (page[0] + 1) * 20); i++) {
            Uri uri = batch.get(i);
            boolean active = uri.toString().equals(state.getString("uri", ""));
            String name = active ? state.getString("name", "Файл " + (i + 1)) : uri.getLastPathSegment();
            if (name == null || name.isEmpty()) name = "Файл " + (i + 1);
            LinearLayout row = new LinearLayout(context); row.setGravity(Gravity.CENTER_VERTICAL);
            TextView title = label((active ? "Текущий · " : "") + name, 14, context.getColor(R.color.signal_text));
            title.setMaxLines(2); title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            Button remove = buttons.apply(active && status.equals("failed") ? "Пропустить" : "Отменить");
            remove.setOnClickListener(view -> actions.remove(uri));
            title.setMinHeight(dp(64));
            row.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
            remove.setMinHeight(dp(48)); row.addView(remove, new LinearLayout.LayoutParams(dp(116), -2)); content.addView(row);
        }
        if (pages > 1) {
            LinearLayout navigation = new LinearLayout(context);
            Button previous = buttons.apply("‹"); previous.setEnabled(page[0] > 0);
            Button next = buttons.apply("›"); next.setEnabled(page[0] + 1 < pages);
            previous.setOnClickListener(v -> { page[0]--; render.run(); });
            next.setOnClickListener(v -> { page[0]++; render.run(); });
            navigation.addView(previous); navigation.addView(label(" " + (page[0] + 1) + " / " + pages + " ", 14, context.getColor(R.color.signal_text))); navigation.addView(next);
            content.addView(navigation);
        }
    }

    private TextView label(String text, int sp, int color) { TextView view = new TextView(context); view.setText(text); view.setTextSize(sp); view.setTextColor(color); view.setGravity(Gravity.CENTER_VERTICAL); return view; }
    private int dp(int value) { return Math.round(value * context.getResources().getDisplayMetrics().density); }
    private LinearLayout.LayoutParams margin(int width, int height, int left, int top, int right, int bottom) { return margin(width, height, left, top, right, bottom, 0); }
    private LinearLayout.LayoutParams margin(int width, int height, int left, int top, int right, int bottom, float weight) { LinearLayout.LayoutParams value = new LinearLayout.LayoutParams(width, height, weight); value.setMargins(dp(left), dp(top), dp(right), dp(bottom)); return value; }
}
