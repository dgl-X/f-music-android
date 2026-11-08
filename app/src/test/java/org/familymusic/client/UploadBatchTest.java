package org.familymusic.client;

import android.app.Application;
import android.content.SharedPreferences;
import android.net.Uri;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28, application=Application.class)
public class UploadBatchTest {
    private SharedPreferences state() { return RuntimeEnvironment.getApplication().getSharedPreferences("batch-test", 0); }
    private Uri uri(String id) { return Uri.parse("content://fixture/" + id); }

    @Test public void recreatedReaderKeepsActiveFirstAndAllPendingInOrder() {
        SharedPreferences state = state();
        SharedPreferences.Editor edit = state.edit().clear().putString("uri", uri("a").toString()).putString("status", "active");
        UploadBatch.write(edit, Arrays.asList(uri("b"), uri("a"), uri("c"), uri("b")));
        assertTrue(edit.commit());
        assertEquals(Arrays.asList(uri("a"), uri("b"), uri("c")), UploadBatch.read(state()));
    }

    @Test public void completingActiveRetainsRemainingFilesAndTheirOrder() {
        SharedPreferences state = state();
        SharedPreferences.Editor edit = state.edit().clear().putString("uri", uri("a").toString()).putString("status", "active");
        UploadBatch.write(edit, Arrays.asList(uri("a"), uri("b"), uri("c"))); edit.commit();
        List<Uri> batch = UploadBatch.read(state); batch.remove(uri("a"));
        edit = state.edit().remove("uri").remove("upload_id"); UploadBatch.write(edit, batch); edit.commit();
        assertEquals(Arrays.asList(uri("b"), uri("c")), UploadBatch.read(state()));
    }

    @Test public void pausedAndFailedBatchesRemainRecoverableWithoutLosingActive() {
        for (String status : Arrays.asList("paused", "failed")) {
            SharedPreferences.Editor edit = state().edit().clear().putString("uri", uri("a").toString()).putString("status", status);
            UploadBatch.write(edit, Arrays.asList(uri("a"), uri("b"))); edit.commit();
            assertEquals(Arrays.asList(uri("a"), uri("b")), UploadBatch.read(state()));
        }
    }

    @Test public void legacyActiveIsRecoveredAndNonContentUrisAreIgnored() {
        state().edit().clear().putString("uri", uri("a").toString()).putString("batch_uris", "[\"https://example.com/file\",\"file:///tmp/file\"]").commit();
        assertEquals(Arrays.asList(uri("a")), UploadBatch.read(state()));
        state().edit().putString("batch_uris", "broken").commit();
        assertEquals(Arrays.asList(uri("a")), UploadBatch.read(state()));
    }

    @Test public void batchProgressCountsCompletedRemovedAndCurrentFraction() {
        var edit = state().edit().clear().putString("uri", uri("c").toString()).putString("status", "active")
                .putInt("batch_total", 4).putInt("batch_done", 1).putInt("batch_removed", 1).putInt("progress", 50);
        UploadBatch.write(edit, Arrays.asList(uri("c"), uri("d"))); edit.commit();
        assertEquals(4, UploadBatch.total(state())); assertEquals(62, UploadBatch.progress(state()));
        assertTrue(UploadBatch.summary(state()).contains("осталось 2"));
        state().edit().remove("uri").putInt("progress", 100).commit();
        assertEquals(50, UploadBatch.progress(state()));
    }
}
