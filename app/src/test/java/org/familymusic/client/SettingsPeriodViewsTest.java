package org.familymusic.client;

import android.app.Application;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SettingsPeriodViewsTest {
    private final Application context = RuntimeEnvironment.getApplication();
    private LinearLayout row(List<String> selected) {
        return SettingsPeriodViews.create(context, new String[]{"7 дней", "30 дней", "Всё время"},
                new String[]{"7", "30", "all"}, "30", text -> {
                    Button button = new Button(context); button.setText(text); return button;
                }, selected::add);
    }

    @Test public void narrowRowKeepsPositiveGapsAndOriginalPeriodValues() {
        List<String> selected = new ArrayList<>();
        LinearLayout row = row(selected);
        int width = Math.round(260 * context.getResources().getDisplayMetrics().density);
        row.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        row.layout(0, 0, width, row.getMeasuredHeight());
        for (int i = 1; i < 3; i++) assertTrue(row.getChildAt(i).getLeft() > row.getChildAt(i - 1).getRight());
        assertTrue(selected.isEmpty());
        row.getChildAt(2).performClick();
        assertEquals(List.of("all"), selected);
    }

    @Test public void largeTextCanGrowButtonHeightInsteadOfClippingIntoFixedRow() {
        LinearLayout row = row(new ArrayList<>());
        int width = Math.round(260 * context.getResources().getDisplayMetrics().density);
        for (int i = 0; i < 3; i++) ((Button) row.getChildAt(i)).setTextSize(26);
        row.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        row.layout(0, 0, width, row.getMeasuredHeight());
        Button last = (Button) row.getChildAt(2);
        assertEquals(-2, last.getLayoutParams().height);
        assertTrue(last.getLayout().getLineCount() > 1);
        assertTrue(last.getHeight() >= last.getLayout().getHeight()
                + last.getCompoundPaddingTop() + last.getCompoundPaddingBottom());
    }
}
