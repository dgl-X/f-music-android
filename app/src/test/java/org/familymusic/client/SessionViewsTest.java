package org.familymusic.client;

import android.app.Application;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class SessionViewsTest {
    private final Application context = RuntimeEnvironment.getApplication();
    private Button button(String text) { Button view = new Button(context); view.setText(text); return view; }
    private SessionViews views() { return new SessionViews(context, this::button, this::button); }
    private JSONObject session(String id, boolean current) throws Exception {
        return new JSONObject().put("id", id).put("current", current).put("device_name", id)
                .put("last_seen_at", "2026-01-02T03:04:05Z");
    }

    @Test public void emptyHistoryReplacesLoadingWithoutRevokeControls() {
        LinearLayout content = new LinearLayout(context);
        content.addView(new View(context));
        views().bind(content, new JSONObject(), item -> fail(), () -> fail());
        assertEquals(1, content.getChildCount());
        assertTrue(((TextView) content.getChildAt(0)).getText().toString().startsWith("0 активных входов"));
    }

    @Test public void currentSessionIsMarkedAndDelegatesExactItemWithoutRevokingItself() throws Exception {
        LinearLayout content = new LinearLayout(context);
        JSONObject item = session("phone", true);
        List<JSONObject> selected = new ArrayList<>();
        views().bind(content, new JSONObject().put("items", new JSONArray().put(item)), selected::add, () -> fail());
        assertTrue(selected.isEmpty());
        LinearLayout card = (LinearLayout) content.getChildAt(1);
        assertEquals("●  phone", ((TextView) card.getChildAt(0)).getText().toString());
        assertTrue(((TextView) card.getChildAt(1)).getText().toString().endsWith("это устройство"));
        assertEquals("Активность: 2026-01-02 03:04", ((TextView) card.getChildAt(2)).getText().toString());
        Button revoke = (Button) card.getChildAt(3);
        assertEquals("Выйти на этом устройстве", revoke.getText().toString());
        revoke.performClick();
        assertSame(item, selected.get(0));
        assertEquals(2, content.getChildCount());
    }

    @Test public void otherSessionAndBulkActionHaveSeparateCallbacks() throws Exception {
        LinearLayout content = new LinearLayout(context);
        JSONObject other = session("browser", false).put("ip_address", "fixture-address");
        List<JSONObject> selected = new ArrayList<>(); int[] bulk = {0};
        views().bind(content, new JSONObject().put("items", new JSONArray().put(session("phone", true)).put(other)),
                selected::add, () -> bulk[0]++);
        ViewGroup card = (ViewGroup) content.getChildAt(2);
        assertEquals("IP: fixture-address", ((TextView) card.getChildAt(3)).getText().toString());
        ((Button) card.getChildAt(4)).performClick();
        assertSame(other, selected.get(0));
        assertEquals(0, bulk[0]);
        content.getChildAt(3).performClick();
        assertEquals(1, bulk[0]);
        assertEquals(1, selected.size());
    }

    @Test public void rebindingDoesNotRetainOldCardsOrBulkButton() throws Exception {
        LinearLayout content = new LinearLayout(context);
        SessionViews views = views();
        views.bind(content, new JSONObject().put("items", new JSONArray().put(session("a", true)).put(session("b", false))),
                item -> fail(), () -> fail());
        views.bind(content, new JSONObject(), item -> fail(), () -> fail());
        assertEquals(1, content.getChildCount());
    }

    @Test public void blankDeviceNamesHaveAnAccessibleFallbackAndActionsCanGrow() throws Exception {
        LinearLayout content = new LinearLayout(context);
        views().bind(content, new JSONObject().put("items", new JSONArray().put(session("   ", true))), item -> {}, () -> {});
        ViewGroup card = (ViewGroup) content.getChildAt(1);
        assertEquals("●  Неизвестное устройство", ((TextView) card.getChildAt(0)).getText().toString());
        Button revoke = (Button) card.getChildAt(3);
        assertEquals(-2, revoke.getLayoutParams().height);
        assertTrue(revoke.getMinHeight() >= Math.round(48 * context.getResources().getDisplayMetrics().density));
    }

}
