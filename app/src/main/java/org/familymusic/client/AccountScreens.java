package org.familymusic.client;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import org.json.JSONObject;

/** Account UI. Transport must session-guard replies, including changed-cookie logout. */
final class AccountScreens implements AutoCloseable {
    interface Transport {
        ApiRequest get(String path, ApiClient.Callback callback);
        void mutate(String method, String path, JSONObject body, boolean changesSession, ApiClient.Callback callback);
    }
    private final Activity activity;
    private final Function<String, Button> buttons, menuRows;
    private final Consumer<View> insets;
    private final BooleanSupplier owner;
    private final Transport transport;
    private final Consumer<String> notice;
    private final Runnable back, loggedOut;
    private final Set<Dialog> confirmations = new HashSet<>();
    private Dialog sessions;
    private ApiRequest read;
    private boolean closed;
    private boolean authenticationCompleted;

    AccountScreens(Activity activity, Function<String, Button> buttons, Function<String, Button> menuRows,
            Consumer<View> insets, BooleanSupplier owner, Transport transport, Consumer<String> notice,
            Runnable back, Runnable loggedOut) {
        this.activity = activity; this.buttons = buttons; this.menuRows = menuRows; this.insets = insets;
        this.owner = owner; this.transport = transport; this.notice = notice; this.back = back; this.loggedOut = loggedOut;
    }

    void showSessions() {
        if (!active()) return;
        closeSessionDialog();
        final Dialog dialog = new Dialog(activity); sessions = dialog;
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout screen = column(); screen.setBackgroundColor(Color.rgb(14, 16, 20));
        screen.setPadding(dp(16), dp(8), dp(16), dp(18));
        LinearLayout top = new LinearLayout(activity); top.setGravity(Gravity.CENTER_VERTICAL);
        Button close = buttons.apply("‹"); close.setTextSize(28);
        TextView title = label("Устройства", 21, Color.WHITE);
        title.setTypeface(null, android.graphics.Typeface.BOLD); title.setGravity(Gravity.CENTER);
        top.addView(close, new LinearLayout.LayoutParams(dp(52), dp(52)));
        top.addView(title, new LinearLayout.LayoutParams(0, dp(52), 1));
        top.addView(new View(activity), new LinearLayout.LayoutParams(dp(52), dp(52))); screen.addView(top);
        ScrollView scroll = new ScrollView(activity); LinearLayout content = column();
        content.setPadding(0, dp(12), 0, dp(12)); scroll.addView(content);
        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        TextView loading = label("Загрузка активных входов…", 14, Color.rgb(167, 171, 182));
        loading.setGravity(Gravity.CENTER); content.addView(loading, new LinearLayout.LayoutParams(-1, dp(70)));
        close.setOnClickListener(view -> returnBack()); dialog.setOnCancelListener(ignored -> returnBack());
        dialog.setContentView(screen);
        dialog.setOnDismissListener(ignored -> { if (sessions == dialog) { sessions = null; cancelRead(); } });
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(-1, -1); dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }
        insets.accept(screen);
        read = transport.get("/sessions", new ApiClient.Callback() {
            @Override public void success(JSONObject json) { activity.runOnUiThread(() -> {
                if (!current(dialog)) return;
                new SessionViews(activity, buttons, menuRows).bind(content, json,
                        item -> confirmRevoke(dialog, item), () -> confirmOthers(dialog));
            }); }
            @Override public void failure(String message) { activity.runOnUiThread(() -> {
                if (current(dialog)) loading.setText(message);
            }); }
        });
    }

    private void confirmRevoke(Dialog parent, JSONObject item) {
        if (!current(parent)) return;
        final boolean ownSession = item.optBoolean("current");
        final String id = item.optString("id");
        track(new AlertDialog.Builder(activity).setTitle(ownSession ? "Выйти из аккаунта?" : "Завершить эту сессию?")
                .setMessage(item.optString("device_name")).setNegativeButton("Отмена", null)
                .setPositiveButton("Завершить", (ignored, which) -> {
                    if (!current(parent)) return;
                    transport.mutate("DELETE", "/sessions/" + id, null, false, new ApiClient.Callback() {
                        @Override public void success(JSONObject result) { activity.runOnUiThread(() -> {
                            if (ownSession && owner.getAsBoolean()) completeLogout();
                            else if (current(parent)) showSessions();
                        }); }
                        @Override public void failure(String message) { showFailure(message); }
                    });
                }).create());
    }

    private void confirmOthers(Dialog parent) {
        if (!current(parent)) return;
        track(new AlertDialog.Builder(activity).setTitle("Завершить остальные сессии?")
                .setMessage("Текущий вход останется активным.").setNegativeButton("Отмена", null)
                .setPositiveButton("Завершить", (ignored, which) -> {
                    if (!current(parent)) return;
                    transport.mutate("DELETE", "/sessions/others", null, false, new ApiClient.Callback() {
                        @Override public void success(JSONObject result) { activity.runOnUiThread(() -> {
                            if (!current(parent)) return;
                            notice.accept("Остальные сессии завершены"); showSessions();
                        }); }
                        @Override public void failure(String message) { showFailure(message); }
                    });
                }).create());
    }

    void confirmLogout() {
        if (!active()) return;
        track(new AlertDialog.Builder(activity).setTitle("Выйти из аккаунта?").setNegativeButton("Отмена", null)
                .setPositiveButton("Выйти", (ignored, which) -> {
                    if (!active()) return;
                    transport.mutate("POST", "/logout", new JSONObject(), true, new ApiClient.Callback() {
                        @Override public void success(JSONObject result) { activity.runOnUiThread(() -> {
                            // Transport has already accepted the changed-cookie reply for this exact request.
                            completeLogout();
                        }); }
                        @Override public void failure(String message) { showFailure(message); }
                    });
                }).create());
    }

    private void track(AlertDialog dialog) {
        confirmations.add(dialog); dialog.setOnDismissListener(ignored -> confirmations.remove(dialog)); dialog.show();
    }
    private void completeLogout() {
        if (authenticationCompleted || activity.isFinishing() || activity.isDestroyed()) return;
        authenticationCompleted = true;
        close(); loggedOut.run();
    }
    private boolean active() { return !closed && owner.getAsBoolean() && !activity.isFinishing() && !activity.isDestroyed(); }
    private boolean current(Dialog dialog) { return active() && sessions == dialog && dialog.isShowing(); }
    private void showFailure(String message) { activity.runOnUiThread(() -> { if (active()) notice.accept(message); }); }
    private void returnBack() { if (!active()) return; close(); back.run(); }
    private void cancelRead() { if (read != null) { read.cancel(ApiRequest.Reason.OWNER_CLOSED); read = null; } }
    private void closeSessionDialog() {
        Dialog previous = sessions; sessions = null; cancelRead(); if (previous != null) previous.dismiss();
        for (Dialog dialog : new ArrayList<>(confirmations)) dialog.dismiss();
    }
    @Override public void close() { closed = true; closeSessionDialog(); }
    private LinearLayout column() { LinearLayout view = new LinearLayout(activity); view.setOrientation(LinearLayout.VERTICAL); return view; }
    private TextView label(String text, int sp, int color) {
        TextView view = new TextView(activity); view.setText(text); view.setTextSize(sp);
        view.setTextColor(color); view.setGravity(Gravity.CENTER_VERTICAL); return view;
    }
    private int dp(int value) { return Math.round(value * activity.getResources().getDisplayMetrics().density); }
}
