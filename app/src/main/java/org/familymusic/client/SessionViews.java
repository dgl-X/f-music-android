package org.familymusic.client;

import android.content.Context;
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
        TextView note = label(count + " " + sessionCountWord(count) + ". IP показывается только владельцу аккаунта." + (count == 0 ? "\nЗдесь появятся устройства, на которых выполнен вход." : ""), 13, context.getColor(R.color.signal_muted));
        note.setPadding(dp(4), 0, dp(4), dp(14));
        content.addView(note);
        for (int i = 0; i < count; i++) {
            JSONObject item = items.optJSONObject(i);
            if (item == null) continue;
            boolean current = item.optBoolean("current");
            LinearLayout card = new LinearLayout(context);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(18), dp(16), dp(18), dp(16));
            card.setBackground(round(current ? context.getColor(R.color.signal_selected) : context.getColor(R.color.signal_surface), 14));
            String deviceName = item.optString("device_name", "").trim();
            if (deviceName.isEmpty()) deviceName = "Неизвестное устройство";
            TextView name = label((current ? "●  " : "") + deviceName, 16, context.getColor(R.color.signal_text));
            name.setTypeface(null, android.graphics.Typeface.BOLD);
            card.addView(name, new LinearLayout.LayoutParams(-1, -2));
            card.addView(label(item.optString("client_name", "Клиент") + (current ? " · это устройство" : ""), 12, context.getColor(R.color.signal_muted)), new LinearLayout.LayoutParams(-1, -2));
            card.addView(label("Активность: " + formatServerTime(item.optString("last_seen_at")), 12, context.getColor(R.color.signal_muted)), new LinearLayout.LayoutParams(-1, -2));
            String ip = item.optString("ip_address");
            if (!ip.isEmpty()) {
                card.addView(label("IP: " + ip, 12, context.getColor(R.color.signal_muted)), new LinearLayout.LayoutParams(-1, -2));
            }
            Button revoke = smallButton.apply(current ? "Выйти на этом устройстве" : "Завершить сессию");
            revoke.setTextColor(context.getColor(R.color.signal_danger));
            revoke.setMinHeight(dp(48));
            revoke.setPadding(dp(12), dp(12), dp(12), dp(12));
            revoke.setSingleLine(false);

            revoke.setOnClickListener(view -> revokeSession.accept(item));
            card.addView(revoke, margin(-1, -2, 0, 12, 0, 0));
            content.addView(card, margin(-1, -2, 0, 0, 0, 10));
        }
        if (count > 1) {
            Button others = menuRow.apply("Завершить все остальные сессии");
            others.setTextColor(context.getColor(R.color.signal_danger));
            others.setOnClickListener(view -> revokeOthers.run());
            others.setMinHeight(dp(58));
            others.setPadding(dp(16), dp(14), dp(16), dp(14));
            others.setSingleLine(false);
            content.addView(others, margin(-1, -2, 0, 10, 0, 0));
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
        view.setLineSpacing(dp(2), 1f);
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
