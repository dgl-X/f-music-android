package org.familymusic.client;

import android.app.Application;
import android.text.InputType;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class ProblemReportFormTest {
    private ProblemReportForm form() {
        return new ProblemReportForm(RuntimeEnvironment.getApplication());
    }

    @Test public void blankDescriptionIsRejectedWithVisibleError() {
        ProblemReportForm form = form();
        form.description.setText("  \n  ");
        assertNull(form.validatedDescription());
        assertEquals("Добавьте описание", form.description.getError().toString());
    }

    @Test public void descriptionIsTrimmedWithoutLosingInternalLineBreaks() {
        ProblemReportForm form = form();
        form.description.setText("  Переключил трек\nПропала перемотка  ");
        assertEquals("Переключил трек\nПропала перемотка", form.validatedDescription());
        assertNull(form.description.getError());
    }

    @Test public void serverFailureIsShownAndEnteredDescriptionRemainsAvailable() {
        ProblemReportForm form = form();
        form.description.setText("Описание");
        form.showError("Нет сети");
        assertEquals("Нет сети", form.description.getError().toString());
        assertEquals("Описание", form.validatedDescription());
        assertEquals(5, form.description.getMinLines());
        assertEquals(9, form.description.getMaxLines());
        assertTrue((form.description.getInputType() & InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0);
    }
}
