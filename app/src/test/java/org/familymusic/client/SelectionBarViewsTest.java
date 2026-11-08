package org.familymusic.client;

import android.view.View;
import android.widget.Button;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = android.app.Application.class)
public class SelectionBarViewsTest {
    @Test public void startsHiddenAndKeepsFourDistinctAccessibleActions() {
        var context = RuntimeEnvironment.getApplication();
        List<String> events = new ArrayList<>();
        SelectionBarViews page = new SelectionBarViews(context, text -> {
            Button button = new Button(context); button.setText(text); return button;
        }, () -> events.add("playlist"), () -> events.add("download"),
                () -> events.add("delete"), () -> events.add("cancel"));
        assertEquals(View.GONE, page.screen.getVisibility());
        assertEquals("Выбрано: 0", page.title.getText().toString());
        String[] descriptions = {"Добавить в плейлист", "Скачать", "Удалить", "Отменить выбор"};
        for (int index = 1; index <= 4; index++) {
            View action = page.screen.getChildAt(index);
            assertEquals(descriptions[index - 1], action.getContentDescription());
            action.performClick();
        }
        assertEquals(List.of("playlist", "download", "delete", "cancel"), events);
    }
}
