package org.familymusic.client;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import org.json.JSONObject;

/** Report dialog and submission lifecycle; payload builder and session-bound transport are supplied. */
final class ProblemReportScreen implements AutoCloseable {
    interface Sender { void send(JSONObject body, ApiClient.Callback callback); }
    private final Activity activity;
    private final BooleanSupplier owner;
    private final Function<String, JSONObject> payload;
    private final Sender sender;
    private final Consumer<String> notice;
    private final Runnable back;
    private AlertDialog dialog;
    private boolean sending;

    ProblemReportScreen(Activity activity, BooleanSupplier owner, Function<String, JSONObject> payload,
            Sender sender, Consumer<String> notice, Runnable back) {
        this.activity = activity; this.owner = owner; this.payload = payload; this.sender = sender;
        this.notice = notice; this.back = back;
    }

    void show() {
        close();
        ProblemReportForm form = new ProblemReportForm(activity);
        AlertDialog shown = new AlertDialog.Builder(activity).setTitle("Сообщить об ошибке").setView(form.content)
                .setNegativeButton("Отмена", (ignored, which) -> {
                    if (!current()) return;
                    close(); back.run();
                }).setPositiveButton("Отправить", null).create();
        dialog = shown;
        shown.setOnDismissListener(ignored -> { if (dialog == shown) { dialog = null; sending = false; } });
        shown.show();
        shown.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(view -> {
            if (!current() || sending) return;
            String text = form.validatedDescription(); if (text == null) return;
            JSONObject body = payload.apply(text);
            sending = true; shown.getButton(DialogInterface.BUTTON_POSITIVE).setEnabled(false);
            sender.send(body, new ApiClient.Callback() {
                @Override public void success(JSONObject json) { activity.runOnUiThread(() -> {
                    if (dialog != shown || !current()) return;
                    close(); notice.accept("Отчёт №" + json.optLong("id") + " отправлен");
                }); }
                @Override public void failure(String message) { activity.runOnUiThread(() -> {
                    if (dialog != shown || !current()) return;
                    sending = false; shown.getButton(DialogInterface.BUTTON_POSITIVE).setEnabled(true); form.showError(message);
                }); }
            });
        });
    }

    private boolean current() {
        return dialog != null && dialog.isShowing() && owner.getAsBoolean()
                && !activity.isFinishing() && !activity.isDestroyed();
    }
    @Override public void close() { AlertDialog previous = dialog; dialog = null; sending = false; if (previous != null) previous.dismiss(); }
}
