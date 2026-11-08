package org.familymusic.client;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.widget.SwitchCompat;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;

/** Settings widgets only; persistence, dialogs and service commands stay with the caller. */
final class SettingsViews {
    private final Context context;

    SettingsViews(Context context) {
        this.context = context;
    }

    void addSection(LinearLayout parent, String title) {
        TextView view = label(title, 11, Color.rgb(255, 77, 115));
        view.setTypeface(null, Typeface.BOLD);
        view.setPadding(dp(6), dp(16), 0, dp(7));
        parent.addView(view, new LinearLayout.LayoutParams(-1, dp(46)));
    }

    void addSetting(LinearLayout parent, String title, String subtitle, Runnable action) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(18), dp(7), dp(42), dp(7));
        row.setBackground(round(Color.rgb(25, 28, 35), 14));
        TextView primary = label(title, 15, Color.WHITE);
        TextView secondary = label(subtitle + "   ›", 12, Color.rgb(167, 171, 182));
        secondary.setSingleLine(true);
        row.addView(primary, new LinearLayout.LayoutParams(-1, 0, 1));
        row.addView(secondary, new LinearLayout.LayoutParams(-1, 0, 1));
        row.setOnClickListener(view -> action.run());
        parent.addView(row, rowParams(66));
    }

    void addToggle(LinearLayout parent, String title, String subtitle, boolean checked,
            Consumer<Boolean> action) {
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(18), dp(5), dp(10), dp(5));
        row.setBackground(round(Color.rgb(25, 28, 35), 14));
        LinearLayout text = new LinearLayout(context);
        text.setOrientation(LinearLayout.VERTICAL);
        text.addView(label(title, 15, Color.WHITE), new LinearLayout.LayoutParams(-1, 0, 1));
        text.addView(label(subtitle, 12, Color.rgb(167, 171, 182)), new LinearLayout.LayoutParams(-1, 0, 1));
        row.addView(text, new LinearLayout.LayoutParams(0, -1, 1));
        SwitchCompat toggle = new SwitchCompat(context);
        toggle.setChecked(checked);
        toggle.setButtonTintList(null);
        toggle.setOnCheckedChangeListener((button, value) -> action.accept(value));
        row.addView(toggle, new LinearLayout.LayoutParams(dp(58), dp(52)));
        row.setOnClickListener(view -> toggle.setChecked(!toggle.isChecked()));
        parent.addView(row, rowParams(66));
    }

    View choices(String[] choices, int selected, Function<String, Button> buttonFactory,
            IntConsumer select) {
        LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, dp(12), 0, 0);
        for (int i = 0; i < choices.length; i++) {
            final int index = i;
            Button row = buttonFactory.apply((i == selected ? "✓   " : "      ") + choices[i]);
            if (i == selected) {
                row.setTextColor(Color.rgb(255, 77, 115));
                row.setBackground(round(Color.rgb(72, 38, 54), 14));
            }
            row.setOnClickListener(view -> select.accept(index));
            list.addView(row, rowParams(60));
        }
        return list;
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

    private LinearLayout.LayoutParams rowParams(int heightDp) {
        LinearLayout.LayoutParams value = new LinearLayout.LayoutParams(-1, dp(heightDp));
        value.setMargins(0, 0, 0, dp(8));
        return value;
    }

    private int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
