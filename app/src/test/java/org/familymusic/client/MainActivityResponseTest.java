package org.familymusic.client;

import android.app.Application;
import android.content.Context;
import android.os.Looper;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class MainActivityResponseTest {
    private MainActivity screen() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        context.getSharedPreferences("session", Context.MODE_PRIVATE).edit()
                .putString("cookie", "music_session=first").commit();
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).get();
        java.lang.reflect.Field field = MainActivity.class.getDeclaredField("api");
        field.setAccessible(true);
        field.set(activity, new ApiClient(context));
        return activity;
    }

    @Test public void currentResponseIsApplied() throws Exception {
        MainActivity activity = screen();
        int[] applied = {0};
        MainActivity.UiCallback callback = activity.new UiCallback() {
            @Override void ok(JSONObject json) { applied[0]++; }
            @Override void fail(String message) { fail(); }
            private void fail() { throw new AssertionError("Unexpected failure"); }
        };
        callback.success(new JSONObject());
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertEquals(1, applied[0]);
    }

    @Test public void previousSessionSuccessAndUnauthorizedCannotAffectNewLogin() throws Exception {
        MainActivity activity = screen();
        int[] applied = {0};
        MainActivity.UiCallback callback = activity.new UiCallback() {
            @Override void ok(JSONObject json) { applied[0]++; }
            @Override void fail(String message) { applied[0]++; }
        };
        Context context = RuntimeEnvironment.getApplication();
        context.getSharedPreferences("session", Context.MODE_PRIVATE).edit()
                .putString("cookie", "music_session=second").commit();
        callback.success(new JSONObject());
        callback.failure(401, "Expired");
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertEquals(0, applied[0]);
        assertEquals("music_session=second", new ApiClient(context).cookie());
    }

    @Test public void invalidatedViewAlsoDropsUnauthorizedResponses() throws Exception {
        MainActivity activity = screen();
        boolean[] current = {true};
        MainActivity.UiCallback callback = activity.new UiCallback() {
            @Override boolean acceptsResponse() { return super.acceptsResponse() && current[0]; }
            @Override void ok(JSONObject json) { throw new AssertionError("Stale success"); }
            @Override void fail(String message) { throw new AssertionError("Stale error"); }
        };
        current[0] = false;
        callback.success(new JSONObject());
        callback.failure(401, "Expired");
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertEquals("music_session=first", new ApiClient(RuntimeEnvironment.getApplication()).cookie());
    }

    @Test public void finishingActivityDropsResponses() throws Exception {
        MainActivity activity = screen();
        MainActivity.UiCallback callback = activity.new UiCallback() {
            @Override void ok(JSONObject json) { throw new AssertionError("Closed screen"); }
            @Override void fail(String message) { throw new AssertionError("Closed screen"); }
        };
        activity.finish();
        callback.success(new JSONObject());
        callback.failure("Network error");
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }

    @Test public void sessionIsCheckedAtUiDeliveryNotOnlyNetworkCompletion() throws Exception {
        MainActivity activity = screen();
        MainActivity.UiCallback callback = activity.new UiCallback() {
            @Override void ok(JSONObject json) { throw new AssertionError("Queued stale response"); }
            @Override void fail(String message) { throw new AssertionError("Queued stale error"); }
        };
        Thread network = new Thread(() -> callback.success(new JSONObject()));
        network.start(); network.join();
        RuntimeEnvironment.getApplication().getSharedPreferences("session", Context.MODE_PRIVATE)
                .edit().putString("cookie", "music_session=second").commit();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }

    @Test public void loginCanApplyItsNewCookie() throws Exception {
        MainActivity activity = screen();
        int[] applied = {0};
        MainActivity.UiCallback callback = activity.new UiCallback(true) {
            @Override void ok(JSONObject json) { applied[0]++; }
            @Override void fail(String message) { throw new AssertionError(message); }
        };
        RuntimeEnvironment.getApplication().getSharedPreferences("session", Context.MODE_PRIVATE)
                .edit().putString("cookie", "music_session=second").commit();
        callback.success(new JSONObject());
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertEquals(1, applied[0]);
    }

    @Test public void logoutCanApplyClearedCookie() throws Exception {
        MainActivity activity = screen(); int[] applied = {0};
        MainActivity.UiCallback callback = activity.new UiCallback(true) {
            @Override void ok(JSONObject json) { applied[0]++; }
            @Override void fail(String message) { throw new AssertionError(message); }
        };
        RuntimeEnvironment.getApplication().getSharedPreferences("session", Context.MODE_PRIVATE)
                .edit().remove("cookie").commit();
        callback.success(new JSONObject()); Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertEquals(1, applied[0]);
    }

    @Test public void queuedLogoutCannotClearAnotherLogin() throws Exception {
        MainActivity activity = screen();
        MainActivity.UiCallback callback = activity.new UiCallback(true) {
            @Override void ok(JSONObject json) { throw new AssertionError("Old logout reached new account"); }
            @Override void fail(String message) { throw new AssertionError(message); }
        };
        android.content.SharedPreferences prefs = RuntimeEnvironment.getApplication().getSharedPreferences("session", Context.MODE_PRIVATE);
        prefs.edit().remove("cookie").commit();
        Thread network = new Thread(() -> callback.success(new JSONObject())); network.start(); network.join();
        prefs.edit().putString("cookie", "music_session=second").commit();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }

    @Test public void logoutUsesValidatedTransportCookieNotCurrentAccount() throws Exception {
        MainActivity activity = screen();
        MainActivity.UiCallback callback = activity.new UiCallback(true) {
            @Override void ok(JSONObject json) { throw new AssertionError("Wrong logout session"); }
            @Override void fail(String message) { throw new AssertionError(message); }
        };
        RuntimeEnvironment.getApplication().getSharedPreferences("session", Context.MODE_PRIVATE)
                .edit().putString("cookie", "music_session=second").commit();
        callback.success(new JSONObject(), new ApiClient(RuntimeEnvironment.getApplication()).origin(), "");
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }
}
