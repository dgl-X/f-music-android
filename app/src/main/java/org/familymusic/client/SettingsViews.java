package org.familymusic.client;

import android.content.Context;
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
        TextView view = label(title, 12, context.getColor(R.color.signal_muted));
        view.setTypeface(null, Typeface.BOLD);
        view.setPadding(dp(4), dp(24), dp(4), dp(10));
        androidx.core.view.ViewCompat.setAccessibilityHeading(view, true);
        parent.addView(view, new LinearLayout.LayoutParams(-1, -2));
    }

    void addSetting(LinearLayout parent, String title, String subtitle, Runnable action) {
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(14), dp(12), dp(14));
        row.setMinimumHeight(dp(78));
        row.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(context.getColor(R.color.signal_selected)),
                round(context.getColor(R.color.signal_surface), 16), null));
        LinearLayout text = new LinearLayout(context);
        text.setOrientation(LinearLayout.VERTICAL);
        TextView primary = label(title, 16, context.getColor(R.color.signal_text));
        primary.setTypeface(null, Typeface.BOLD);
        TextView secondary = label(subtitle, 13, context.getColor(R.color.signal_muted));
        secondary.setLineSpacing(dp(2), 1f);
        secondary.setPadding(0, dp(5), 0, 0);
        text.addView(primary, new LinearLayout.LayoutParams(-1, -2));
        text.addView(secondary, new LinearLayout.LayoutParams(-1, -2));
        row.addView(text, new LinearLayout.LayoutParams(0, -2, 1));
        TextView arrow = label("›", 24, context.getColor(R.color.signal_muted));
        arrow.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 24);
        arrow.setGravity(Gravity.CENTER);
        arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(arrow, new LinearLayout.LayoutParams(dp(32), dp(48)));
        row.setFocusable(true);
        row.setOnClickListener(view -> action.run());
        parent.addView(row, rowParams(-2));
    }

    void addToggle(LinearLayout parent, String title, String subtitle, boolean checked,
            Consumer<Boolean> action) {
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(14), dp(10), dp(14));
        row.setMinimumHeight(dp(78));
        row.setBackground(round(context.getColor(R.color.signal_surface), 14));
        LinearLayout text = new LinearLayout(context);
        text.setOrientation(LinearLayout.VERTICAL);
        text.addView(label(title, 15, context.getColor(R.color.signal_text)), new LinearLayout.LayoutParams(-1, -2));
        TextView detail = label(subtitle, 13, context.getColor(R.color.signal_muted));
        detail.setPadding(0, dp(5), dp(8), 0);
        detail.setLineSpacing(dp(2), 1f);
        text.addView(detail, new LinearLayout.LayoutParams(-1, -2));
        row.addView(text, new LinearLayout.LayoutParams(0, -2, 1));
        SwitchCompat toggle = new SwitchCompat(context);
        toggle.setContentDescription(title + ". " + subtitle);
        toggle.setChecked(checked);
        toggle.setButtonTintList(null);
        toggle.setOnCheckedChangeListener((button, value) -> action.accept(value));
        row.addView(toggle, new LinearLayout.LayoutParams(dp(58), dp(52)));
        row.setOnClickListener(view -> toggle.setChecked(!toggle.isChecked()));
        parent.addView(row, rowParams(-2));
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
                row.setTextColor(context.getColor(R.color.signal_accent));
                row.setBackground(round(context.getColor(R.color.signal_selected), 14));
            }
            row.setMinimumHeight(dp(60));
            row.setMinHeight(dp(60));
            row.setPadding(dp(18), dp(14), dp(18), dp(14));
            row.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            row.setSingleLine(false);
            row.setSelected(i == selected);
            row.setContentDescription(choices[i] + (i == selected ? ", выбрано" : ""));
            row.setOnClickListener(view -> select.accept(index));
            list.addView(row, rowParams(-2));
        }
        android.widget.ScrollView scroll = new android.widget.ScrollView(context);
        scroll.addView(list);
        return scroll;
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
        LinearLayout.LayoutParams value = new LinearLayout.LayoutParams(-1, heightDp < 0 ? heightDp : dp(heightDp));
        value.setMargins(0, 0, 0, dp(8));
        return value;
    }

    private int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
