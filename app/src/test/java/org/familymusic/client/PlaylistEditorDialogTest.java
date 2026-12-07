package org.familymusic.client;

import android.app.Activity;
import android.app.Dialog;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = android.app.Application.class)
public class PlaylistEditorDialogTest {
    @Test public void validatesThenSavesTrimmedValueOnceAndAppliesInsets() {
        try (var lifecycle = Robolectric.buildActivity(Activity.class).setup()) {
            Activity activity = lifecycle.get();
            List<String> saved = new ArrayList<>(), messages = new ArrayList<>();
            List<View> insetViews = new ArrayList<>();
            Dialog dialog = editor(activity, insetViews, messages).show("Новый плейлист", "   ", saved::add,
                    () -> fail("Save unexpectedly navigated back"));
            View root = dialog.getWindow().getDecorView();
            View save = find(root, "Сохранить");
            save.performClick();
            assertTrue(dialog.isShowing());
            assertTrue(messages.isEmpty());
            assertEquals("Введите название плейлиста", ((EditText) find(root, "   ")).getError().toString());
            assertEquals(1, insetViews.size());
            ((EditText) find(root, "   ")).setText("  В дорогу  ");
            save.performClick(); save.performClick();
            assertEquals(List.of("В дорогу"), saved);
            assertFalse(dialog.isShowing());
        }
    }

    @Test public void closeNavigatesBackOnceWithoutSaving() {
        try (var lifecycle = Robolectric.buildActivity(Activity.class).setup()) {
            List<String> events = new ArrayList<>();
            Dialog dialog = editor(lifecycle.get(), new ArrayList<>(), new ArrayList<>())
                    .show("Переименовать", "Название", value -> fail("Close saved form"), () -> events.add("back"));
            View close = find(dialog.getWindow().getDecorView(), "‹");
            close.performClick(); close.performClick();
            assertFalse(dialog.isShowing());
            assertEquals(List.of("back"), events);
        }
    }

    @Test public void cancellationNavigatesBackWithoutSubmitting() {
        try (var lifecycle = Robolectric.buildActivity(Activity.class).setup()) {
            List<String> events = new ArrayList<>();
            Dialog dialog = editor(lifecycle.get(), new ArrayList<>(), new ArrayList<>())
                    .show("Переименовать", "Название", value -> fail("Cancel saved form"), () -> events.add("back"));
            dialog.cancel();
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            assertFalse(dialog.isShowing());
            assertEquals(List.of("back"), events);
        }
    }

    private PlaylistEditorDialog editor(Activity activity, List<View> insets, List<String> messages) {
        java.util.function.Function<String, Button> button = text -> {
            Button view = new Button(activity); view.setText(text); return view;
        };
        EditorViews views = new EditorViews(activity, (hint, password) -> {
            EditText view = new EditText(activity); view.setHint(hint); return view;
        }, button, button);
        return new PlaylistEditorDialog(activity, views, insets::add, messages::add);
    }

    private View find(View root, String text) {
        if (root instanceof TextView view && text.contentEquals(view.getText())) return view;
        if (root instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) {
            View match = find(group.getChildAt(i), text); if (match != null) return match;
        }
        return null;
    }
}
