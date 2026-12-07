package org.familymusic.client;

import android.app.Dialog;
import android.content.Context;
import android.view.View;
import android.view.Window;
import java.util.function.Consumer;

/** Owns the form window only; the caller owns session checks and HTTP mutations. */
final class PlaylistEditorDialog {
    private final Context context;
    private final EditorViews views;
    private final Consumer<View> insets;
    private final Consumer<String> message;

    PlaylistEditorDialog(Context context, EditorViews views, Consumer<View> insets,
            Consumer<String> message) {
        this.context = context;
        this.views = views;
        this.insets = insets;
        this.message = message;
    }

    Dialog show(String heading, String initial, Consumer<String> save, Runnable back) {
        Dialog dialog = new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        EditorViews.Playlist page = views.playlist(heading, initial);
        page.close.setOnClickListener(view -> {
            if (!dialog.isShowing()) return;
            dialog.dismiss(); back.run();
        });
        page.save.setOnClickListener(view -> {
            if (!dialog.isShowing()) return;
            String value = page.title.getText().toString().trim();
            if (value.isEmpty()) {
                page.title.setError("Введите название плейлиста");
                page.title.requestFocus();
                return;
            }
            page.title.setError(null);
            dialog.dismiss(); save.accept(value);
        });
        page.title.setOnEditorActionListener((view, action, event) -> {
            if (action != android.view.inputmethod.EditorInfo.IME_ACTION_DONE) return false;
            page.save.performClick(); return true;
        });
        dialog.setOnCancelListener(ignored -> back.run());
        dialog.setContentView(page.screen);
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(-1, -1);
            dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }
        insets.accept(page.screen);
        page.title.requestFocus();
        return dialog;
    }
}
