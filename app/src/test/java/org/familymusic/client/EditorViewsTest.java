package org.familymusic.client;

import android.app.Application;
import android.text.InputType;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class EditorViewsTest {
    private final Application context = RuntimeEnvironment.getApplication();

    private EditorViews views() {
        return new EditorViews(context, (hint, password) -> {
            EditText field = new EditText(context);
            field.setHint(hint);
            return field;
        }, this::button, this::button);
    }

    private Button button(String text) {
        Button button = new Button(context);
        button.setText(text);
        return button;
    }

    @Test public void playlistKeepsInitialTitleAndCallerOwnsActions() {
        EditorViews.Playlist page = views().playlist("Переименовать", "Старое название");
        assertEquals("Старое название", page.title.getText().toString());
        assertEquals("Название плейлиста", page.title.getHint().toString());
        assertEquals("Сохранить", page.save.getText().toString());
        assertFalse(page.save.hasOnClickListeners());
        assertFalse(page.close.hasOnClickListeners());
        assertSame(page.screen, page.title.getParent());
    }

    @Test public void editorHeadersGiveTitleSpaceWithoutAnEmptySpacer() {
        EditorViews.Playlist page = views().playlist("Новый плейлист", "");
        ViewGroup top = (ViewGroup) page.screen.getChildAt(0);
        assertSame(page.close, top.getChildAt(0));
        assertEquals(2, top.getChildCount());
        assertEquals(1f, ((LinearLayout.LayoutParams) top.getChildAt(1).getLayoutParams()).weight, 0f);
    }

    @Test public void tagsPreserveFieldOrderAndAllMetadata() throws Exception {
        Track track = new Track(new JSONObject().put("id", "fixture").put("title", "Название")
                .put("artist", "Исполнитель").put("album", "Альбом").put("genre", "Жанр").put("year", 2024));
        EditorViews.Tags page = views().tags(track);
        assertEquals("Название", page.title.getText().toString());
        assertEquals("Исполнитель", page.artist.getText().toString());
        assertEquals("Альбом", page.album.getText().toString());
        assertEquals("Жанр", page.genre.getText().toString());
        assertEquals("2024", page.year.getText().toString());
        ScrollView scroll = (ScrollView) page.screen.getChildAt(1);
        ViewGroup form = (ViewGroup) scroll.getChildAt(0);
        EditText[] fields = {page.title, page.artist, page.album, page.genre, page.year};
        for (int i = 0; i < fields.length; i++) assertSame(fields[i], form.getChildAt(i));
        assertEquals(InputType.TYPE_CLASS_NUMBER, page.year.getInputType() & InputType.TYPE_MASK_CLASS);
    }

    @Test public void editingFormDoesNotMutateTrackBeforeSuccessfulRequest() throws Exception {
        Track track = new Track(new JSONObject().put("id", "fixture").put("title", "Исходное"));
        track.year = null;
        EditorViews.Tags page = views().tags(track);
        assertEquals("", page.year.getText().toString());
        page.title.setText("Изменённое");
        page.year.setText("2025");
        assertEquals("Исходное", track.title);
        assertNull(track.year);
    }
    @Test @Config(qualifiers="xxhdpi")
    public void playlistFieldUsesOneDensityConversionAndCanGrowWithFont() {
        EditorViews.Playlist page = views().playlist("Новый плейлист", "");
        float density = context.getResources().getDisplayMetrics().density;
        LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) page.title.getLayoutParams();
        assertEquals(Math.round(20 * density), params.topMargin);
        assertEquals(ViewGroup.LayoutParams.WRAP_CONTENT, params.height);
        assertTrue(page.title.getMinHeight() >= Math.round(54 * density));
    }

}
