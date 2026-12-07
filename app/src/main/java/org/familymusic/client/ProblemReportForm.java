package org.familymusic.client;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Report form presentation and validation; the caller builds and sends the report. */
final class ProblemReportForm {
    final LinearLayout content;
    final EditText description;
    private final Context context;

    ProblemReportForm(Context context) {
        this.context = context;
        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(22), dp(18), dp(22), dp(8));
        TextView note = label("Опишите, что произошло и что вы нажимали перед ошибкой. Вместе с описанием отправятся состояние плеера и последние 120 технических событий.", 14, context.getColor(R.color.signal_muted));
        note.setPadding(0, 0, 0, dp(14));
        content.addView(note);
        description = new EditText(context);
        description.setContentDescription("Описание проблемы");
        description.setHint("Например: быстро переключил пять песен, на шестой пропала перемотка…");
        description.setTextColor(context.getColor(R.color.signal_text));
        description.setHintTextColor(context.getColor(R.color.signal_muted));
        description.setGravity(Gravity.TOP);
        description.setMinLines(5);
        description.setMaxLines(9);
        description.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        description.setBackground(round(context.getColor(R.color.signal_surface), 12));
        description.setPadding(dp(14), dp(12), dp(14), dp(12));
        content.addView(description, new LinearLayout.LayoutParams(-1, -2));

    }

    String validatedDescription() {
        String text = description.getText().toString().trim();
        if (text.isEmpty()) {
            description.setError("Добавьте описание");
            return null;
        }
        return text;
    }

    void showError(String message) {
        description.setError(message);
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
}
