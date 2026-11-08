package org.familymusic.client;

import android.app.Application;
import android.content.Context;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class UploadOwnerTest {
    @Test public void savedUploadAndResumeIdentityAreSeparateForEachServerAndSession() {
        Context context=RuntimeEnvironment.getApplication();
        UploadOwner first=new UploadOwner("https://music.example.com","session-a");
        first.state(context).edit().putString("uri","content://fixture/audio").putString("upload_id","abc-def").commit();
        UploadOwner restart=new UploadOwner(first.origin,first.cookie);
        assertEquals("abc-def",restart.state(context).getString("upload_id",""));assertTrue(first.matches(restart));
        for(UploadOwner other:new UploadOwner[]{new UploadOwner("https://other.example.com",first.cookie),new UploadOwner(first.origin,"session-b")}) {
            assertFalse(first.matches(other));assertNotEquals(first.fingerprint,other.fingerprint);
            assertEquals("",other.state(context).getString("upload_id",""));
        }
        assertFalse(first.fingerprint.contains(first.cookie));assertFalse(first.fingerprint.contains("example"));
        assertFalse(new UploadOwner(first.origin,"").matches(new UploadOwner(first.origin,"")));
    }
    @Test public void startupDoesNotAutomaticallyResumePausedOrFailedUploads() {
        Context context=RuntimeEnvironment.getApplication();
        ApiClient.ORIGIN="https://music.example.com";
        context.getSharedPreferences("session",0).edit().putString("cookie","session-a").commit();
        for(String state:new String[]{"paused","failed","done",""}) {
            UploadService.stateForSession(context).edit().putString("status",state).putString("uri","content://fixture/audio").commit();
            UploadService.resumePending(context);
            assertNull(org.robolectric.Shadows.shadowOf(RuntimeEnvironment.getApplication()).getNextStartedService());
        }
    }
}
