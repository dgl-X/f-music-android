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
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class,shadows=MainActivityListsTest.PlaybackCacheShadow.class)
public class MainActivityListsTest {
    // These tests own HTTP/list delivery, not Media3 or its process-wide SQLite cache.
    @Implements(value=PlaybackCache.class,isInAndroidSdk=false)
    public static class PlaybackCacheShadow {
        @Implementation protected static void warm(Context context,Runnable ready) {}
    }
    private static Object field(MainActivity activity,String name)throws Exception{
        Object owner = fieldOwner(activity, name);
        var field=owner.getClass().getDeclaredField(name);field.setAccessible(true);return field.get(owner);
    }
    private static Object fieldOwner(MainActivity activity, String name) throws Exception {
        try { MainActivity.class.getDeclaredField(name); return activity; }
        catch (NoSuchFieldException missing) {
            for (String section : List.of("librarySection", "playbackSection", "connectSection")) {
                var field = MainActivity.class.getDeclaredField(section); field.setAccessible(true);
                Object owner = field.get(activity);
                try { owner.getClass().getDeclaredField(name); return owner; }
                catch (NoSuchFieldException ignored) {}
            }
            throw missing;
        }
    }
    private static void invoke(MainActivity activity,String name)throws Exception{
        var method=MainActivity.class.getDeclaredMethod(name);method.setAccessible(true);method.invoke(activity);
    }
    private static EditText search(View view){
        if(view instanceof EditText edit&&"Поиск музыки".equals(String.valueOf(edit.getContentDescription())))return edit;
        if(view instanceof ViewGroup group)for(int index=0;index<group.getChildCount();index++){EditText edit=search(group.getChildAt(index));if(edit!=null)return edit;}
        return null;
    }
    private static final class Screen implements AutoCloseable {
        final org.robolectric.android.controller.ActivityController<MainActivity> lifecycle;
        final MainActivity activity;
        final Queue queue=new Queue();final List<String> opened=new ArrayList<>();final ApiClient api;
        String body="{\"items\":[{\"id\":\"one\",\"title\":\"Fixture\"}],\"total\":1}";
        String logoutCookie;
        Screen()throws Exception{
            Context context=RuntimeEnvironment.getApplication();
            Shadows.shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(context.getPackageName() + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION");
            context.getSharedPreferences("session",Context.MODE_PRIVATE).edit().clear().putString("server_origin","https://music.example.com").commit();
            lifecycle=Robolectric.buildActivity(MainActivity.class).create().start().resume();activity=lifecycle.get();
            ((ApiClient)field(activity,"api")).close();
            context.getSharedPreferences("session",Context.MODE_PRIVATE).edit().putString("cookie","music_session=ui_fixture").commit();
            api=new ApiClient(context,queue,url->{opened.add(url);return new Connection(url,body,url.endsWith("/logout")?logoutCookie:null);});
            var field=MainActivity.class.getDeclaredField("api");field.setAccessible(true);field.set(activity,api);
            invoke(activity,"showLibrary");
        }
        void pump(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
        TrackAdapter adapter()throws Exception{return (TrackAdapter)field(activity,"adapter");}
        public void close(){lifecycle.pause().stop().destroy();api.close();}
    }
    @Test public void extractedAlbumCardStillDismissesParentAndNavigatesByAlbumId() throws Exception {
        try (Screen screen=new Screen()) {
            screen.queue.runNext();screen.pump();screen.opened.clear();
            android.app.Dialog parent=new android.app.Dialog(screen.activity);parent.show();
            android.widget.LinearLayout content=new android.widget.LinearLayout(screen.activity);
            JSONObject album=new JSONObject().put("id",12).put("name","Fixture album").put("artist","Fixture artist").put("track_count",2);
            var method=MainActivity.class.getDeclaredMethod("addAlbumCard",android.widget.LinearLayout.class,JSONObject.class,android.app.Dialog.class);
            method.setAccessible(true);method.invoke(screen.activity,content,album,parent);
            assertEquals(1,content.getChildCount());content.getChildAt(0).performClick();assertFalse(parent.isShowing());
            screen.queue.runNext();
            assertEquals(1,screen.opened.size());assertTrue(screen.opened.get(0).contains("album_id=12"));
            assertTrue(screen.opened.get(0).contains("album=Fixture%20album"));
        }
    }

    @Test public void collectionHeartConfirmsLikeAndRestoresItAfterFailedUnlike()throws Exception {
        try(Screen screen=new Screen()) {
            screen.queue.runNext();screen.pump();
            Track track=new Track(new JSONObject().put("id","like-fixture").put("title","Fixture"));
            var method=MainActivity.class.getDeclaredMethod("collectionLikeButton",Track.class);method.setAccessible(true);
            android.widget.ImageButton button=(android.widget.ImageButton)method.invoke(screen.activity,track);
            assertEquals("Добавить в Мне нравится",button.getContentDescription().toString());
            button.performClick();assertFalse(button.isEnabled());
            screen.queue.runNext();screen.pump();
            assertTrue(track.liked);assertTrue(button.isEnabled());
            assertEquals(R.drawable.ic_player_heart_filled,Shadows.shadowOf(button.getDrawable()).getCreatedFromResId());
            screen.body="broken-json";
            button.performClick();assertFalse(button.isEnabled());
            screen.queue.runNext();screen.pump();
            assertTrue(track.liked);assertTrue(button.isEnabled());
            assertEquals("Убрать из Мне нравится",button.getContentDescription().toString());
            assertEquals(R.drawable.ic_player_heart_filled,Shadows.shadowOf(button.getDrawable()).getCreatedFromResId());
        }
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
    @Test public void switchingTabsClearsSearchAndCancelsOldDebounce()throws Exception{
        try(Screen screen=new Screen()){
            EditText edit=search(screen.activity.getWindow().getDecorView());
            edit.setText("old-query");
            ((LibrarySection)field(screen.activity,"librarySection")).selectLibraryTab("all");
            assertEquals("",edit.getText().toString());
            assertEquals("",field(screen.activity,"searchQuery"));
            // The cancelled initial request and the current tab request are queued.
            screen.queue.runNext();screen.queue.runNext();screen.pump();
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(500,TimeUnit.MILLISECONDS);
            assertEquals(1,screen.opened.size());
            assertTrue(screen.opened.get(0).contains("/library"));
            assertFalse(screen.opened.get(0).contains("q="));
            assertEquals(0,screen.api.pendingRequests());
        }
    }
    @Test public void tappingCurrentTabKeepsQueryWithoutAnExtraDebouncedRequest()throws Exception{
        try(Screen screen=new Screen()){
            EditText edit=search(screen.activity.getWindow().getDecorView());
            edit.setText("keep-query");
            ((LibrarySection)field(screen.activity,"librarySection")).selectLibraryTab("liked");
            assertEquals("keep-query",edit.getText().toString());
            screen.queue.runNext();screen.queue.runNext();screen.pump();
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(500,TimeUnit.MILLISECONDS);
            assertEquals(1,screen.opened.size());
            assertTrue(screen.opened.get(0).contains("q=keep-query"));
            assertEquals(0,screen.api.pendingRequests());
        }
    }
    @Test public void uploadBatchRendersOnePageAndCancelUsesOwnerBoundCommand()throws Exception {
        try(Screen screen=new Screen()) {
            screen.queue.runNext(); screen.pump();
            var state=UploadService.stateForSession(screen.activity);
            List<android.net.Uri> batch=new ArrayList<>();
            for(int i=0;i<25;i++)batch.add(android.net.Uri.parse("content://fixture/song-"+i+".flac"));
            var edit=state.edit().clear().putString("status","paused");UploadBatch.write(edit,batch);edit.commit();
            invoke(screen.activity, "showDownloadManager");
            android.app.Dialog dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog();
            var content = (android.widget.LinearLayout) findText(dialog.getWindow().getDecorView(), "ЗАГРУЗКА НА СЕРВЕР").getParent();
            int rows=0;android.widget.Button cancel=null;
            for(int i=0;i<content.getChildCount();i++)if(content.getChildAt(i) instanceof android.widget.LinearLayout row
                    && row.getChildCount()==2 && row.getChildAt(1) instanceof android.widget.Button button
                    && (button.getText().toString().equals("Отменить") || button.getText().toString().equals("Пропустить"))) {
                rows++;if(cancel==null)cancel=button;
            }
            assertEquals(20,rows);assertNotNull(cancel);cancel.performClick();
            var command=Shadows.shadowOf(RuntimeEnvironment.getApplication()).getNextStartedService();
            assertNotNull(command);assertEquals(UploadService.ACTION_CANCEL,command.getAction());
            assertEquals(batch.get(0),command.getData());
            assertEquals(UploadOwner.capture(screen.activity).fingerprint,command.getStringExtra(UploadService.EXTRA_OWNER));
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
    @Test public void extractedLoginStillValidatesBeforeSubmittingRequest() throws Exception {
        try (Screen screen = new Screen()) {
            screen.queue.runNext(); screen.pump(); screen.opened.clear();
            invoke(screen.activity, "showLogin");
            View root = screen.activity.findViewById(android.R.id.content);
            android.widget.TextView login = findText(root, "Войти  →");
            assertNotNull(login);
            login.performClick();
            assertNotNull(findText(root, "Введите логин и пароль"));
            assertTrue(screen.opened.isEmpty());
            assertEquals(0, screen.api.pendingRequests());
        }
    }

    @Test public void extractedChoiceDismissesDialogBeforeDeliveringIndex() throws Exception {
        try (Screen screen = new Screen()) {
            int[] selection = {-1}, backs = {0};
            var method = MainActivity.class.getDeclaredMethod("showChoiceScreen", String.class,
                    String[].class, int.class, java.util.function.IntConsumer.class, Runnable.class);
            method.setAccessible(true);
            method.invoke(screen.activity, "Выбор", new String[]{"A", "B"}, 0,
                    (java.util.function.IntConsumer) index -> {
                        assertFalse(org.robolectric.shadows.ShadowDialog.getLatestDialog().isShowing());
                        selection[0] = index;
                    }, (Runnable) () -> backs[0]++);
            android.app.Dialog dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog();
            assertTrue(dialog.isShowing());
            findText(dialog.getWindow().getDecorView(), "      B").performClick();
            assertEquals(1, selection[0]);
            assertEquals(0, backs[0]);
        }
    }

    @Test public void extractedReportKeepsEmptyFormOpenWithoutSubmitting() throws Exception {
        try (Screen screen = new Screen()) {
            screen.queue.runNext(); screen.pump(); screen.opened.clear();
            invoke(screen.activity, "showProblemReport");
            android.app.AlertDialog dialog = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
            assertTrue(dialog.isShowing());
            assertTrue(dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).isEnabled());
            assertEquals(0, screen.api.pendingRequests());
            assertTrue(screen.opened.isEmpty());
            dialog.dismiss();
        }
    }

    @Test public void playlistEditorRejectsBlankNameAndClosesBeforeSavingTrimmedName() throws Exception {
        try (Screen screen = new Screen()) {
            screen.queue.runNext(); screen.pump();
            List<String> saved = new ArrayList<>();
            var method = MainActivity.class.getDeclaredMethod("showPlaylistEditor", String.class,
                    String.class, java.util.function.Consumer.class);
            method.setAccessible(true);
            method.invoke(screen.activity, "Новый плейлист", "   ", (java.util.function.Consumer<String>) value -> {
                assertFalse(org.robolectric.shadows.ShadowDialog.getLatestDialog().isShowing());
                saved.add(value);
            });
            android.app.Dialog dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog();
            View root = dialog.getWindow().getDecorView();
            findText(root, "Сохранить").performClick();
            assertTrue(saved.isEmpty());
            assertTrue(dialog.isShowing());
            ((EditText) findText(root, "   ")).setText("  В дорогу  ");
            findText(root, "Сохранить").performClick();
            assertEquals(List.of("В дорогу"), saved);
        }
    }

    @Test public void tagsEditorValidatesThenAppliesMetadataOnlyAfterResponse() throws Exception {
        try (Screen screen = new Screen()) {
            screen.queue.runNext(); screen.pump(); screen.opened.clear();
            Track track = new Track(new JSONObject().put("id", "one").put("title", "Исходное название")
                    .put("artist", "Исходный исполнитель").put("album", "Исходный альбом").put("year", 2024));
            var method = MainActivity.class.getDeclaredMethod("editTrackTags", Track.class, int.class);
            method.setAccessible(true);
            method.invoke(screen.activity, track, 0);
            android.app.Dialog dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog();
            View root = dialog.getWindow().getDecorView();
            EditText title = (EditText) findText(root, "Исходное название");
            EditText artist = (EditText) findText(root, "Исходный исполнитель");
            EditText album = (EditText) findText(root, "Исходный альбом");
            EditText year = (EditText) findText(root, "2024");
            title.setText(" ");
            findText(root, "Сохранить").performClick();
            assertEquals(0, screen.api.pendingRequests());
            assertTrue(dialog.isShowing());
            title.setText("  Новое название  ");
            artist.setText("  Новый исполнитель  ");
            findText(root, "Сохранить").performClick();
            assertEquals("Исходное название", track.title);
            assertTrue(dialog.isShowing());
            assertEquals(1, screen.api.pendingRequests());
            assertFalse(findText(root, "Сохранить").isEnabled());
            album.setText("Изменено после отправки");
            year.setText("9999999999999999");
            findText(root, "Сохранить").performClick();
            assertEquals(1, screen.api.pendingRequests());
            screen.queue.runNext(); screen.pump();
            assertEquals("Новое название", track.title);
            assertEquals("Новый исполнитель", track.artist);
            assertEquals(Integer.valueOf(2024), track.year);
            assertEquals("Исходный альбом", track.album);
            assertFalse(dialog.isShowing());
            assertEquals(1, screen.opened.size());
            assertTrue(screen.opened.get(0).endsWith("/tracks/one"));
        }
    }

    @Test public void tagResponseUpdatesCurrentMatchingRowInsteadOfCapturedPosition() throws Exception {
        try (Screen screen = new Screen()) {
            screen.queue.runNext(); screen.pump();
            Track edited = new Track(new JSONObject().put("id", "one").put("title", "До правки").put("artist", "Артист"));
            var method = MainActivity.class.getDeclaredMethod("editTrackTags", Track.class, int.class);
            method.setAccessible(true); method.invoke(screen.activity, edited, 0);
            android.app.Dialog dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog();
            View root = dialog.getWindow().getDecorView();
            ((EditText) findText(root, "До правки")).setText("После правки");
            findText(root, "Сохранить").performClick();
            Track other = new Track(new JSONObject().put("id", "other").put("title", "Другой трек"));
            Track reloaded = new Track(new JSONObject().put("id", "one").put("title", "До правки"));
            screen.adapter().setTracks(List.of(other, reloaded));
            List<Integer> changed = new ArrayList<>();
            screen.adapter().registerAdapterDataObserver(new androidx.recyclerview.widget.RecyclerView.AdapterDataObserver() {
                @Override public void onItemRangeChanged(int start, int count, Object payload) { changed.add(start); }
            });
            screen.queue.runNext(); screen.pump();
            assertEquals("После правки", reloaded.title);
            assertEquals("Другой трек", other.title);
            assertEquals(List.of(1), changed);
            assertFalse(dialog.isShowing());
        }
    }

    @Test public void likeResponseUpdatesReloadedTrackAtItsCurrentPosition() throws Exception {
        try (Screen screen = new Screen()) {
            screen.queue.runNext(); screen.pump();
            Track original = new Track(new JSONObject().put("id", "one"));
            screen.activity.toggleLike(original, 0);
            Track other = new Track(new JSONObject().put("id", "other"));
            Track reloaded = new Track(new JSONObject().put("id", "one"));
            screen.adapter().setTracks(List.of(other, reloaded));
            List<Integer> changed = new ArrayList<>();
            screen.adapter().registerAdapterDataObserver(new androidx.recyclerview.widget.RecyclerView.AdapterDataObserver() {
                @Override public void onItemRangeChanged(int start, int count, Object payload) { changed.add(start); }
            });
            screen.queue.runNext(); screen.pump();
            assertTrue(original.liked);
            assertTrue(reloaded.liked);
            assertFalse(other.liked);
            assertEquals(List.of(1), changed);
        }
    }

    @Test public void playlistRemovalKeepsOriginalContextAcrossLateResponseAndSelection() throws Exception {
        try (Screen screen = new Screen()) {
            screen.queue.runNext(); screen.pump(); screen.opened.clear();
            setField(screen.activity, "playlistMode", true);
            setField(screen.activity, "activePlaylistId", "original");
            setField(screen.activity, "activePlaylistTitle", "Исходный плейлист");
            screen.body = "{\"items\":[{\"id\":\"original\",\"title\":\"Исходный плейлист\"},{\"id\":\"other\",\"title\":\"Другой\"}]}";
            var method = MainActivity.class.getDeclaredMethod("choosePlaylistForTrack", Track.class);
            method.setAccessible(true);
            method.invoke(screen.activity, new Track(new JSONObject().put("id", "song")));
            setField(screen.activity, "activePlaylistId", "other");
            setField(screen.activity, "activePlaylistTitle", "Другой");
            screen.queue.runNext(); screen.pump();
            android.app.Dialog menu = org.robolectric.shadows.ShadowDialog.getLatestDialog();
            View root = menu.getWindow().getDecorView();
            View remove = findText(root, "      Убрать из «Исходный плейлист»");
            assertNotNull(remove);
            setField(screen.activity, "activePlaylistId", "third");
            remove.performClick();
            screen.queue.runNext(); screen.pump();
            assertTrue(screen.opened.stream().anyMatch(url -> url.endsWith("/playlists/original/tracks/song")));
            assertFalse(screen.opened.stream().anyMatch(url -> url.contains("/playlists/other/tracks/") || url.contains("/playlists/third/tracks/")));
        }
    }

    @Test public void cancelledOrForeignCoverSelectionIsConsumedWithoutRequest() throws Exception {
        try (Screen screen = new Screen()) {
            screen.queue.runNext(); screen.pump();
            Track track = new Track(new JSONObject().put("id", "song"));
            var picked = MainActivity.class.getDeclaredMethod("coverPicked", android.net.Uri.class);
            picked.setAccessible(true);
            TrackActions actions = trackActions(screen.activity);
            var pending = TrackActions.class.getDeclaredField("pendingCoverTrack"); pending.setAccessible(true);
            var pendingOwner = TrackActions.class.getDeclaredField("pendingCoverOwner"); pendingOwner.setAccessible(true);
            pending.set(actions, track);
            MainActivity.UiCallback firstOwner = coverOwner(screen);
            pendingOwner.set(actions, (java.util.function.BooleanSupplier) firstOwner::acceptsResponse);
            picked.invoke(screen.activity, new Object[]{null});
            assertNull(pending.get(actions)); assertNull(pendingOwner.get(actions));
            pending.set(actions, track);
            MainActivity.UiCallback secondOwner = coverOwner(screen);
            pendingOwner.set(actions, (java.util.function.BooleanSupplier) secondOwner::acceptsResponse);
            changeSession();
            picked.invoke(screen.activity, android.net.Uri.parse("content://images/one"));
            assertNull(pending.get(actions)); assertNull(pendingOwner.get(actions));
            assertEquals(0, screen.api.pendingRequests());
        }
    }

    @Test public void coverReadCompletionCannotSendInAnotherSession() throws Exception {
        try (Screen screen = new Screen()) {
            screen.queue.runNext(); screen.pump();
            MainActivity.UiCallback owner = coverOwner(screen);
            TrackActions actions = trackActions(screen.activity);
            changeSession();
            actions.sendCover(owner::acceptsResponse, new Track(new JSONObject().put("id", "song")), new byte[]{1}, "image/png");
            assertEquals(0, screen.api.pendingRequests());
        }
    }

    @Test public void successfulCoverUpdatesReloadedRowAndQueuedTrack() throws Exception {
        try (Screen screen = new Screen()) {
            screen.queue.runNext(); screen.pump();
            Track original = new Track(new JSONObject().put("id", "song"));
            Track queued = new Track(new JSONObject().put("id", "song"));
            @SuppressWarnings("unchecked")
            java.util.Map<String, Track> playback = (java.util.Map<String, Track>) field(screen.activity, "playbackTracks");
            playback.put("song", queued);
            screen.body = "{\"cover_url\":\"/cover/new\"}";
            trackActions(screen.activity).sendCover(coverOwner(screen)::acceptsResponse, original, new byte[]{1}, "image/png");
            Track reloaded = new Track(new JSONObject().put("id", "song"));
            screen.adapter().setTracks(List.of(reloaded));
            screen.queue.runNext(); screen.pump();
            assertEquals("/cover/new", original.coverUrl);
            assertEquals("/cover/new", reloaded.coverUrl);
            assertEquals("/cover/new", queued.coverUrl);
            var apply = MainActivity.class.getDeclaredMethod("applyTrackCover", Track.class, String.class);
            apply.setAccessible(true); apply.invoke(screen.activity, original, "");
            assertEquals("", reloaded.coverUrl);
            assertEquals("", queued.coverUrl);
        }
    }

    @Test public void renameKeepsTargetAndDoesNotRenameNewlySelectedPlaylist() throws Exception {
        try (Screen screen = new Screen()) {
            screen.queue.runNext(); screen.pump(); screen.opened.clear();
            setField(screen.activity, "activePlaylistId", "original");
            setField(screen.activity, "activePlaylistTitle", "Исходный");
            invoke(screen.activity, "promptRenamePlaylist");
            android.app.Dialog editor = org.robolectric.shadows.ShadowDialog.getLatestDialog();
            View root = editor.getWindow().getDecorView();
            ((EditText) findText(root, "Исходный")).setText("Новое имя");
            setField(screen.activity, "activePlaylistId", "other");
            setField(screen.activity, "activePlaylistTitle", "Другой");
            findText(root, "Сохранить").performClick();
            screen.queue.runNext(); screen.pump();
            assertTrue(screen.opened.get(0).endsWith("/playlists/original"));
            assertEquals("Другой", field(screen.activity, "activePlaylistTitle"));
            assertEquals(0, screen.api.pendingRequests());
        }
    }

    @Test public void deleteConfirmationKeepsTargetWithoutResettingNewPlaylist() throws Exception {
        try (Screen screen = new Screen()) {
            screen.queue.runNext(); screen.pump(); screen.opened.clear();
            setField(screen.activity, "playlistMode", true);
            setField(screen.activity, "activePlaylistId", "original");
            setField(screen.activity, "activePlaylistTitle", "Исходный");
            invoke(screen.activity, "confirmDeletePlaylist");
            android.app.AlertDialog confirm = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
            setField(screen.activity, "activePlaylistId", "other");
            setField(screen.activity, "activePlaylistTitle", "Другой");
            confirm.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
            screen.pump();
            screen.queue.runNext(); screen.pump();
            assertTrue(screen.opened.get(0).endsWith("/playlists/original"));
            assertEquals("other", field(screen.activity, "activePlaylistId"));
            assertEquals(true, field(screen.activity, "playlistMode"));
            assertEquals(0, screen.api.pendingRequests());
        }
    }

    @Test public void changedViewGenerationPreventsDeleteResponseFromResettingNavigation() throws Exception {
        try (Screen screen = new Screen()) {
            screen.queue.runNext(); screen.pump();
            setField(screen.activity, "activePlaylistId", "original");
            invoke(screen.activity, "confirmDeletePlaylist");
            android.app.AlertDialog confirm = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
            confirm.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
            screen.pump();
            setField(screen.activity, "trackLoadGeneration", ((Integer) field(screen.activity, "trackLoadGeneration")) + 1);
            screen.queue.runNext(); screen.pump();
            assertEquals("original", field(screen.activity, "activePlaylistId"));
            assertEquals(0, screen.api.pendingRequests());
        }
    }

    @Test public void stalePlaylistFormsCannotMutateAnotherSession() throws Exception {
        try (Screen screen = new Screen()) {
            screen.queue.runNext(); screen.pump();
            setField(screen.activity, "activePlaylistId", "original");
            setField(screen.activity, "activePlaylistTitle", "Исходный");
            invoke(screen.activity, "promptRenamePlaylist");
            android.app.Dialog editor = org.robolectric.shadows.ShadowDialog.getLatestDialog();
            View root = editor.getWindow().getDecorView();
            ((EditText) findText(root, "Исходный")).setText("Новое имя");
            invoke(screen.activity, "confirmDeletePlaylist");
            android.app.AlertDialog confirm = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
            changeSession();
            findText(root, "Сохранить").performClick();
            confirm.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
            screen.pump();
            assertEquals(0, screen.api.pendingRequests());
        }
    }

    @Test public void oldCreateAndTagFormsCannotSubmitInNewSession() throws Exception {
        try (Screen screen = new Screen()) {
            screen.queue.runNext(); screen.pump();
            invoke(screen.activity, "promptNewPlaylist");
            android.app.Dialog create = org.robolectric.shadows.ShadowDialog.getLatestDialog();
            View createRoot = create.getWindow().getDecorView();
            ((EditText) findText(createRoot, "")).setText("Тестовый плейлист");
            var tags = MainActivity.class.getDeclaredMethod("editTrackTags", Track.class, int.class);
            tags.setAccessible(true);
            tags.invoke(screen.activity, new Track(new JSONObject().put("id", "song").put("title", "Песня").put("artist", "Артист")), 0);
            android.app.Dialog editor = org.robolectric.shadows.ShadowDialog.getLatestDialog();
            changeSession();
            findText(createRoot, "Сохранить").performClick();
            findText(editor.getWindow().getDecorView(), "Сохранить").performClick();
            assertEquals(0, screen.api.pendingRequests());
        }
    }

    @Test public void lateCreateDoesNotNavigateAwayFromNewView() throws Exception {
        try (Screen screen = new Screen()) {
            screen.queue.runNext(); screen.pump();
            invoke(screen.activity, "promptNewPlaylist");
            View root = org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
            ((EditText) findText(root, "")).setText("Тестовый плейлист");
            screen.body = "{\"id\":\"created\",\"title\":\"Тестовый плейлист\"}";
            findText(root, "Сохранить").performClick();
            setField(screen.activity, "activePlaylistId", "current");
            setField(screen.activity, "trackLoadGeneration", ((Integer) field(screen.activity, "trackLoadGeneration")) + 1);
            screen.queue.runNext(); screen.pump();
            assertEquals("current", field(screen.activity, "activePlaylistId"));
            assertEquals(0, screen.api.pendingRequests());
        }
    }

    @Test public void oldTrackAndCoverMenusCannotActInNewSession() throws Exception {
        try (Screen screen = new Screen()) {
            screen.queue.runNext(); screen.pump();
            Track track = new Track(new JSONObject().put("id", "song").put("cover_url", "/cover"));
            screen.activity.managePlaylists(track, 0);
            android.app.Dialog menu = org.robolectric.shadows.ShadowDialog.getLatestDialog();
            var coverMethod = MainActivity.class.getDeclaredMethod("manageTrackCover", Track.class);
            coverMethod.setAccessible(true); coverMethod.invoke(screen.activity, track);
            android.app.Dialog cover = org.robolectric.shadows.ShadowDialog.getLatestDialog();
            changeSession();
            findText(menu.getWindow().getDecorView(), "      Редактировать теги").performClick();
            assertSame(cover, org.robolectric.shadows.ShadowDialog.getLatestDialog());
            findText(cover.getWindow().getDecorView(), "      Удалить обложку").performClick();
            assertEquals(0, screen.api.pendingRequests());
        }
    }

    @Test public void oldSingleAndBulkDeleteConfirmationsCannotSubmit() throws Exception {
        try (Screen screen = new Screen()) {
            screen.queue.runNext(); screen.pump();
            Track track = new Track(new JSONObject().put("id", "song"));
            var single = MainActivity.class.getDeclaredMethod("confirmDeleteTrack", Track.class);
            single.setAccessible(true); single.invoke(screen.activity, track);
            android.app.AlertDialog first = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
            var bulk = MainActivity.class.getDeclaredMethod("confirmBulkDelete", List.class);
            bulk.setAccessible(true); bulk.invoke(screen.activity, List.of(track));
            android.app.AlertDialog second = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
            changeSession();
            first.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
            second.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
            screen.pump();
            assertEquals(0, screen.api.pendingRequests());
        }
    }

    @Test public void oldPlaylistChoicesCannotSubmitSingleOrBulkAddition() throws Exception {
        try (Screen screen = new Screen()) {
            screen.queue.runNext(); screen.pump();
            screen.body = "{\"items\":[{\"id\":\"list\",\"title\":\"Цель\"}]}";
            Track track = new Track(new JSONObject().put("id", "song"));
            var single = MainActivity.class.getDeclaredMethod("choosePlaylistForTrack", Track.class);
            single.setAccessible(true); single.invoke(screen.activity, track);
            screen.queue.runNext(); screen.pump();
            android.app.Dialog first = org.robolectric.shadows.ShadowDialog.getLatestDialog();
            var bulk = MainActivity.class.getDeclaredMethod("bulkAddToPlaylist", List.class);
            bulk.setAccessible(true); bulk.invoke(screen.activity, List.of(track));
            screen.queue.runNext(); screen.pump();
            android.app.Dialog second = org.robolectric.shadows.ShadowDialog.getLatestDialog();
            changeSession();
            findText(first.getWindow().getDecorView(), "      Добавить в «Цель»").performClick();
            findText(second.getWindow().getDecorView(), "      Цель").performClick();
            assertEquals(0, screen.api.pendingRequests());
        }
    }

    @Test public void bulkPlaylistChoiceKeepsSelectionCapturedBeforeGet() throws Exception {
        try (Screen screen = new Screen()) {
            screen.queue.runNext(); screen.pump(); screen.opened.clear();
            screen.body = "{\"items\":[{\"id\":\"list\",\"title\":\"Цель\"}]}";
            List<Track> selected = new ArrayList<>(List.of(
                    new Track(new JSONObject().put("id", "one")),
                    new Track(new JSONObject().put("id", "two"))));
            var bulk = MainActivity.class.getDeclaredMethod("bulkAddToPlaylist", List.class);
            bulk.setAccessible(true); bulk.invoke(screen.activity, selected);
            selected.clear();
            screen.queue.runNext(); screen.pump();
            View root = org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
            findText(root, "      Цель").performClick();
            assertEquals(1, screen.api.pendingRequests());
            screen.queue.runNext(); screen.pump();
            assertEquals(1, screen.api.pendingRequests());
            screen.queue.runNext(); screen.pump();
            assertEquals(0, screen.api.pendingRequests());
            assertEquals(2, screen.opened.stream().filter(url -> url.endsWith("/playlists/list/tracks")).count());
        }
    }

    @Test public void extractedPlaylistChooserOpensSelectedPlaylistAndClosesItsDialog() throws Exception {
        try (Screen screen = new Screen()) {
            screen.queue.runNext(); screen.pump();
            screen.body = "{\"items\":[{\"id\":\"list\",\"title\":\"Выбранный\"}]}";
            invoke(screen.activity, "showPlaylistChooser");
            screen.queue.runNext(); screen.pump();
            android.app.Dialog dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog();
            View title = findText(dialog.getWindow().getDecorView(), "Выбранный");
            ((View) title.getParent().getParent()).performClick();
            screen.pump();
            assertFalse(dialog.isShowing());
            assertNull(field(screen.activity, "playlistDialog"));
            assertEquals("list", field(screen.activity, "activePlaylistId"));
            assertEquals("Выбранный", field(screen.activity, "activePlaylistTitle"));
            assertEquals(true, field(screen.activity, "playlistMode"));
            assertEquals(1, screen.api.pendingRequests());
        }
    }

    @Test public void stalePlaylistChooserCannotOpenCreateForm() throws Exception {
        try (Screen screen = new Screen()) {
            screen.queue.runNext(); screen.pump();
            screen.body = "{\"items\":[]}";
            invoke(screen.activity, "showPlaylistChooser");
            screen.queue.runNext(); screen.pump();
            android.app.Dialog dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog();
            changeSession();
            findText(dialog.getWindow().getDecorView(), "＋").performClick();
            assertSame(dialog, org.robolectric.shadows.ShadowDialog.getLatestDialog());
            assertEquals(0, screen.api.pendingRequests());
        }
    }

    @Test public void bulkPlaylistSelectionSkipsMalformedEntryAndKeepsTargetId() throws Exception {
        try (Screen screen = new Screen()) {
            screen.queue.runNext(); screen.pump(); screen.opened.clear();
            screen.body = "{\"items\":[null,{\"id\":\"target\",\"title\":\"Цель\"}]}";
            var bulk = MainActivity.class.getDeclaredMethod("bulkAddToPlaylist", List.class);
            bulk.setAccessible(true);
            bulk.invoke(screen.activity, List.of(new Track(new JSONObject().put("id", "song"))));
            screen.queue.runNext(); screen.pump();
            View root = org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
            findText(root, "      Цель").performClick();
            screen.queue.runNext(); screen.pump();
            assertTrue(screen.opened.stream().anyMatch(url -> url.endsWith("/playlists/target/tracks")));
            assertEquals(0, screen.api.pendingRequests());
        }
    }

    @Test public void staleLogoutConfirmationDoesNotSubmitUnderNewAccount() throws Exception {
        try (Screen screen = new Screen()) {
            screen.queue.runNext(); screen.pump();
            invoke(screen.activity, "confirmLogout");
            android.app.AlertDialog dialog = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
            changeSession();
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick(); screen.pump();
            assertEquals(0, screen.api.pendingRequests());
            assertTrue(screen.api.hasSession());
        }
    }

    @Test public void logoutAcceptsServerClearedCookieAndReturnsToLogin() throws Exception {
        try (Screen screen = new Screen()) {
            screen.queue.runNext(); screen.pump();
            screen.logoutCookie = "music_session=; Path=/; Max-Age=0";
            invoke(screen.activity, "confirmLogout");
            android.app.AlertDialog dialog = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick(); screen.pump();
            assertEquals(1, screen.api.pendingRequests());
            screen.queue.runNext(); screen.pump();
            assertFalse(screen.api.hasSession());
            assertEquals(true, field(screen.activity, "showingLogin"));
        }
    }

    @Test public void lateLogoutReplyCannotClearNewAccount() throws Exception {
        try (Screen screen = new Screen()) {
            screen.queue.runNext(); screen.pump();
            invoke(screen.activity, "confirmLogout");
            android.app.AlertDialog dialog = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick(); screen.pump();
            Thread network = new Thread(screen.queue::runNext); network.start(); network.join();
            changeSession(); screen.pump();
            assertEquals("music_session=another-account", screen.api.cookie());
            assertEquals(false, field(screen.activity, "showingLogin"));
        }
    }

    @Test public void closingTrackActionsClosesEditorAndRejectsLateLike() throws Exception {
        try (Screen screen = new Screen()) {
            screen.queue.runNext(); screen.pump();
            Track track = new Track(new JSONObject().put("id", "song").put("title", "Песня").put("artist", "Артист"));
            TrackActions actions = trackActions(screen.activity);
            actions.tags(track);
            android.app.Dialog editor = org.robolectric.shadows.ShadowDialog.getLatestDialog();
            actions.like(track, true, () -> fail("Closed owner completed like"));
            actions.close();
            assertFalse(editor.isShowing());
            screen.queue.runNext(); screen.pump();
            assertFalse(track.liked);
        }
    }

    @Test public void oldConnectDeviceMenuCannotTransferAfterSessionChange() throws Exception {
        try (Screen screen = new Screen()) {
            screen.queue.runNext(); screen.pump();
            ConnectManager manager = connectManager(screen);
            screen.activity.connectSection().attach(manager);
            screen.body = "{\"state\":{},\"items\":[{\"id\":\"speaker\",\"name\":\"Speaker\",\"online\":true}]}";
            invoke(screen.activity, "showConnectDevices");
            screen.queue.runNext(); screen.pump();
            android.app.AlertDialog menu = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
            changeSession();
            menu.getListView().performItemClick(menu.getListView().getChildAt(0), 0, 0); screen.pump();
            assertEquals(0, screen.api.pendingRequests());
            assertFalse(screen.opened.stream().anyMatch(url -> url.endsWith("/connect/transfer")));
            manager.stop();
        }
    }

    @Test public void detachedConnectRejectsLateDevicesReplyAndClearsRemoteView() throws Exception {
        try (Screen screen = new Screen()) {
            screen.queue.runNext(); screen.pump();
            ConnectManager manager = connectManager(screen);
            screen.activity.connectSection().attach(manager);
            screen.body = "{\"state\":{},\"items\":[{\"id\":\"speaker\",\"name\":\"Speaker\",\"online\":true}]}";
            invoke(screen.activity, "showConnectDevices");
            var previous = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
            screen.activity.connectSection().stopObserving();
            screen.activity.connectSection().reset();
            screen.queue.runNext(); screen.pump();
            assertSame(previous, org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog());
            assertNull(screen.activity.connectSection().connectState);
            assertNull(screen.activity.connectSection().connectRemoteTrack);
            assertFalse(screen.activity.connectRemoteActive());
            manager.stop();
        }
    }

    @Test public void oldCollectionActionsCannotLikeOrDownloadInNewSession() throws Exception {
        try (Screen screen = new Screen()) {
            screen.queue.runNext(); screen.pump();
            Track track = new Track(new JSONObject().put("id", "song"));
            var heart = screen.activity.librarySection().collectionLikeButton(track);
            var download = screen.activity.librarySection().collectionDownloadButton(track);
            changeSession(); heart.performClick(); download.performClick();
            assertEquals(0, screen.api.pendingRequests());
            assertFalse(track.liked);
            assertTrue(heart.isEnabled());
        }
    }

    private static ConnectManager connectManager(Screen screen) throws Exception {
        ConnectManager manager = new ConnectManager(screen.activity, screen.api, new ConnectManager.Listener() {
            public void command(String action, JSONObject payload, ConnectManager.Completion completion) {}
            public void state(JSONObject state) {}
            public JSONObject snapshot() { return new JSONObject(); }
            public void enabled(boolean value) {}
        });
        var enabled = ConnectManager.class.getDeclaredField("enabled"); enabled.setAccessible(true); enabled.setBoolean(manager, true);
        return manager;
    }

    private static TrackActions trackActions(MainActivity activity) throws Exception {
        var method = MainActivity.class.getDeclaredMethod("trackActions"); method.setAccessible(true);
        return (TrackActions) method.invoke(activity);
    }

    private static MainActivity.UiCallback coverOwner(Screen screen) {
        return screen.activity.new UiCallback() {
            @Override void ok(JSONObject json) {}
            @Override void fail(String message) {}
        };
    }

    private static void changeSession() {
        RuntimeEnvironment.getApplication().getSharedPreferences("session", Context.MODE_PRIVATE)
                .edit().putString("cookie", "music_session=another-account").commit();
    }

    private static void setField(MainActivity activity, String name, Object value) throws Exception {
        Object owner = fieldOwner(activity, name);
        var field = owner.getClass().getDeclaredField(name);
        field.setAccessible(true); field.set(owner, value);
    }

    @Test public void sessionCardRequiresConfirmationBeforeRevocation() throws Exception {
        try (Screen screen = new Screen()) {
            screen.queue.runNext(); screen.pump(); screen.opened.clear();
            screen.body = "{\"items\":[{\"id\":\"other-session\",\"device_name\":\"Browser\",\"current\":false}]}";
            invoke(screen.activity, "showSessions");
            screen.queue.runNext(); screen.pump();
            android.app.Dialog sessions = org.robolectric.shadows.ShadowDialog.getLatestDialog();
            findText(sessions.getWindow().getDecorView(), "Завершить сессию").performClick();
            android.app.AlertDialog confirm = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
            assertTrue(confirm.isShowing());
            assertTrue(sessions.isShowing());
            assertEquals(0, screen.api.pendingRequests());
            confirm.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
            screen.pump();
            assertEquals(1, screen.api.pendingRequests());
            screen.queue.runNext(); screen.pump();
            assertFalse(sessions.isShowing());
            assertTrue(screen.opened.stream().anyMatch(url -> url.endsWith("/sessions/other-session")));
        }
    }

    @Test public void sessionChangeStopsBatchBeforeSendingNextMutation() throws Exception {
        try (Screen screen = new Screen()) {
            screen.queue.runNext(); screen.pump(); screen.opened.clear();
            var method = MainActivity.class.getDeclaredMethod("trackBatchActions");
            method.setAccessible(true);
            TrackBatchActions actions = (TrackBatchActions) method.invoke(screen.activity);
            List<Track> tracks = List.of(new Track(new JSONObject().put("id", "one")), new Track(new JSONObject().put("id", "two")));
            actions.addToPlaylist("list", tracks, (ok, failed) -> fail("Foreign session completed a batch"));
            assertEquals(1, screen.api.pendingRequests());
            Thread network = new Thread(screen.queue::runNext);
            network.start(); network.join();
            RuntimeEnvironment.getApplication().getSharedPreferences("session", Context.MODE_PRIVATE)
                    .edit().putString("cookie", "music_session=another-account").commit();
            screen.pump();
            assertEquals(1, screen.opened.size());
            assertEquals(0, screen.api.pendingRequests());
        }
    }

    @Test public void tagSaveFailureReenablesFormWithoutApplyingChanges() throws Exception {
        try (Screen screen = new Screen()) {
            screen.queue.runNext(); screen.pump();
            Track track = new Track(new JSONObject().put("id", "one").put("title", "Исходное название").put("artist", "Артист"));
            var method = MainActivity.class.getDeclaredMethod("editTrackTags", Track.class, int.class);
            method.setAccessible(true); method.invoke(screen.activity, track, 0);
            android.app.Dialog dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog();
            View root = dialog.getWindow().getDecorView();
            ((EditText) findText(root, "Исходное название")).setText("Новое название");
            screen.body = "invalid-json";
            findText(root, "Сохранить").performClick();
            assertFalse(findText(root, "Сохранить").isEnabled());
            screen.queue.runNext(); screen.pump();
            assertTrue(findText(root, "Сохранить").isEnabled());
            assertTrue(dialog.isShowing());
            assertEquals("Исходное название", track.title);
            dialog.dismiss();
        }
    }

    @Test public void namedTrackActionStillOpensTagEditorForSelectedTrack() throws Exception {
        try (Screen screen = new Screen()) {
            screen.queue.runNext(); screen.pump(); screen.opened.clear();
            Track track = new Track(new JSONObject().put("id", "fixture").put("title", "Выбранный трек").put("artist", "Артист"));
            screen.activity.managePlaylists(track, 0);
            android.app.Dialog menu = org.robolectric.shadows.ShadowDialog.getLatestDialog();
            findText(menu.getWindow().getDecorView(), "      Редактировать теги").performClick();
            assertFalse(menu.isShowing());
            android.app.Dialog editor = org.robolectric.shadows.ShadowDialog.getLatestDialog();
            assertNotSame(menu, editor);
            assertTrue(editor.isShowing());
            assertNotNull(findText(editor.getWindow().getDecorView(), "Выбранный трек"));
            assertEquals(0, screen.api.pendingRequests());
            editor.dismiss();
        }
    }

    private static android.widget.TextView findText(View root, String value) {
        if (root instanceof android.widget.TextView text && value.contentEquals(text.getText())) return text;
        if (root instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) {
            android.widget.TextView found = findText(group.getChildAt(i), value);
            if (found != null) return found;
        }
        return null;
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
        final String setCookie;
        Connection(String url,String body,String setCookie)throws Exception{super(new URL(url));this.body=body.getBytes(StandardCharsets.UTF_8);this.setCookie=setCookie;}
        @Override public String getHeaderField(String name) { return "Set-Cookie".equalsIgnoreCase(name) ? setCookie : null; }
        // The JVM base class rejects PATCH; this fake transport must support Android's method.
        @Override public void setRequestMethod(String method) { this.method = method; }
        public int getResponseCode(){return 200;}
        public InputStream getInputStream(){return new ByteArrayInputStream(body);}
        public java.io.OutputStream getOutputStream(){return new java.io.ByteArrayOutputStream();}
        public void connect(){}public void disconnect(){}public boolean usingProxy(){return false;}
    }
    @Test public void waveTabCancelsTheListAndHistoryReturnsToNormalNavigation() throws Exception {
        try (Screen screen = new Screen()) {
            screen.queue.runNext(); screen.pump(); screen.opened.clear();
            View wave = (View) field(screen.activity, "listenButton");
            wave.performClick(); screen.pump();
            screen.queue.runNext(); screen.queue.runNext(); screen.pump(); // Home shelves, never a playback queue.
            ((View) findText(screen.activity.getWindow().getDecorView(), "Моя волна").getParent().getParent()).performClick();
            screen.pump(); assertTrue(screen.queue.pending.isEmpty());
            screen.opened.clear();
            assertTrue((boolean) field(screen.activity, "waveMode"));
            assertEquals(View.GONE, ((View) field(screen.activity, "trackList")).getVisibility());
            assertEquals(View.VISIBLE, ((View) field(screen.activity, "waveContent")).getVisibility());
            assertTrue(screen.opened.isEmpty());
            LibrarySection library = (LibrarySection) field(screen.activity, "librarySection");
            library.selectLibraryTab("history"); screen.queue.runNext(); screen.pump();
            assertFalse(library.waveMode); assertTrue(library.historyMode);
            assertEquals(View.VISIBLE, library.trackList.getVisibility());
            assertEquals(View.GONE, library.waveContent.getVisibility());
            assertTrue(screen.opened.stream().anyMatch(url -> url.contains("/history")));
            library.selectLibraryTab("downloaded");
            assertFalse(library.waveMode); assertTrue(library.downloadedOnly);
        }
    }

    @Test public void waveCanOpenAtStartupWithoutStartingMusicOrFetchingAFullQueue() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        new AppSettings(context).putString("start_tab", "wave");
        try (Screen screen = new Screen()) {
            assertTrue((boolean) field(screen.activity, "waveMode"));
            screen.pump(); assertTrue(screen.queue.pending.isEmpty());
            assertTrue(screen.opened.isEmpty());
            assertEquals(View.VISIBLE, ((View) field(screen.activity, "waveContent")).getVisibility());
        }
    }
    @Test public void cachedStartupHonorsWaveAndLateVerificationKeepsManualNavigation() throws Exception {
        try (Screen screen = new Screen()) {
            LibrarySection library = (LibrarySection) field(screen.activity, "librarySection");
            new AppSettings(screen.activity).putString("start_tab", "wave");
            library.initialTabApplied = false; library.downloadedOnly = true;
            library.showLibrary();
            assertTrue(library.waveMode); assertTrue(library.initialTabApplied);
            library.selectLibraryTab("history");
            library.finishStartupVerification();
            assertTrue(library.historyMode); assertFalse(library.waveMode);
        }
    }

    @Test public void successfulCachedStartupAppliesTheConfiguredSection() throws Exception {
        try (Screen screen = new Screen()) {
            LibrarySection library = (LibrarySection) field(screen.activity, "librarySection");
            new AppSettings(screen.activity).putString("start_tab", "all");
            library.initialTabApplied = false; library.downloadedOnly = true;
            library.showLibrary();
            assertTrue(library.downloadedOnly);
            library.finishStartupVerification();
            assertFalse(library.downloadedOnly); assertFalse(library.likedOnly);
            assertEquals("Все треки", library.pageTitle.getText().toString());
        }
    }
    @Test public void homeStartupLoadsShelvesWithoutStartingPlaybackOrFullQueue() throws Exception {
        new AppSettings(RuntimeEnvironment.getApplication()).putString("start_tab", "listen");
        try (Screen screen = new Screen()) {
            screen.queue.runNext(); screen.queue.runNext(); screen.pump();
            assertNotNull(findText(screen.activity.getWindow().getDecorView(), "Открытия"));
            assertNotNull(findText(screen.activity.getWindow().getDecorView(), "Недавно слушали"));
            assertEquals(2, screen.opened.size());
            assertTrue(screen.opened.stream().noneMatch(url -> url.contains("queue=1") || url.contains("discovery-wave")));
        }
    }
    @Test public void actualLibrarySearchGrowsForReadableTextWithoutClipping() throws Exception {
        try (Screen fixture = new Screen()) {
            EditText field = search(fixture.activity.getWindow().getDecorView());
            assertNotNull(field);
            field.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 24);
            field.setText("Поиск музыки");
            View root = fixture.activity.getWindow().getDecorView();
            root.measure(View.MeasureSpec.makeMeasureSpec(320, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(640, View.MeasureSpec.EXACTLY));
            root.layout(0, 0, 320, 640);
            assertTrue(field.getHeight() >= field.getLayout().getHeight()
                    + field.getCompoundPaddingTop() + field.getCompoundPaddingBottom());
        }
    }

    @Test @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void actualExternalSearchFieldsStayReadableAndRenderInAudit() throws Exception {
        try (Screen fixture = new Screen()) {
            android.content.res.Configuration config = new android.content.res.Configuration(fixture.activity.getResources().getConfiguration());
            config.fontScale=1.5f;
            fixture.activity.getResources().updateConfiguration(config,fixture.activity.getResources().getDisplayMetrics());
            java.lang.reflect.Method open=LibrarySection.class.getDeclaredMethod("showExternalSearch");open.setAccessible(true);
            open.invoke(fixture.activity.librarySection());
            android.app.Dialog dialog=org.robolectric.shadows.ShadowDialog.getLatestDialog();assertNotNull(dialog);
            View root=dialog.getWindow().getDecorView();
            root.measure(View.MeasureSpec.makeMeasureSpec(320,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(640,View.MeasureSpec.EXACTLY));
            root.layout(0,0,320,640);
            EditText query=findExternalSearch(root);assertNotNull(query);
            query.setText("Ночной маршрут");root.measure(View.MeasureSpec.makeMeasureSpec(320,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(640,View.MeasureSpec.EXACTLY));root.layout(0,0,320,640);
            assertTrue(query.getHeight()>=query.getLayout().getHeight()+query.getCompoundPaddingTop()+query.getCompoundPaddingBottom());
            String output=System.getenv("FM_UI_AUDIT_DIR");
            if(output!=null&&!output.isBlank()){
                java.io.File file=new java.io.File(output,"actual-external-search-320-font150.png");file.getParentFile().mkdirs();
                android.graphics.Bitmap bitmap=android.graphics.Bitmap.createBitmap(320,640,android.graphics.Bitmap.Config.ARGB_8888);
                root.draw(new android.graphics.Canvas(bitmap));
                try(java.io.FileOutputStream stream=new java.io.FileOutputStream(file)){assertTrue(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,stream));}
                bitmap.recycle();
            }
            dialog.dismiss();
        }
    }
    private static EditText findExternalSearch(View view){
        if(view instanceof EditText edit&&"Поиск во внешних источниках".equals(String.valueOf(edit.getContentDescription())))return edit;
        if(view instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++){EditText found=findExternalSearch(group.getChildAt(i));if(found!=null)return found;}
        return null;
    }

}
