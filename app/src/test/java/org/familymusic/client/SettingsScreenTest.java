package org.familymusic.client;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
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
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = android.app.Application.class)
public class SettingsScreenTest {
    private static final class Screen implements AutoCloseable {
        final org.robolectric.android.controller.ActivityController<Activity> lifecycle = Robolectric.buildActivity(Activity.class).setup();
        final Activity activity = lifecycle.get();
        final AppSettings settings;
        final List<SettingsScreen.Action> actions = new ArrayList<>();
        final List<String> serverSections = new ArrayList<>();
        final List<ApiClient.Callback> callbacks = new ArrayList<>();
        final List<ApiRequest> requests = new ArrayList<>();
        final SettingsScreen screen;
        boolean current = true;
        Screen() {
            activity.getSharedPreferences("app_settings", Context.MODE_PRIVATE).edit().clear().commit();
            settings = new AppSettings(activity);
            java.util.function.Function<String, Button> buttons = text -> {
                Button view = new Button(activity); view.setText(text); return view;
            };
            screen = new SettingsScreen(activity, settings, buttons, buttons, view -> {}, () -> current,
                    actions::add, serverSections::add, callback -> {
                        callbacks.add(callback); ApiRequest request = new ApiRequest(); requests.add(request); return request;
                    });
        }
        Dialog show() {
            screen.show(new SettingsScreen.Summary("likes", "downloads", "storage", "timer"));
            return org.robolectric.shadows.ShadowDialog.getLatestDialog();
        }
        void pump() { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); }
        @Override public void close() { screen.close(); lifecycle.pause().stop().destroy(); }
    }

    @Test public void navigationClosesOwnDialogAndCancelsReadBeforeDispatch() {
        try (Screen fixture = new Screen()) {
            Dialog dialog = fixture.show();
            View row = (View) find(dialog.getWindow().getDecorView(), "По Wi‑Fi").getParent().getParent();
            row.performClick(); row.performClick();
            assertFalse(dialog.isShowing());
            assertTrue(fixture.requests.get(0).isCancelled());
            assertEquals(List.of(SettingsScreen.Action.WIFI_QUALITY), fixture.actions);
        }
    }

    @Test public void staleSessionCannotNavigateOrWriteToggle() {
        try (Screen fixture = new Screen()) {
            Dialog dialog = fixture.show(); View root = dialog.getWindow().getDecorView();
            fixture.current = false;
            ((View) find(root, "Smart Cache").getParent().getParent()).performClick();
            ((View) find(root, "По Wi‑Fi").getParent()).performClick();
            assertTrue(fixture.settings.smartCacheEnabled());
            assertTrue(fixture.actions.isEmpty());
            assertTrue(dialog.isShowing());
        }
    }

    @Test public void normalizationPersistsAndDispatchesWithoutClosingScreen() {
        try (Screen fixture = new Screen()) {
            Dialog dialog = fixture.show();
            ((View) find(dialog.getWindow().getDecorView(), "Выравнивание громкости").getParent().getParent()).performClick();
            assertTrue(fixture.settings.loudnessNormalization());
            assertEquals(List.of(SettingsScreen.Action.NORMALIZATION_CHANGED), fixture.actions);
            assertTrue(dialog.isShowing());
        }
    }

    @Test public void oldAdminReplyCannotPopulateReplacementDialog() throws Exception {
        try (Screen fixture = new Screen()) {
            Dialog first = fixture.show(); Dialog second = fixture.show();
            assertFalse(first.isShowing()); assertTrue(fixture.requests.get(0).isCancelled());
            fixture.callbacks.get(0).success(new JSONObject().put("is_admin", true)); fixture.pump();
            assertNull(find(second.getWindow().getDecorView(), "АДМИНИСТРИРОВАНИЕ"));
            fixture.callbacks.get(1).success(new JSONObject().put("is_admin", true)); fixture.pump();
            assertNotNull(find(second.getWindow().getDecorView(), "АДМИНИСТРИРОВАНИЕ"));
            assertNull(find(second.getWindow().getDecorView(), ServerSettingsCatalog.find("web-statistics").title));
        }
    }

    @Test public void normalAccountAndReadFailureKeepAccountNavigationAvailable() throws Exception {
        try (Screen fixture = new Screen()) {
            Dialog dialog = fixture.show();
            fixture.callbacks.get(0).success(new JSONObject().put("is_admin", false)); fixture.pump();
            assertNull(find(dialog.getWindow().getDecorView(), "АДМИНИСТРИРОВАНИЕ"));
            assertNotNull(find(dialog.getWindow().getDecorView(), "Устройства"));
            dialog = fixture.show();
            fixture.callbacks.get(1).failure("offline"); fixture.pump();
            assertNotNull(find(dialog.getWindow().getDecorView(), "Администрирование доступно после проверки входа в сети."));
            ((View) find(dialog.getWindow().getDecorView(), ServerSettingsCatalog.find("connect").title).getParent().getParent()).performClick();
            assertEquals(List.of("connect"), fixture.serverSections);
            assertFalse(dialog.isShowing());
        }
    }

    private static View find(View root, String text) {
        if (root instanceof TextView view && text.contentEquals(view.getText())) return view;
        if (root instanceof ViewGroup group) for (int index = 0; index < group.getChildCount(); index++) {
            View result = find(group.getChildAt(index), text); if (result != null) return result;
        }
        return null;
    }
}
