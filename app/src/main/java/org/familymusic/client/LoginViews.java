package org.familymusic.client;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Login presentation only. Origin changes, credentials and requests belong to the caller. */
final class LoginViews {
    private final Context context;

    LoginViews(Context context) {
        this.context = context;
    }

    static final class Page {
        final android.widget.FrameLayout root;
        final EditText server, username, password;
        final Button login;
        final TextView error;

        Page(android.widget.FrameLayout root, EditText server, EditText username, EditText password,
                Button login, TextView error) {
            this.root = root;
            this.server = server;
            this.username = username;
            this.password = password;
            this.login = login;
            this.error = error;
        }
    }

    Page create(String origin) {
        android.widget.FrameLayout root = new android.widget.FrameLayout(context);
        GradientDrawable backdrop = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.rgb(37, 19, 31), Color.rgb(14, 16, 20), Color.rgb(14, 16, 20)});
        root.setBackground(backdrop);
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        LinearLayout screen = new LinearLayout(context);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setGravity(Gravity.CENTER);
        screen.setPadding(dp(24), dp(36), dp(24), dp(36));
        scroll.addView(screen, new ScrollView.LayoutParams(-1, -1));
        root.addView(scroll, new android.widget.FrameLayout.LayoutParams(-1, -1));
        TextView logo = label("♫", 37, Color.WHITE);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(round(Color.rgb(255, 77, 115), 25));
        logo.setElevation(dp(10));
        TextView title = label("Family Music", 32, Color.WHITE);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        TextView subtitle = label("Ваша музыка. Ваши правила.", 15, Color.rgb(180, 183, 193));
        subtitle.setGravity(Gravity.CENTER);
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(20), dp(22), dp(20), dp(20));
        card.setBackground(round(Color.rgb(25, 28, 35), 22));
        card.setElevation(dp(8));
        TextView welcome = label("С возвращением", 21, Color.WHITE);
        welcome.setTypeface(null, android.graphics.Typeface.BOLD);
        TextView prompt = label("Войдите, чтобы продолжить слушать", 13, Color.rgb(153, 157, 169));
        TextView serverLabel = label("Сервер", 12, Color.rgb(204, 206, 214));
        serverLabel.setTypeface(null, android.graphics.Typeface.BOLD);
        EditText server = input("music.example.com", false);
        server.setTextSize(15);
        server.setSingleLine(true);
        server.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        server.setText(origin);
        server.setSelection(server.length());
        server.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_NEXT);
        TextView usernameLabel = label("Логин", 12, Color.rgb(204, 206, 214));
        usernameLabel.setTypeface(null, android.graphics.Typeface.BOLD);
        EditText username = input("Ваш логин", false);
        username.setTextSize(15);
        username.setSingleLine(true);
        username.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_NEXT);
        TextView passwordLabel = label("Пароль", 12, Color.rgb(204, 206, 214));
        passwordLabel.setTypeface(null, android.graphics.Typeface.BOLD);
        EditText password = input("Ваш пароль", true);
        password.setTextSize(15);
        password.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        Button login = button("Войти  →");
        login.setTextSize(16);
        login.setTypeface(null, android.graphics.Typeface.BOLD);
        login.setElevation(dp(5));
        TextView error = label("", 14, Color.rgb(255, 100, 120));
        error.setGravity(Gravity.CENTER);
        TextView secure = label("●  защищённое соединение", 11, Color.rgb(115, 190, 148));
        secure.setGravity(Gravity.CENTER);
        screen.addView(logo, new LinearLayout.LayoutParams(dp(78), dp(78)));
        screen.addView(title, margin(-1, dp(44), 0, 16, 0, 0));
        screen.addView(subtitle, margin(-1, -2, 0, 0, 0, 30));
        card.addView(welcome);
        card.addView(prompt, margin(-1, -2, 0, 4, 0, 22));
        card.addView(serverLabel, margin(-1, -2, 2, 0, 0, 7));
        card.addView(server, new LinearLayout.LayoutParams(-1, dp(56)));
        card.addView(usernameLabel, margin(-1, -2, 2, 0, 0, 7));
        card.addView(username, margin(-1, dp(56), 0, 16, 0, 0));
        card.addView(passwordLabel, margin(-1, -2, 2, 16, 0, 7));
        card.addView(password, new LinearLayout.LayoutParams(-1, dp(56)));
        card.addView(login, margin(-1, dp(54), 0, 22, 0, 0));
        card.addView(error, margin(-1, -2, 0, 10, 0, 0));
        screen.addView(card, new LinearLayout.LayoutParams(-1, -2));
        screen.addView(secure, margin(-1, dp(40), 0, 18, 0, 0));

        server.setOnEditorActionListener((view, action, event) -> { if (action == android.view.inputmethod.EditorInfo.IME_ACTION_NEXT) { username.requestFocus(); return true; } return false; });
        password.setOnEditorActionListener((view, action, event) -> { if (action == android.view.inputmethod.EditorInfo.IME_ACTION_DONE) { login.performClick(); return true; } return false; });

        return new Page(root, server, username, password, login, error);
    }

    private TextView label(String text, int sp, int color) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(sp);
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    private EditText input(String hint, boolean password) {
        EditText view = new EditText(context);
        view.setHint(hint);
        view.setTextColor(Color.WHITE);
        view.setHintTextColor(Color.rgb(130, 134, 145));
        view.setSingleLine(true);
        view.setBackground(round(Color.rgb(25, 28, 35), 10));
        view.setPadding(dp(14), 0, dp(14), 0);
        if (password) view.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        return view;
    }

    private Button button(String text) {
        Button view = new Button(context);
        view.setText(text);
        view.setTextColor(Color.WHITE);
        view.setAllCaps(false);
        view.setBackground(round(Color.rgb(255, 77, 115), 12));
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
