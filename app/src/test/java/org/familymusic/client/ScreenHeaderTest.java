package org.familymusic.client;

import android.app.Application;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(sdk = 28, application = Application.class, qualifiers = "w320dp-h640dp")
public class ScreenHeaderTest {
    @Test public void longTitleWrapsWithoutCoveringBackOrAction() {
        Application context = RuntimeEnvironment.getApplication();
        LinearLayout row = new LinearLayout(context);
        Button back = new Button(context), action = new Button(context);
        action.setText("Стоп");
        TextView title = new TextView(context);
        title.setText("Настройки воспроизведения и сохранения музыки");
        int[] calls = {0};
        back.setOnClickListener(v -> calls[0]++);
        ScreenHeader.bind(row, back, title, action);
        float density = context.getResources().getDisplayMetrics().density;
        int width = Math.round(288 * density);
        row.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        row.layout(0, 0, width, row.getMeasuredHeight());
        assertTrue(title.getLineCount() > 1);
        assertTrue(title.getLeft() > back.getRight());
        assertTrue(title.getRight() < action.getLeft());
        assertTrue(action.getRight() <= width);
        assertEquals("Назад", back.getContentDescription());
        back.performClick();
        assertEquals(1, calls[0]);
    }
}
