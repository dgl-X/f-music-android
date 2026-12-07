package org.familymusic.client;

import android.app.Application;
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
        assertEquals("Качество", ((TextView) ((LinearLayout) row.getChildAt(0)).getChildAt(0)).getText().toString());
        assertEquals("Оригинал", ((TextView) ((LinearLayout) row.getChildAt(0)).getChildAt(1)).getText().toString());
        assertEquals("›", ((TextView) row.getChildAt(1)).getText().toString());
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
        LinearLayout list = (LinearLayout) ((android.widget.ScrollView) views.choices(new String[]{"A", "B", "C"}, 1,
                text -> { Button button = new Button(context); button.setText(text); return button; }, selected::add)).getChildAt(0);
        assertEquals(3, list.getChildCount());
        Button active = (Button) list.getChildAt(1);
        assertEquals("✓   B", active.getText().toString());
        assertEquals(context.getColor(R.color.signal_accent), active.getCurrentTextColor());
        assertTrue(selected.isEmpty());
        list.getChildAt(2).performClick();
        active.performClick();
        assertEquals(List.of(2, 1), selected);
    }

    @Test public void missingSelectionDoesNotMarkFirstChoiceAndEmptyListIsAllowed() {
        LinearLayout list = (LinearLayout) ((android.widget.ScrollView) views.choices(new String[]{"A"}, -1,
                text -> { Button button = new Button(context); button.setText(text); return button; }, index -> fail())).getChildAt(0);
        assertFalse(((Button) list.getChildAt(0)).getText().toString().contains("✓"));
        LinearLayout empty = (LinearLayout) ((android.widget.ScrollView) views.choices(new String[0], 0,
                text -> { throw new AssertionError(); }, index -> fail())).getChildAt(0);
        assertEquals(0, empty.getChildCount());
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void longSettingChoicesGrowWithLargeTextAndKeepTheirSelection() {
        LinearLayout list = (LinearLayout) ((android.widget.ScrollView) views.choices(
                new String[]{"После полного прослушивания понравившегося трека"}, 0,
                text -> { Button button = new Button(context); button.setText(text); return button; }, index -> {})).getChildAt(0);
        Button choice = (Button) list.getChildAt(0);
        choice.setTextSize(28);
        int width = Math.round(260 * context.getResources().getDisplayMetrics().density);
        list.measure(android.view.View.MeasureSpec.makeMeasureSpec(width, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED));
        list.layout(0, 0, width, list.getMeasuredHeight());
        assertEquals(-2, choice.getLayoutParams().height);
        assertTrue(choice.getLayout().getLineCount() > 1);
        assertTrue(choice.getHeight() >= choice.getLayout().getHeight()
                + choice.getCompoundPaddingTop() + choice.getCompoundPaddingBottom());
        assertTrue(choice.isSelected());
        assertTrue(choice.getContentDescription().toString().endsWith("выбрано"));
    }

}
