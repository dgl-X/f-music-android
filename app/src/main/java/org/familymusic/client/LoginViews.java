package org.familymusic.client;

import android.content.Context;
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
                new int[]{context.getColor(R.color.signal_surface), context.getColor(R.color.signal_background), context.getColor(R.color.signal_background)});
        root.setBackground(backdrop);
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        LinearLayout screen = new LinearLayout(context);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setGravity(Gravity.CENTER);
        screen.setPadding(dp(24), dp(36), dp(24), dp(36));
        scroll.addView(screen, new ScrollView.LayoutParams(-1, -2));
        root.addView(scroll, new android.widget.FrameLayout.LayoutParams(-1, -1));
        TextView logo = label("♫", 37, context.getColor(R.color.signal_on_accent));
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(round(context.getColor(R.color.signal_accent), 25));
        logo.setElevation(dp(10));
        TextView title = label("Family Music", 32, context.getColor(R.color.signal_text));
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        TextView subtitle = label("Ваша музыка. Ваши правила.", 15, context.getColor(R.color.signal_muted));
        subtitle.setGravity(Gravity.CENTER);
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(20), dp(22), dp(20), dp(20));
        card.setBackground(round(context.getColor(R.color.signal_surface), 22));
        card.setElevation(dp(8));
        TextView welcome = label("С возвращением", 21, context.getColor(R.color.signal_text));
        welcome.setTypeface(null, android.graphics.Typeface.BOLD);
        TextView prompt = label("Войдите, чтобы продолжить слушать", 13, context.getColor(R.color.signal_muted));
        TextView serverLabel = label("Сервер", 12, context.getColor(R.color.signal_muted));
        serverLabel.setTypeface(null, android.graphics.Typeface.BOLD);
        EditText server = input("music.example.com", false);
        server.setTextSize(15);
        server.setSingleLine(true);
        server.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        server.setText(origin);
        server.setSelection(server.length());
        server.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_NEXT);
        TextView usernameLabel = label("Логин", 12, context.getColor(R.color.signal_muted));
        usernameLabel.setTypeface(null, android.graphics.Typeface.BOLD);
        EditText username = input("Ваш логин", false);
        username.setTextSize(15);
        username.setSingleLine(true);
        username.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_NEXT);
        TextView passwordLabel = label("Пароль", 12, context.getColor(R.color.signal_muted));
        passwordLabel.setTypeface(null, android.graphics.Typeface.BOLD);
        EditText password = input("Ваш пароль", true);
        password.setTextSize(15);
        password.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        Button login = button("Войти  →");
        login.setTextSize(16);
        login.setTypeface(null, android.graphics.Typeface.BOLD);
        login.setElevation(dp(5));
        TextView error = label("", 14, context.getColor(R.color.signal_danger));
        error.setGravity(Gravity.CENTER);
        TextView secure = label("●  защищённое соединение", 11, context.getColor(R.color.signal_accent));
        secure.setGravity(Gravity.CENTER);
        screen.addView(logo, new LinearLayout.LayoutParams(dp(78), dp(78)));
        title.setMinHeight(dp(44));
        screen.addView(title, margin(-1, -2, 0, 16, 0, 0));
        screen.addView(subtitle, margin(-1, -2, 0, 0, 0, 30));
        card.addView(welcome);
        card.addView(prompt, margin(-1, -2, 0, 4, 0, 22));
        card.addView(serverLabel, margin(-1, -2, 2, 0, 0, 7));
        card.addView(server, new LinearLayout.LayoutParams(-1, dp(56)));
        card.addView(usernameLabel, margin(-1, -2, 2, 0, 0, 7));
        card.addView(username, margin(-1, dp(56), 0, 16, 0, 0));
        card.addView(passwordLabel, margin(-1, -2, 2, 16, 0, 7));
        LinearLayout passwordRow = new LinearLayout(context);
        passwordRow.setGravity(Gravity.CENTER_VERTICAL);
        passwordRow.addView(password, new LinearLayout.LayoutParams(0, dp(56), 1));
        Button visibility = button("Показать");
        visibility.setTextSize(12);
        visibility.setMinHeight(dp(48));
        visibility.setBackground(round(context.getColor(R.color.signal_raised), 12));
        visibility.setContentDescription("Показать пароль");
        visibility.setOnClickListener(view -> {
            boolean show = password.getTransformationMethod() instanceof android.text.method.PasswordTransformationMethod;
            int start = password.getSelectionStart(), end = password.getSelectionEnd();
            password.setTransformationMethod(show ? null : android.text.method.PasswordTransformationMethod.getInstance());
            if (start >= 0 && end >= 0) password.setSelection(start, end);
            visibility.setText(show ? "Скрыть" : "Показать");
            visibility.setContentDescription(show ? "Скрыть пароль" : "Показать пароль");
        });
        passwordRow.addView(visibility, new LinearLayout.LayoutParams(-2, dp(48)));
        card.addView(passwordRow, new LinearLayout.LayoutParams(-1, -2));
        card.addView(login, margin(-1, dp(54), 0, 22, 0, 0));
        card.addView(error, margin(-1, -2, 0, 10, 0, 0));
        screen.addView(card, new LinearLayout.LayoutParams(-1, -2));
        screen.addView(secure, margin(-1, dp(40), 0, 18, 0, 0));

        server.setOnEditorActionListener((view, action, event) -> { if (action == android.view.inputmethod.EditorInfo.IME_ACTION_NEXT) { username.requestFocus(); return true; } return false; });
        password.setOnEditorActionListener((view, action, event) -> { if (action == android.view.inputmethod.EditorInfo.IME_ACTION_DONE) { login.performClick(); return true; } return false; });

        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            androidx.core.graphics.Insets bars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars());
            androidx.core.graphics.Insets ime = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime());
            view.setPadding(bars.left, bars.top, bars.right, Math.max(bars.bottom, ime.bottom));
            if (insets.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime())) {
                view.post(() -> {
                    android.view.View focused = screen.findFocus();
                    if (focused instanceof EditText) {
                        android.graphics.Rect bounds = new android.graphics.Rect();
                        focused.getDrawingRect(bounds);
                        if (focused == password) bounds.bottom += login.getHeight() + dp(22);
                        focused.requestRectangleOnScreen(bounds, false);
                    }
                });
            }
            return insets;
        });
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
        view.setTextColor(context.getColor(R.color.signal_text));
        view.setHintTextColor(context.getColor(R.color.signal_muted));
        view.setSingleLine(true);
        view.setBackground(round(context.getColor(R.color.signal_surface), 10));
        view.setPadding(dp(14), 0, dp(14), 0);
        if (password) view.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        return view;
    }

    private Button button(String text) {
        Button view = new Button(context);
        view.setText(text);
        view.setTextColor(context.getColor(R.color.signal_on_accent));
        view.setAllCaps(false);
        view.setBackground(round(context.getColor(R.color.signal_accent), 12));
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
