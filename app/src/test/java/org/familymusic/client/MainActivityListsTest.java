package org.familymusic.client;

import android.app.Application;
import android.content.Context;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.TimeUnit;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class MainActivityListsTest {
    private static Object field(MainActivity activity,String name)throws Exception{
        var field=MainActivity.class.getDeclaredField(name);field.setAccessible(true);return field.get(activity);
    }
    private static void invoke(MainActivity activity,String name)throws Exception{
        var method=MainActivity.class.getDeclaredMethod(name);method.setAccessible(true);method.invoke(activity);
    }
    private static EditText search(View view){
        if(view instanceof EditText edit&&String.valueOf(edit.getHint()).startsWith("Поиск по трекам"))return edit;
        if(view instanceof ViewGroup group)for(int index=0;index<group.getChildCount();index++){EditText edit=search(group.getChildAt(index));if(edit!=null)return edit;}
        return null;
    }
    private static final class Screen implements AutoCloseable {
        final org.robolectric.android.controller.ActivityController<MainActivity> lifecycle;
        final MainActivity activity;
        final Queue queue=new Queue();final List<String> opened=new ArrayList<>();final ApiClient api;
        String body="{\"items\":[{\"id\":\"one\",\"title\":\"Fixture\"}],\"total\":1}";
        Screen()throws Exception{
            Context context=RuntimeEnvironment.getApplication();
            Shadows.shadowOf(RuntimeEnvironment.getApplication()).grantPermissions("org.familymusic.client.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION");
            context.getSharedPreferences("session",Context.MODE_PRIVATE).edit().clear().putString("server_origin","https://music.example.com").commit();
            lifecycle=Robolectric.buildActivity(MainActivity.class).create().start().resume();activity=lifecycle.get();
            ((ApiClient)field(activity,"api")).close();
            context.getSharedPreferences("session",Context.MODE_PRIVATE).edit().putString("cookie","music_session=ui_fixture").commit();
            api=new ApiClient(context,queue,url->{opened.add(url);return new Connection(url,body);});
            var field=MainActivity.class.getDeclaredField("api");field.setAccessible(true);field.set(activity,api);
            invoke(activity,"showLibrary");
        }
        void pump(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
        TrackAdapter adapter()throws Exception{return (TrackAdapter)field(activity,"adapter");}
        public void close(){lifecycle.pause().stop().destroy();api.close();}
    }
    @Test public void typingInvalidatesOldPageImmediatelyAndOnlyLatestQueryStartsAfterDebounce()throws Exception{
        try(Screen screen=new Screen()){
            EditText search=search(screen.activity.getWindow().getDecorView());assertNotNull(search);
            search.setText("old");search.setText("new");screen.queue.runNext();screen.pump();
            assertTrue(screen.opened.isEmpty());assertEquals(0,screen.adapter().getItemCount());
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(350,TimeUnit.MILLISECONDS);
            screen.queue.runNext();screen.pump();
            assertEquals(1,screen.opened.size());assertTrue(screen.opened.get(0).contains("q=new"));assertEquals(1,screen.adapter().getItemCount());
        }
    }
    @Test public void stopStartDoesNotRebuildListOrCancelPendingRead()throws Exception{
        try(Screen screen=new Screen()){
            int pending=screen.api.pendingRequests();screen.lifecycle.pause().stop().start().resume();
            assertEquals(pending,screen.api.pendingRequests());screen.queue.runNext();screen.pump();
            assertEquals(1,screen.adapter().getItemCount());assertEquals(1,screen.opened.size());
        }
    }
    @Test public void replacementStartsFreshReadAndDestroyedOwnerHasNoReads()throws Exception{
        Screen screen=new Screen();screen.close();assertEquals(0,screen.api.pendingRequests());assertTrue(screen.opened.isEmpty());
        try(Screen replacement=new Screen()){
            replacement.queue.runNext();replacement.pump();assertEquals(1,replacement.opened.size());
            assertTrue(replacement.opened.get(0).contains("/favorites"));assertEquals(1,replacement.adapter().getItemCount());
        }
    }
    @Test public void openingCatalogOwnsItsReadsAndDismissCancelsThem()throws Exception{
        try(Screen screen=new Screen()){
            invoke(screen.activity,"showAlbumBrowser");assertEquals(2,screen.api.pendingRequests());
            @SuppressWarnings("unchecked") java.util.Set<android.app.Dialog> dialogs=(java.util.Set<android.app.Dialog>)field(screen.activity,"readDialogs");
            assertEquals(1,dialogs.size());dialogs.iterator().next().dismiss();screen.pump();
            assertEquals(1,screen.api.pendingRequests());assertTrue(dialogs.isEmpty());
        }
    }
    @Test public void destructionDrainsSubmittedPositionWriteButCancelsLibraryRead()throws Exception{
        Screen screen=new Screen();int[] saved={0};
        try{
            screen.api.put("/playback-state",new JSONObject(),new ApiClient.Callback(){
                public void success(JSONObject json){saved[0]++;}public void failure(String message){fail(message);}
            });
            screen.lifecycle.pause().stop().destroy();assertEquals(1,screen.api.pendingRequests());
            screen.queue.runNext();screen.queue.runNext();assertEquals(1,saved[0]);assertEquals(0,screen.api.pendingRequests());
            assertEquals(1,screen.opened.size());assertTrue(screen.opened.get(0).contains("/playback-state"));
        }finally{screen.api.close();}
    }
    private static final class Queue extends AbstractExecutorService {
        final ArrayList<Runnable> pending=new ArrayList<>();boolean stopped;
        public void execute(Runnable work){if(stopped)throw new java.util.concurrent.RejectedExecutionException();pending.add(work);}
        void runNext(){pending.remove(0).run();}
        public void shutdown(){stopped=true;}
        public List<Runnable> shutdownNow(){stopped=true;List<Runnable> old=new ArrayList<>(pending);pending.clear();return old;}
        public boolean isShutdown(){return stopped;}
        public boolean isTerminated(){return stopped&&pending.isEmpty();}
        public boolean awaitTermination(long timeout,TimeUnit unit){return isTerminated();}
    }
    private static final class Connection extends HttpURLConnection {
        final byte[] body;
        Connection(String url,String body)throws Exception{super(new URL(url));this.body=body.getBytes(StandardCharsets.UTF_8);}
        public int getResponseCode(){return 200;}
        public InputStream getInputStream(){return new ByteArrayInputStream(body);}
        public java.io.OutputStream getOutputStream(){return new java.io.ByteArrayOutputStream();}
        public void connect(){}public void disconnect(){}public boolean usingProxy(){return false;}
    }
}
