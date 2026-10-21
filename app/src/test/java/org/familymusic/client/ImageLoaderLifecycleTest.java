package org.familymusic.client;

import android.app.Application;
import android.content.Context;
import android.widget.ImageView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class ImageLoaderLifecycleTest {
    @Test public void coverCacheKeysAndOriginArePinnedToTheirServer()throws Exception{
        Context context=RuntimeEnvironment.getApplication();ApiClient api=new ApiClient(context);
        api.setOrigin("https://one.example.com");ImageLoader first=new ImageLoader(context);
        api.setOrigin("https://two.example.com");ImageLoader second=new ImageLoader(context);
        var file=ImageLoader.class.getDeclaredMethod("cacheFile",String.class);file.setAccessible(true);
        var origin=ImageLoader.class.getDeclaredField("origin");origin.setAccessible(true);
        try{
            assertNotEquals(file.invoke(first,"/api/v1/tracks/example/cover"),file.invoke(second,"/api/v1/tracks/example/cover"));
            assertEquals("https://one.example.com",origin.get(first));assertEquals("https://two.example.com",origin.get(second));
        }finally{first.close();second.close();api.close();}
    }
    @Test public void closedLoaderDoesNotModifyNewTargetsAndShutsDownExecutor()throws Exception{
        Context context=RuntimeEnvironment.getApplication();ImageLoader images=new ImageLoader(context);images.close();images.close();
        ImageView target=new ImageView(context);target.setTag("new-owner");images.load("/api/v1/tracks/example/cover",target);
        assertEquals("new-owner",target.getTag());var field=ImageLoader.class.getDeclaredField("executor");field.setAccessible(true);
        assertTrue(((java.util.concurrent.ExecutorService)field.get(images)).isShutdown());
    }
    @Test public void offlineOwnerCanFinishWithoutDiscardingQueuedWork()throws Exception{
        OfflineStore offline=new OfflineStore(RuntimeEnvironment.getApplication());
        var field=OfflineStore.class.getDeclaredField("executor");field.setAccessible(true);
        var executor=(java.util.concurrent.ExecutorService)field.get(offline);var release=new java.util.concurrent.CountDownLatch(1);
        var work=executor.submit(()->{if(!release.await(5,java.util.concurrent.TimeUnit.SECONDS))throw new AssertionError("Owner did not release work");return 42;});
        offline.finish();assertTrue(executor.isShutdown());release.countDown();
        assertEquals(Integer.valueOf(42),work.get(5,java.util.concurrent.TimeUnit.SECONDS));
        assertTrue(executor.awaitTermination(5,java.util.concurrent.TimeUnit.SECONDS));
    }
}
