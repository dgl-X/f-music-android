package org.familymusic.client;

import android.app.Activity;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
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
public class ConnectTrackSelectionTest {
    private static final class Requests implements ConnectApi {
        final List<JSONObject> bodies = new ArrayList<>();
        public String origin() { return "https://music.example.com"; }
        public String cookie() { return "test-session"; }
        public void get(String path, ApiClient.Callback callback) { fail("Unexpected GET"); }
        public void put(String path, JSONObject body, ApiClient.Callback callback) { fail("Unexpected PUT"); }
        public void post(String path, JSONObject body, ApiClient.Callback callback) {
            assertEquals("/connect/transfer", path); bodies.add(body);
        }
    }

    @Test public void selectingExistingTrackKeepsWebOwnerAndRemoteQueue() throws Exception { checkSelection(false); }
    @Test public void replacingCollectionKeepsWebOwnerAndIncludesEveryTrack() throws Exception { checkSelection(true); }

    private void checkSelection(boolean replace) throws Exception {
        var lifecycle = Robolectric.buildActivity(Activity.class).setup();
        Activity activity = lifecycle.get();
        Requests requests = new Requests();
        ApiClient api = new ApiClient(activity);
        ConnectSection connect = new ConnectSection(activity, null);
        connect.connectManager = new ConnectManager(activity, requests, null, () -> null);
        connect.connectState = new JSONObject().put("active_device_id", "web-device").put("playback_epoch", 12)
                .put("queue_source", "Мне нравится").put("queue", new JSONArray().put("first").put("second"))
                .put("shuffle", true).put("repeat_mode", "all");
        PlaybackSection.Host host = (PlaybackSection.Host) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{PlaybackSection.Host.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "connectRemoteActive", "uiAlive" -> true;
                    case "showingLogin" -> false;
                    case "currentQueueSource" -> "Мне нравится";
                    case "connectSection" -> connect;
                    case "api" -> api;
                    default -> throw new AssertionError("Unexpected host call: " + method.getName());
                });
        PlaybackSection playback = new PlaybackSection(activity, host);
        Track first = new Track(new JSONObject().put("id", "first").put("title", "First"));
        Track second = new Track(new JSONObject().put("id", "second").put("title", "Second"));
        try {
            QueuePreparationGuard guard = new QueuePreparationGuard(null, api.origin(), api.cookie(), 0, "web-device", 12);
            assertTrue(playback.acceptsQueuePreparation(guard));
            connect.connectState.put("playback_epoch", 13);
            assertFalse(playback.acceptsQueuePreparation(guard));
            connect.connectState.put("playback_epoch", 12);
            // Remote control must not depend on a local MediaController connection.
            if (replace) playback.startQueue(List.of(first, second), 0, second, true, "Альбом", true);
            else playback.play(second, 1);
            assertFalse(playback.acceptsQueuePreparation(guard));
            assertEquals(1, requests.bodies.size());
            JSONObject body = requests.bodies.get(0), state = body.getJSONObject("state");
            assertEquals("web-device", body.getString("target_device_id"));
            assertNotEquals(connect.connectManager.deviceId(), body.getString("target_device_id"));
            assertEquals("second", state.getString("track_id")); assertEquals(0, state.getInt("position_seconds"));
            assertTrue(state.getBoolean("playing")); assertTrue(state.getBoolean("shuffle"));
            assertEquals("all", state.getString("repeat_mode"));
            assertEquals(List.of("first", "second"), List.of(state.getJSONArray("queue").getString(0), state.getJSONArray("queue").getString(1)));
            if (replace) {
                JSONArray order = state.getJSONArray("shuffle_order");
                assertEquals(2, order.length()); assertEquals("second", order.getString(0));
                assertEquals("first", order.getString(1));
                assertEquals(0, state.getJSONArray("playback_history").length());
            }
            assertEquals(replace ? "Альбом" : "Мне нравится", state.getString("queue_source"));
        } finally { playback.queueTrackPreparation.close(); lifecycle.pause().stop().destroy(); }
    }
}
