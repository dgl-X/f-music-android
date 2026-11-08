package org.familymusic.client;

import android.content.Context;
import android.graphics.Color;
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
        for (int i = 0; i < values.length; i++) {
            String value = values[i];
            Button button = buttons.apply(labels[i]);
            button.setMinWidth(0);
            button.setMinimumWidth(0);
            button.setMinHeight(Math.round(52 * density));
            button.setTextSize(14);
            button.setSingleLine(false);
            button.setPadding(gap, gap, gap, gap);
            button.setTextColor(selected.equals(value) ? Color.rgb(255,77,115) : Color.WHITE);
            button.setOnClickListener(view -> select.accept(value));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1);
            if (i > 0) params.setMarginStart(gap);
            row.addView(button, params);
        }
        return row;
    }
}
