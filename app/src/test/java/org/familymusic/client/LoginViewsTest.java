package org.familymusic.client;

import android.app.Application;
import android.text.InputType;
import android.view.inputmethod.EditorInfo;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class LoginViewsTest {
    private LoginViews.Page page() {
        return new LoginViews(RuntimeEnvironment.getApplication()).create("https://music.example.com");
    }

    @Test public void formUsesProvidedOriginWithoutPrefillingCredentials() {
        LoginViews.Page page = page();
        assertEquals("https://music.example.com", page.server.getText().toString());
        assertEquals(page.server.length(), page.server.getSelectionStart());
        assertEquals("", page.username.getText().toString());
        assertEquals("", page.password.getText().toString());
        assertEquals("", page.error.getText().toString());
        assertTrue(page.login.isEnabled());
    }

    @Test public void keyboardAndPasswordInputTypesArePreserved() {
        LoginViews.Page page = page();
        assertEquals(InputType.TYPE_TEXT_VARIATION_URI,
                page.server.getInputType() & InputType.TYPE_MASK_VARIATION);
        assertEquals(InputType.TYPE_TEXT_VARIATION_PASSWORD,
                page.password.getInputType() & InputType.TYPE_MASK_VARIATION);
        assertEquals(EditorInfo.IME_ACTION_NEXT, page.server.getImeOptions());
        assertEquals(EditorInfo.IME_ACTION_NEXT, page.username.getImeOptions());
        assertEquals(EditorInfo.IME_ACTION_DONE, page.password.getImeOptions());
    }

    @Test public void keyboardSubmitDelegatesToCallerLoginAction() {
        LoginViews.Page page = page();
        int[] calls = {0};
        page.login.setOnClickListener(view -> calls[0]++);
        page.password.onEditorAction(EditorInfo.IME_ACTION_NEXT);
        assertEquals(0, calls[0]);
        page.password.onEditorAction(EditorInfo.IME_ACTION_DONE);
        assertEquals(1, calls[0]);
        page.login.performClick();
        assertEquals(2, calls[0]);
    }
}
