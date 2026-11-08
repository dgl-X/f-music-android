package org.familymusic.client;

import android.app.Activity;
import android.app.Dialog;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = android.app.Application.class)
public class PlaylistActionsTest {
    private static final class Screen implements AutoCloseable {
        final org.robolectric.android.controller.ActivityController<Activity> lifecycle = Robolectric.buildActivity(Activity.class).setup();
        final Activity activity = lifecycle.get();
        final List<ApiRequest> requests = new ArrayList<>();
        final List<ApiClient.Callback> callbacks = new ArrayList<>();
        final List<Dialog> editors = new ArrayList<>();
        final List<Consumer<String>> saves = new ArrayList<>();
        final List<String> events = new ArrayList<>();
        final PlaylistActions actions = new PlaylistActions(activity, () -> true, (method, path, body, callback) -> {
            events.add(method + " " + path); callbacks.add(callback);
            ApiRequest request = new ApiRequest(); requests.add(request); return request;
        }, (title, items, selected, action, back) -> events.add("choice"), (title, initial, save) -> {
            Dialog dialog = new Dialog(activity); dialog.show(); editors.add(dialog); saves.add(save); return dialog;
        }, new PlaylistActions.Host() {
            public int generation() { return 0; }
            public String playlistId() { return "list"; }
            public void created(String id, String title) { events.add("created"); }
            public void renamed(String title) { events.add("renamed"); }
            public void deleted() { events.add("deleted"); }
            public void chooser() { events.add("chooser"); }
            public void reload() { events.add("reload"); }
            public void addBatch(String id, List<Track> tracks) { events.add("batch"); }
        }, events::add);
        void pump() { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); }
        public void close() { actions.close(); lifecycle.pause().stop().destroy(); }
    }

    @Test public void closeCancelsMembershipReadAndDiscardsLateMenu() throws Exception {
        try (Screen fixture = new Screen()) {
            fixture.actions.chooseForTrack(new Track(new JSONObject().put("id", "song")), "", "");
            fixture.actions.close();
            assertTrue(fixture.requests.get(0).isCancelled());
            fixture.callbacks.get(0).success(new JSONObject("{\"items\":[{\"id\":\"list\"}]}")); fixture.pump();
            assertEquals(List.of("GET /playlists"), fixture.events);
        }
    }

    @Test public void closeOwnsEditorAndDeleteWindowsAndRejectsTheirOldActions() {
        try (Screen fixture = new Screen()) {
            fixture.actions.create(); fixture.actions.rename("list", "Название");
            fixture.actions.confirmDelete("list", "Название");
            var confirmation = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
            fixture.actions.close();
            for (Dialog editor : fixture.editors) assertFalse(editor.isShowing());
            assertFalse(confirmation.isShowing());
            fixture.saves.get(0).accept("Создать"); fixture.saves.get(1).accept("Новое имя");
            confirmation.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick(); fixture.pump();
            assertTrue(fixture.events.isEmpty());
        }
    }
}
