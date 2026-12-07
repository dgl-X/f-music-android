package org.familymusic.client;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Shared section header; callers retain navigation and action listeners. */
final class ScreenHeader {
    private ScreenHeader() {}

    static void bind(LinearLayout row, Button back, TextView title, View action) {
        Context context = row.getContext();
        float density = context.getResources().getDisplayMetrics().density;
        int target = Math.round(48 * density), gap = Math.round(12 * density);
        row.removeAllViews();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Math.round(60 * density));
        back.setText("‹");
        back.setContentDescription("Назад");
        back.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 28);
        back.setIncludeFontPadding(false);
        back.setPadding(0, 0, 0, 0);
        back.setMinWidth(0);
        back.setMinimumWidth(0);
        back.setTextColor(context.getColor(R.color.signal_text));
        android.graphics.drawable.GradientDrawable shape = new android.graphics.drawable.GradientDrawable();
        shape.setColor(Color.TRANSPARENT);
        shape.setCornerRadius(target / 2f);
        back.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(context.getColor(R.color.signal_selected)), shape, null));
        LinearLayout.LayoutParams backParams = new LinearLayout.LayoutParams(target, target);
        backParams.setMarginEnd(gap);
        row.addView(back, backParams);
        title.setTextSize(context.getResources().getConfiguration().screenWidthDp < 360
                && context.getResources().getConfiguration().fontScale > 1.25f ? 20 : 24);
        title.setTypeface(null, Typeface.BOLD);
        title.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        title.setSingleLine(false);
        title.setEllipsize(null);
        row.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        if (action != null) {
            if (action instanceof Button button && button.getText().length() <= 2) {
                button.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 24);
                button.setIncludeFontPadding(false);
                button.setPadding(0, 0, 0, 0);
            }
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, target);
            action.setMinimumWidth(target);
            params.setMarginStart(Math.round(8 * density));
            row.addView(action, params);
        }
    }
}
