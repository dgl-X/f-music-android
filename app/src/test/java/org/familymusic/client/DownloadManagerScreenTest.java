package org.familymusic.client;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = android.app.Application.class)
public class DownloadManagerScreenTest {
    private static final class Screen implements AutoCloseable {
        final org.robolectric.android.controller.ActivityController<Activity> lifecycle = Robolectric.buildActivity(Activity.class).setup();
        final Activity activity = lifecycle.get();
        final SharedPreferences upload = activity.getSharedPreferences("screen_upload", Context.MODE_PRIVATE);
        final SharedPreferences liked = activity.getSharedPreferences("screen_liked", Context.MODE_PRIVATE);
        final List<String> events = new ArrayList<>();
        final List<ApiClient.Callback> callbacks = new ArrayList<>();
        final List<ApiRequest> requests = new ArrayList<>();
        JSONArray tasks = new JSONArray(); List<Track> saved = new ArrayList<>();
        boolean owner = true; int renders;
        final DownloadManagerScreen screen;
        Screen() {
            upload.edit().clear().commit(); liked.edit().clear().commit();
            java.util.function.Function<String, Button> buttons = text -> { Button view = new Button(activity); view.setText(text); return view; };
            screen = new DownloadManagerScreen(activity, buttons, buttons, new DownloadManagerScreen.Data() {
                public SharedPreferences uploadState() { renders++; return upload; }
                public SharedPreferences likedState() { return liked; }
                public JSONArray tasks() { return tasks; }
                public List<Track> saved() { return saved; }
            }, new DownloadManagerScreen.Actions() {
                public void pauseDownload(Track track) { events.add("pause:" + track.id); }
                public void resumeDownload(Track track) { events.add("resume:" + track.id); }
                public void removeSaved(Track track) { events.add("remove:" + track.id); }
                public void pauseOrResumeUpload(boolean stopped) { events.add("upload:" + stopped); }
                public void cancelUpload(Uri uri) { events.add("cancel:" + uri); }
                public void downloadLiked() { events.add("liked"); }
            }, callback -> {
                callbacks.add(callback); ApiRequest request = new ApiRequest(); requests.add(request); return request;
            }, () -> owner, view -> {}, events::add, () -> events.add("back"));
        }
        Dialog show() { screen.show(); return org.robolectric.shadows.ShadowDialog.getLatestDialog(); }
        void pump() { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); }
        void advance(long ms) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(ms, TimeUnit.MILLISECONDS); }
        void batch() {
            var edit = upload.edit().putString("status", "paused");
            UploadBatch.write(edit, List.of(Uri.parse("content://fixture/song.flac"))); edit.commit();
        }
        @Override public void close() { screen.close(); lifecycle.pause().stop().destroy(); }
    }

    @Test public void closeCancelsHistoryAndTimerAndRejectsLateResponse() throws Exception {
        try (Screen fixture = new Screen()) {
            Dialog dialog = fixture.show(); assertEquals(1, fixture.renders);
            find(dialog.getWindow().getDecorView(), "‹").performClick();
            assertTrue(fixture.requests.get(0).isCancelled()); assertFalse(dialog.isShowing());
            fixture.callbacks.get(0).success(new JSONObject("{\"items\":[]}")); fixture.pump(); fixture.advance(3000);
            assertEquals(1, fixture.renders); assertEquals(List.of("back"), fixture.events);
        }
    }

    @Test public void historyFailureDoesNotStopLocalRefreshAndCoalescesSuccess() throws Exception {
        try (Screen fixture = new Screen()) {
            fixture.show(); fixture.callbacks.get(0).failure("offline"); fixture.pump();
            fixture.advance(1000); assertEquals(2, fixture.renders);
        }
        try (Screen fixture = new Screen()) {
            fixture.show(); fixture.advance(500);
            fixture.callbacks.get(0).success(new JSONObject("{\"items\":[]}")); fixture.pump();
            assertEquals(2, fixture.renders);
            fixture.advance(500); assertEquals(2, fixture.renders);
            fixture.advance(500); assertEquals(3, fixture.renders);
        }
    }

    @Test public void replacementRejectsOldHistoryAndKeepsOneRefreshChain() throws Exception {
        try (Screen fixture = new Screen()) {
            Dialog first = fixture.show(), second = fixture.show();
            assertFalse(first.isShowing()); assertTrue(second.isShowing());
            assertTrue(fixture.requests.get(0).isCancelled()); assertEquals(2, fixture.renders);
            fixture.callbacks.get(0).success(new JSONObject("{\"items\":[]}")); fixture.pump();
            assertEquals(2, fixture.renders);
            fixture.callbacks.get(1).success(new JSONObject("{\"items\":[]}")); fixture.pump();
            assertEquals(3, fixture.renders);
            fixture.advance(1000); assertEquals(4, fixture.renders);
        }
    }

    @Test public void downloadActionsStaySeparateAndStaleButtonsCannotMutate() throws Exception {
        try (Screen fixture = new Screen()) {
            fixture.tasks = new JSONArray("[{\"track\":{\"id\":\"a\"},\"status\":\"downloading\"},{\"track\":{\"id\":\"b\"},\"status\":\"paused\"}]");
            fixture.saved = List.of(new Track(new JSONObject().put("id", "saved")));
            Dialog dialog = fixture.show(); View root = dialog.getWindow().getDecorView();
            View pause = find(root, "Пауза"), resume = find(root, "Повторить"), remove = find(root, "Удалить");
            pause.performClick(); resume.performClick(); remove.performClick();
            assertEquals(List.of("pause:a", "resume:b", "remove:saved"), fixture.events);
            fixture.owner = false;
            pause.performClick(); resume.performClick(); remove.performClick();
            fixture.advance(2000);
            assertEquals(3, fixture.events.size());
        }
    }

    @Test public void oldUploadConfirmationCannotCancelNewSessionBatch() {
        try (Screen fixture = new Screen()) {
            fixture.batch(); Dialog dialog = fixture.show();
            find(dialog.getWindow().getDecorView(), "Отменить всю очередь").performClick();
            AlertDialog confirm = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
            fixture.owner = false;
            confirm.getButton(AlertDialog.BUTTON_POSITIVE).performClick(); fixture.pump();
            assertTrue(fixture.events.isEmpty());
        }
    }

    @Test public void uploadCommandsUseOriginalUriAndConfirmationForWholeBatch() {
        try (Screen fixture = new Screen()) {
            fixture.batch(); Dialog dialog = fixture.show(); View root = dialog.getWindow().getDecorView();
            find(root, "Продолжить загрузку").performClick(); find(root, "Отменить").performClick();
            assertEquals(List.of("upload:true", "cancel:content://fixture/song.flac"), fixture.events);
            find(root, "Отменить всю очередь").performClick();
            org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick(); fixture.pump();
            assertEquals("cancel:null", fixture.events.get(2));
        }
    }

    @Test public void likedConfirmationChecksOwnerAndReturnsAfterExplicitStart() {
        try (Screen fixture = new Screen()) {
            fixture.screen.confirmDownloadLiked(); AlertDialog first = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
            fixture.owner = false; first.getButton(AlertDialog.BUTTON_POSITIVE).performClick(); fixture.pump();
            assertTrue(fixture.events.isEmpty());
            fixture.owner = true; fixture.screen.confirmDownloadLiked();
            org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick(); fixture.pump();
            assertEquals(List.of("liked", "Скачивание понравившихся началось", "back"), fixture.events);
            assertTrue(fixture.callbacks.isEmpty());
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
