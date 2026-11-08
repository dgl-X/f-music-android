package org.familymusic.client;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.function.Consumer;
import java.util.function.Function;
import org.json.JSONArray;
import org.json.JSONObject;

/** Session cards only. Confirmation, revocation and authentication stay with the caller. */
final class SessionViews {
    private final Context context;
    private final Function<String, Button> smallButton, menuRow;

    SessionViews(Context context, Function<String, Button> smallButton, Function<String, Button> menuRow) {
        this.context = context;
        this.smallButton = smallButton;
        this.menuRow = menuRow;
    }

    void bind(LinearLayout content, JSONObject json, Consumer<JSONObject> revokeSession, Runnable revokeOthers) {
        content.removeAllViews();
        JSONArray items = json.optJSONArray("items");
        int count = items == null ? 0 : items.length();
        TextView note = label(count + " " + sessionCountWord(count) + ". IP показывается только владельцу аккаунта.", 13, Color.rgb(167, 171, 182));
        note.setPadding(dp(4), 0, dp(4), dp(14));
        content.addView(note);
        for (int i = 0; i < count; i++) {
            JSONObject item = items.optJSONObject(i);
            if (item == null) continue;
            boolean current = item.optBoolean("current");
            LinearLayout card = new LinearLayout(context);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(16), dp(13), dp(12), dp(12));
            card.setBackground(round(current ? Color.rgb(48, 35, 45) : Color.rgb(25, 28, 35), 14));
            TextView name = label((current ? "●  " : "") + item.optString("device_name", "Неизвестное устройство"), 16, Color.WHITE);
            name.setTypeface(null, android.graphics.Typeface.BOLD);
            card.addView(name, new LinearLayout.LayoutParams(-1, dp(28)));
            card.addView(label(item.optString("client_name", "Клиент") + (current ? " · это устройство" : ""), 12, current ? Color.rgb(255, 125, 153) : Color.rgb(177, 181, 191)), new LinearLayout.LayoutParams(-1, dp(24)));
            card.addView(label("Активность: " + formatServerTime(item.optString("last_seen_at")), 12, Color.rgb(150, 154, 166)), new LinearLayout.LayoutParams(-1, dp(22)));
            String ip = item.optString("ip_address");
            if (!ip.isEmpty()) {
                card.addView(label("IP: " + ip, 12, Color.rgb(150, 154, 166)), new LinearLayout.LayoutParams(-1, dp(22)));
            }
            Button revoke = smallButton.apply(current ? "Выйти на этом устройстве" : "Завершить сессию");
            revoke.setTextColor(Color.rgb(255, 112, 132));

            revoke.setOnClickListener(view -> revokeSession.accept(item));
            card.addView(revoke, margin(-1, dp(46), 0, 8, 0, 0));
            content.addView(card, margin(-1, -2, 0, 0, 0, 10));
        }
        if (count > 1) {
            Button others = menuRow.apply("Завершить все остальные сессии");
            others.setTextColor(Color.rgb(255, 112, 132));
            others.setOnClickListener(view -> revokeOthers.run());
            content.addView(others, margin(-1, dp(58), 0, 10, 0, 0));
        }
    }

    private String sessionCountWord(int count) {
        int mod100 = count % 100, mod10 = count % 10;
        if (mod100 >= 11 && mod100 <= 14) return "активных входов";
        if (mod10 == 1) return "активный вход";
        if (mod10 >= 2 && mod10 <= 4) return "активных входа";
        return "активных входов";
    }

    private String formatServerTime(String value) {
        if (value == null || value.isEmpty()) return "неизвестно";
        String text = value.replace('T', ' ');
        return text.length() >= 16 ? text.substring(0, 16) : text;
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

    private LinearLayout.LayoutParams margin(int width, int height, int left, int top, int right, int bottom) {
        LinearLayout.LayoutParams value = new LinearLayout.LayoutParams(width, height);
        value.setMargins(dp(left), dp(top), dp(right), dp(bottom));
        return value;
    }
}
