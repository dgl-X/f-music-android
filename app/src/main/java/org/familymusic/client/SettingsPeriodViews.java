package org.familymusic.client;

import android.content.Context;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import java.util.function.Consumer;
import java.util.function.Function;

/** Spaced, height-adaptive period controls for personal and administrative statistics. */
final class SettingsPeriodViews {
    private SettingsPeriodViews() {}

    static LinearLayout create(Context context, String[] labels, String[] values, String selected,
            Function<String, Button> buttons, Consumer<String> select) {
        float density = context.getResources().getDisplayMetrics().density;
        int gap = Math.round(8 * density);
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, gap / 2, 0, gap);
        for (int i = 0; i < values.length; i++) {
            String value = values[i];
            Button button = buttons.apply(labels[i]);
            button.setMinWidth(0);
            button.setMinimumWidth(0);
            button.setMinHeight(Math.round(52 * density));
            button.setTextSize(14);
            button.setSingleLine(false);
            button.setPadding(gap, gap, gap, gap);
            button.setTextColor(selected.equals(value) ? context.getColor(R.color.signal_accent) : context.getColor(R.color.signal_text));
            button.setSelected(selected.equals(value));
            android.graphics.drawable.GradientDrawable surface = new android.graphics.drawable.GradientDrawable();
            surface.setColor(context.getColor(selected.equals(value) ? R.color.signal_selected : R.color.signal_surface));
            surface.setCornerRadius(14 * density);
            button.setBackground(surface);
            button.setContentDescription(labels[i] + (selected.equals(value) ? ", выбранный период" : ""));
            button.setOnClickListener(view -> select.accept(value));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1);
            if (i > 0) params.setMarginStart(gap);
            row.addView(button, params);
        }
        return row;
    }
}
