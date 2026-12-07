package org.familymusic.client;

import android.app.Application;
import android.content.Context;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class ServerStorageScopeTest {
    private static final String A="https://an.example.com", B="https://c0.example.com";
    private Context context;
    @Before public void setup() {
        context=RuntimeEnvironment.getApplication();
        context.getSharedPreferences("media_storage_scopes",0).edit().clear().commit();
        context.getSharedPreferences("session",0).edit().clear().putString("server_origin",A).commit();
        ApiClient.initialize(context);
    }
    private Track track(String title)throws Exception {
        return new Track(new JSONObject().put("id","same-id").put("title",title).put("artist","Artist"));
    }
    private void seed(OfflineStore store,String title)throws Exception {
        File file=new File(store.uri("same-id").getPath());
        Files.write(file.toPath(), title.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        var save=OfflineStore.class.getDeclaredMethod("saveMetadata",Track.class);save.setAccessible(true);save.invoke(store,track(title));
    }
    @Test public void legacyDownloadsStayOnTheirOriginalServerAndClearDoesNotCrossServers()throws Exception {
        OfflineStore first=new OfflineStore(context);
        assertEquals(new File(context.getFilesDir(),"offline/same-id.audio").getPath(),first.uri("same-id").getPath());
        try {
            seed(first,"First");first.saveCover("same-id",new byte[]{1,2,3});
            ApiClient.ORIGIN=B;
            OfflineStore second=new OfflineStore(context);
            try {
                assertFalse(second.contains("same-id"));assertFalse(second.hasTracks());assertEquals("",second.cover("same-id"));
                assertNotEquals(first.uri("same-id"),second.uri("same-id"));
                seed(second,"Second");
                assertEquals("First",first.all().get(0).title);assertEquals("Second",second.all().get(0).title);
                second.clearAll();assertTrue(first.contains("same-id"));assertFalse(second.contains("same-id"));
                ApiClient.ORIGIN=A;
                OfflineStore reopened=new OfflineStore(context);
                try {assertTrue(reopened.contains("same-id"));assertEquals(first.uri("same-id"),reopened.uri("same-id"));}
                finally {reopened.finish();}
            } finally {second.finish();}
        } finally {first.finish();}
    }
    @Test public void cacheKeysSeparateOriginsEvenWithAJavaHashCollision() {
        assertEquals(A.hashCode(),B.hashCode());
        String first=PlaybackCache.key(A,"same-id","original");
        ApiClient.ORIGIN=B;
        assertNotEquals(first,PlaybackCache.key("same-id","original"));
        assertEquals(first,PlaybackCache.key(A,"same-id","original"));
        assertEquals("stream-v3:"+Integer.toHexString(A.hashCode())+":same-id:original",first);
        assertTrue(PlaybackCache.key(B,"same-id","original").contains("server-"));
        String third="https://ao.example.com",fourth="https://c1.example.com";
        assertEquals(third.hashCode(),fourth.hashCode());
        assertNotEquals(PlaybackCache.key(third,"same-id","original"),PlaybackCache.key(fourth,"same-id","original"));
    }
    @Test public void upgradeKeepsLegacyFileBytesAndMetadataWithoutRewritingThem()throws Exception {
        File directory=new File(context.getFilesDir(),"offline");directory.mkdirs();
        File original=new File(directory,"same-id.audio");
        byte[] bytes={10,20,30,40};Files.write(original.toPath(),bytes);
        String metadata=new JSONObject().put("same-id",track("Before upgrade").toJson()).toString();
        context.getSharedPreferences("offline_music",0).edit().putString("tracks",metadata).commit();
        OfflineStore upgraded=new OfflineStore(context);
        try {
            assertTrue(upgraded.contains("same-id"));
            assertEquals("Before upgrade",upgraded.all().get(0).title);
            assertArrayEquals(bytes,Files.readAllBytes(original.toPath()));
            assertEquals(metadata,context.getSharedPreferences("offline_music",0).getString("tracks",""));
        } finally {upgraded.finish();}
    }
    @Test public void changingAddressBeforeOpeningOfflineDoesNotClaimLegacyFilesForNewServer()throws Exception {
        ApiClient api=new ApiClient(context);
        try {
            api.setOrigin(B);
            OfflineStore second=new OfflineStore(context);
            try {
                assertTrue(second.uri("same-id").getPath().contains("offline_server_"));
                assertFalse(new ServerStorageScope(context,A).suffix.length()>0);
            } finally {second.finish();}
        } finally {api.close();}
    }
    @Test public void bulkDownloadProgressDoesNotAppearOnAnotherServer() {
        LikedDownloadService.stateForServer(context).edit().putString("message","First server progress").commit();
        ApiClient.ORIGIN=B;
        assertEquals("",LikedDownloadService.stateForServer(context).getString("message",""));
        ApiClient.ORIGIN=A;
        assertEquals("First server progress",LikedDownloadService.stateForServer(context).getString("message",""));
    }
    private void drainCatalog()throws Exception {
        var writer=SmartCacheCatalog.class.getDeclaredField("WRITER");writer.setAccessible(true);
        ((ExecutorService)writer.get(null)).submit(()->{}).get(5,TimeUnit.SECONDS);
    }
    @Test public void delayedCatalogWritesKeepTheirServerAndClearDoesNotCrossServers()throws Exception {
        SmartCacheCatalog first=new SmartCacheCatalog(context);
        first.remember(track("First"),"original");
        ApiClient.ORIGIN=B;
        SmartCacheCatalog second=new SmartCacheCatalog(context);
        drainCatalog();assertTrue(first.hasEntries());assertFalse(second.hasEntries());
        second.remember(track("Second"),"original");drainCatalog();assertTrue(second.hasEntries());
        first.clear();assertFalse(first.hasEntries());assertTrue(second.hasEntries());
        assertFalse(context.getSharedPreferences("smart_cache_catalog",0).getString("items","").contains("Second"));
    }
    @Test public void queuedDownloadCannotStartAgainstTheNewServer()throws Exception {
        Queue executor=new Queue();OfflineStore store=new OfflineStore(context,executor);
        AtomicReference<String> failure=new AtomicReference<>();
        store.download(track("First"),"old-session","original",new OfflineStore.Callback(){
            public void done(){fail("Wrong-server download succeeded");}
            public void failure(String message){failure.set(message);}
        });
        ApiClient.ORIGIN=B;executor.pending.remove(0).run();
        assertNotNull(failure.get());assertFalse(store.contains("same-id"));
        assertEquals("paused",store.transferTasks().getJSONObject(0).getString("status"));
        OfflineStore second=new OfflineStore(context);
        try {assertEquals(0,second.transferTasks().length());}finally{second.finish();store.finish();}
    }
    @Test public void fixedResolverDoesNotReassignSavedSelectionAfterServerSwitch()throws Exception {
        String key=PlaybackCache.key(A,"same-id","original");
        JSONObject selected=new JSONObject().put("origin",A).put("track","same-id")
                .put("variant","original").put("stream_url","/api/v1/tracks/same-id/stream?variant=original").put("size_bytes",10);
        context.getSharedPreferences("media_selections_v1",0).edit().putString(key,selected.toString()).commit();
        MediaPlaybackResolver pinned=new MediaPlaybackResolver(context,A);ApiClient.ORIGIN=B;
        assertTrue(pinned.saved(key).url.startsWith(A+"/"));
        assertNull(new MediaPlaybackResolver(context).saved(key));
    }
    private static final class Queue extends AbstractExecutorService {
        final List<Runnable> pending=new ArrayList<>();boolean stopped;
        public void execute(Runnable runnable){pending.add(runnable);}
        public void shutdown(){stopped=true;}
        public List<Runnable> shutdownNow(){stopped=true;return new ArrayList<>(pending);}
        public boolean isShutdown(){return stopped;}
        public boolean isTerminated(){return stopped;}
        public boolean awaitTermination(long timeout,TimeUnit unit){return stopped;}
    }
    @Test public void waveAndActivityShareTheCatalogWithinOneServer() throws Exception {
        SmartCacheCatalog first=SmartCacheCatalog.get(context);
        assertSame(first,SmartCacheCatalog.get(context));
        ApiClient.ORIGIN=B;
        SmartCacheCatalog second=SmartCacheCatalog.get(context);
        assertNotSame(first,second);
        ApiClient.ORIGIN=A;
        assertSame(first,SmartCacheCatalog.get(context));
        first.remember(track("Wave"),"original");drainCatalog();
        assertTrue(SmartCacheCatalog.get(context).hasEntries());
    }
}
