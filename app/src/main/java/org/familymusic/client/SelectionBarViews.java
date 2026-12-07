package org.familymusic.client;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.function.Function;

/** Presentation and callbacks only; selection and mutations belong to the caller. */
final class SelectionBarViews {
    final LinearLayout screen;
    final TextView title;

    SelectionBarViews(Context context, Function<String, Button> buttons, Runnable playlist,
            Runnable download, Runnable delete, Runnable cancel) {
        screen = new LinearLayout(context); screen.setGravity(Gravity.CENTER_VERTICAL);
        screen.setPadding(dp(context, 10), dp(context, 5), dp(context, 8), dp(context, 5));
        GradientDrawable background = new GradientDrawable();
        background.setColor(context.getColor(R.color.signal_surface)); background.setCornerRadius(dp(context, 14));
        screen.setBackground(background);
        title = new TextView(context); title.setText("Выбрано: 0"); title.setTextSize(14);
        title.setTextColor(context.getColor(R.color.signal_text)); title.setGravity(Gravity.CENTER_VERTICAL);
        title.setTypeface(null, Typeface.BOLD);
        screen.addView(title, new LinearLayout.LayoutParams(0, dp(context, 46), 1));
        add(context, buttons, "☷", "Добавить в плейлист", playlist, false);
        add(context, buttons, "⇩", "Скачать", download, false);
        add(context, buttons, "⌫", "Удалить", delete, true);
        add(context, buttons, "✕", "Отменить выбор", cancel, false);
        screen.setVisibility(View.GONE);
    }

    private void add(Context context, Function<String, Button> buttons, String text,
            String description, Runnable action, boolean destructive) {
        Button button = buttons.apply(text); button.setContentDescription(description);
        if (destructive) button.setTextColor(context.getColor(R.color.signal_danger));
        button.setOnClickListener(view -> action.run());
        screen.addView(button, new LinearLayout.LayoutParams(dp(context, 45), dp(context, 46)));
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
