package org.familymusic.client;

import android.app.Application;
import android.graphics.Color;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.widget.SwitchCompat;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class SettingsViewsTest {
    private final Application context = RuntimeEnvironment.getApplication();
    private final SettingsViews views = new SettingsViews(context);

    @Test public void settingShowsSubtitleAndDelegatesClickOnlyOnce() {
        LinearLayout parent = new LinearLayout(context);
        int[] calls = {0};
        views.addSetting(parent, "Качество", "Оригинал", () -> calls[0]++);
        LinearLayout row = (LinearLayout) parent.getChildAt(0);
        assertEquals("Качество", ((TextView) row.getChildAt(0)).getText().toString());
        assertEquals("Оригинал   ›", ((TextView) row.getChildAt(1)).getText().toString());
        assertEquals(0, calls[0]);
        row.performClick();
        assertEquals(1, calls[0]);
    }

    @Test public void toggleInitializationDoesNotPersistAndBothControlsDelegateChanges() {
        LinearLayout parent = new LinearLayout(context);
        List<Boolean> values = new ArrayList<>();
        views.addToggle(parent, "Кэш", "Только Wi-Fi", true, values::add);
        LinearLayout row = (LinearLayout) parent.getChildAt(0);
        SwitchCompat toggle = (SwitchCompat) row.getChildAt(1);
        assertTrue(toggle.isChecked());
        assertTrue(values.isEmpty());
        row.performClick();
        assertEquals(List.of(false), values);
        toggle.performClick();
        assertEquals(List.of(false, true), values);
    }

    @Test public void choicesPreserveSelectedStyleAndOriginalIndices() {
        List<Integer> selected = new ArrayList<>();
        LinearLayout list = (LinearLayout) views.choices(new String[]{"A", "B", "C"}, 1,
                text -> { Button button = new Button(context); button.setText(text); return button; }, selected::add);
        assertEquals(3, list.getChildCount());
        Button active = (Button) list.getChildAt(1);
        assertEquals("✓   B", active.getText().toString());
        assertEquals(Color.rgb(255, 77, 115), active.getCurrentTextColor());
        assertTrue(selected.isEmpty());
        list.getChildAt(2).performClick();
        active.performClick();
        assertEquals(List.of(2, 1), selected);
    }

    @Test public void missingSelectionDoesNotMarkFirstChoiceAndEmptyListIsAllowed() {
        LinearLayout list = (LinearLayout) views.choices(new String[]{"A"}, -1,
                text -> { Button button = new Button(context); button.setText(text); return button; }, index -> fail());
        assertFalse(((Button) list.getChildAt(0)).getText().toString().contains("✓"));
        LinearLayout empty = (LinearLayout) views.choices(new String[0], 0,
                text -> { throw new AssertionError(); }, index -> fail());
        assertEquals(0, empty.getChildCount());
    }
}
