package org.familymusic.client;
import android.app.Application;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class TrackTitleTest {
    @Test public void remixUsesMutedSuffixWithoutChangingTheOriginalName() {
        String title="Trava u Doma (Geoffrey Day Remix)";
        CharSequence result=TrackTitle.format(title,0xffaaaaaa);
        assertEquals("Trava u Doma Geoffrey Day Remix",result.toString());
        assertEquals("Trava u Doma (Geoffrey Day Remix)",title);
        Spanned spans=(Spanned)result;
        ForegroundColorSpan[] colors=spans.getSpans(0,result.length(),ForegroundColorSpan.class);
        assertEquals(1,colors.length);assertEquals(13,spans.getSpanStart(colors[0]));
    }
    @Test public void ordinaryBracketedWordsRemainPartOfTheTitle() {
        assertEquals("Song (Part 2)",TrackTitle.format("Song (Part 2)",0).toString());
        assertEquals("Песня из фильма Кино",TrackTitle.format("Песня (из фильма Кино)",0).toString());
    }
}
