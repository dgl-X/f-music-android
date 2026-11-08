package org.familymusic.client;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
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
public class AccountScreensTest {
    private static final class Screen implements AutoCloseable {
        final org.robolectric.android.controller.ActivityController<Activity> lifecycle = Robolectric.buildActivity(Activity.class).setup();
        final Activity activity = lifecycle.get();
        final List<ApiClient.Callback> reads = new ArrayList<>(), writes = new ArrayList<>();
        final List<ApiRequest> requests = new ArrayList<>();
        final List<String> paths = new ArrayList<>(), events = new ArrayList<>();
        final List<Boolean> changesSession = new ArrayList<>();
        final AccountScreens screen;
        boolean owner = true;
        Screen() {
            java.util.function.Function<String, Button> buttons = text -> { Button view = new Button(activity); view.setText(text); return view; };
            screen = new AccountScreens(activity, buttons, buttons, view -> {}, () -> owner, new AccountScreens.Transport() {
                public ApiRequest get(String path, ApiClient.Callback callback) {
                    reads.add(callback); ApiRequest request = new ApiRequest(); requests.add(request); return request;
                }
                public void mutate(String method, String path, JSONObject body, boolean change, ApiClient.Callback callback) {
                    paths.add(method + " " + path); changesSession.add(change); writes.add(callback);
                }
            }, events::add, () -> events.add("back"), () -> events.add("logout"));
        }
        Dialog sessions(boolean ownSession) throws Exception {
            screen.showSessions();
            reads.get(reads.size() - 1).success(new JSONObject("{\"items\":[{\"id\":\"one\",\"current\":" + ownSession + ",\"device_name\":\"Device\"},{\"id\":\"two\",\"current\":false}]}"));
            pump(); return org.robolectric.shadows.ShadowDialog.getLatestDialog();
        }
        AlertDialog confirmation() { return org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog(); }
        void confirm() { confirmation().getButton(AlertDialog.BUTTON_POSITIVE).performClick(); pump(); }
        void pump() { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); }
        @Override public void close() { screen.close(); lifecycle.pause().stop().destroy(); }
    }

    @Test public void backCancelsReadAndLateReplyCannotReopenScreen() throws Exception {
        try (Screen fixture = new Screen()) {
            fixture.screen.showSessions();
            Dialog dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog();
            find(dialog.getWindow().getDecorView(), "‹").performClick();
            assertFalse(dialog.isShowing()); assertTrue(fixture.requests.get(0).isCancelled());
            fixture.reads.get(0).success(new JSONObject("{\"items\":[]}")); fixture.pump();
            assertEquals(List.of("back"), fixture.events);
            assertFalse(dialog.isShowing());
        }
    }

    @Test public void staleRevocationAndLogoutConfirmationsCannotSend() throws Exception {
        try (Screen fixture = new Screen()) {
            Dialog dialog = fixture.sessions(false);
            find(dialog.getWindow().getDecorView(), "Завершить все остальные сессии").performClick();
            fixture.owner = false; fixture.confirm();
            assertTrue(fixture.paths.isEmpty());
            fixture.owner = true; fixture.screen.confirmLogout(); fixture.owner = false; fixture.confirm();
            assertTrue(fixture.paths.isEmpty());
        }
    }

    @Test public void currentSessionRevocationClosesScreenAndRequestsLogout() throws Exception {
        try (Screen fixture = new Screen()) {
            Dialog dialog = fixture.sessions(true);
            find(dialog.getWindow().getDecorView(), "Выйти на этом устройстве").performClick(); fixture.confirm();
            assertEquals(List.of("DELETE /sessions/one"), fixture.paths);
            fixture.writes.get(0).success(new JSONObject()); fixture.pump();
            assertFalse(dialog.isShowing()); assertEquals(List.of("logout"), fixture.events);
        }
    }

    @Test public void otherSessionSuccessRefreshesAndFailureDoesNotRetry() throws Exception {
        try (Screen fixture = new Screen()) {
            Dialog dialog = fixture.sessions(false);
            find(dialog.getWindow().getDecorView(), "Завершить сессию").performClick(); fixture.confirm();
            fixture.writes.get(0).failure("offline"); fixture.pump();
            assertEquals(1, fixture.paths.size()); assertTrue(dialog.isShowing());
            assertEquals(List.of("offline"), fixture.events);
            find(dialog.getWindow().getDecorView(), "Завершить сессию").performClick(); fixture.confirm();
            assertEquals(2, fixture.paths.size());
            fixture.writes.get(1).success(new JSONObject()); fixture.pump();
            assertFalse(dialog.isShowing()); assertEquals(2, fixture.reads.size());
        }
    }

    @Test public void acceptedLogoutReplyCompletesOnceEvenAfterWindowClosed() throws Exception {
        try (Screen fixture = new Screen()) {
            fixture.screen.confirmLogout(); fixture.confirm();
            assertEquals(List.of("POST /logout"), fixture.paths);
            assertEquals(List.of(true), fixture.changesSession);
            // This callback represents a reply already accepted by the session-changing transport.
            fixture.screen.close();
            fixture.owner = false;
            fixture.writes.get(0).success(new JSONObject()); fixture.pump();
            assertEquals(List.of("logout"), fixture.events);
            fixture.writes.get(0).success(new JSONObject()); fixture.pump();
            assertEquals(List.of("logout"), fixture.events);
        }
    }

    @Test public void acceptedCurrentSessionRevocationStillLogsOutAfterReturningBack() throws Exception {
        try (Screen fixture = new Screen()) {
            Dialog dialog = fixture.sessions(true);
            find(dialog.getWindow().getDecorView(), "Выйти на этом устройстве").performClick(); fixture.confirm();
            find(dialog.getWindow().getDecorView(), "‹").performClick();
            fixture.writes.get(0).success(new JSONObject()); fixture.pump();
            assertEquals(List.of("back", "logout"), fixture.events);
        }
    }

    private static View find(View root, String text) {
        if (root instanceof TextView view && text.contentEquals(view.getText())) return view;
        if (root instanceof ViewGroup group) for (int index = 0; index < group.getChildCount(); index++) {
            View match = find(group.getChildAt(index), text); if (match != null) return match;
        }
        return null;
    }
}
