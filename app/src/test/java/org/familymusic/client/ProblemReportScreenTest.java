package org.familymusic.client;

import android.app.Activity;
import android.app.AlertDialog;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = android.app.Application.class)
public class ProblemReportScreenTest {
    private static final class Screen implements AutoCloseable {
        final org.robolectric.android.controller.ActivityController<Activity> lifecycle = Robolectric.buildActivity(Activity.class).setup();
        final Activity activity = lifecycle.get();
        final List<String> descriptions = new ArrayList<>(), events = new ArrayList<>();
        final List<ApiClient.Callback> callbacks = new ArrayList<>();
        boolean owner = true;
        final ProblemReportScreen screen = new ProblemReportScreen(activity, () -> owner, text -> {
            descriptions.add(text); return new JSONObject();
        }, (body, callback) -> callbacks.add(callback), events::add, () -> events.add("back"));
        AlertDialog show() { screen.show(); return org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog(); }
        void pump() { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); }
        @Override public void close() { screen.close(); lifecycle.pause().stop().destroy(); }
    }

    @Test public void validatesAndSnapshotsOnceUntilFailureAllowsExplicitRetry() throws Exception {
        try (Screen fixture = new Screen()) {
            AlertDialog dialog = fixture.show(); View send = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            EditText description = input(dialog.getWindow().getDecorView());
            send.performClick(); assertTrue(fixture.callbacks.isEmpty()); assertNotNull(description.getError());
            description.setText("  First problem  "); send.performClick();
            description.setText("Another problem"); send.performClick();
            assertEquals(List.of("First problem"), fixture.descriptions); assertEquals(1, fixture.callbacks.size());
            fixture.callbacks.get(0).failure("offline"); fixture.pump();
            assertTrue(send.isEnabled()); assertEquals("offline", description.getError().toString());
            send.performClick(); assertEquals(List.of("First problem", "Another problem"), fixture.descriptions);
            fixture.callbacks.get(1).success(new JSONObject().put("id", 7)); fixture.pump();
            assertFalse(dialog.isShowing()); assertEquals(List.of("Отчёт №7 отправлен"), fixture.events);
        }
    }

    @Test public void staleSessionCannotBuildOrSendReport() {
        try (Screen fixture = new Screen()) {
            AlertDialog dialog = fixture.show(); input(dialog.getWindow().getDecorView()).setText("Problem");
            fixture.owner = false; dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            assertTrue(fixture.descriptions.isEmpty()); assertTrue(fixture.callbacks.isEmpty());
        }
    }

    @Test public void closedOrReplacedDialogIgnoresLateResult() throws Exception {
        try (Screen fixture = new Screen()) {
            AlertDialog first = fixture.show(); input(first.getWindow().getDecorView()).setText("Problem");
            first.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            AlertDialog second = fixture.show();
            fixture.callbacks.get(0).success(new JSONObject().put("id", 1)); fixture.pump();
            assertTrue(second.isShowing()); assertTrue(fixture.events.isEmpty());
            fixture.screen.close(); fixture.callbacks.get(0).failure("offline"); fixture.pump();
            assertTrue(fixture.events.isEmpty());
        }
    }

    private static EditText input(View root) {
        if (root instanceof EditText edit) return edit;
        if (root instanceof ViewGroup group) for (int index = 0; index < group.getChildCount(); index++) {
            EditText result = input(group.getChildAt(index)); if (result != null) return result;
        }
        return null;
    }
}
