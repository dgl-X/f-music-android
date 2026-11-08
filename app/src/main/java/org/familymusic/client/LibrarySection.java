package org.familymusic.client;

import static org.familymusic.client.MusicText.formatDuration;
import static org.familymusic.client.MusicText.trackWord;

import android.app.Dialog;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ImageButton;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.media3.common.util.UnstableApi;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;


import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Library navigation, catalog pages and paginated/offline lists; UI-thread state has one owner. */
@UnstableApi
final class LibrarySection extends MusicUi {
    interface Host extends SectionHost {
        void bulkAddToPlaylist(List<Track> tracks);
        void bulkDownload(List<Track> tracks);
        void confirmBulkDelete(List<Track> tracks);
        void connectController();
        void disconnectController();
        void downloadTrack(Track track, boolean notifyUser);
        void manageActivePlaylist();
        ReadScope newNavigationScope();
        ReadScope newReadScope();
        void ownReadDialog(Dialog dialog, ReadScope scope);
        void play(Track selected, int position);
        void playCurrentCollection(boolean shuffle);
        View playerBar();
        void promptNewPlaylist();
        void setTrackLiked(Track track, boolean liked, int adapterPosition);
        void setTrackLiked(Track track, boolean liked, int adapterPosition, Runnable completed);
        void showLogin();
        void showSettings();
        void startQueue(List<Track> tracks, int position, Track selected, boolean playNow, String sourceName);
        void startQueue(List<Track> tracks, int position, Track selected, boolean playNow, String sourceName, boolean shuffle);
        List<Track> tracksFrom(JSONObject json);
    }
    private final Host host;
    LibrarySection(android.app.Activity activity, Host host) { super(activity); this.host = host; }
    abstract class UiCallback extends SessionUiCallback {
        UiCallback() { super(LibrarySection.this.activity, LibrarySection.this.host::api, LibrarySection.this.host::uiAlive, LibrarySection.this.host::authenticationFailed, false); }
    }
    TrackAdapter adapter;

    TextView status;

    TextView pageTitle;

    TextView collectionMeta;

    View collectionHero;

    TextView selectionTitle;

    Button sectionBack;

    Button selectButton;

    LinearLayout selectionBar;

    View likedButton;

    View allButton;

    View albumsButton;

    View downloadedButton;

    View historyButton;

    View playlistsButton;

    Dialog playlistDialog;

    boolean likedOnly = true;

    boolean downloadedOnly = false;

    boolean playlistMode = false;

    boolean historyMode = false;

    boolean initialTabApplied;

    String activePlaylistId = "";

    String activePlaylistTitle = "";

    String searchQuery = "";

    EditText librarySearch;

    RecyclerView trackList;

    int trackLoadGeneration;

    ListController libraryLists;

    final Handler searchHandler = new Handler(Looper.getMainLooper());

    final Runnable librarySearchRefresh = () -> loadTracks();

    final Map<String, Integer> catalogScrollPositions = new HashMap<>();

    void showLibrary() {
        host.showingLogin(false);
        host.resetImages();
        if (libraryLists != null) { libraryLists.close(); libraryLists = null; }
        host.disconnectController();
        if (!initialTabApplied && !downloadedOnly) {
            String tab = host.settings().startTab(); if (tab.equals("last")) tab = host.settings().lastTab();
            likedOnly = tab.equals("liked"); downloadedOnly = tab.equals("downloaded"); historyMode = tab.equals("history");
            initialTabApplied = true;
        }
        LinearLayout screen = column();
        LinearLayout header = new LinearLayout(activity);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(16), dp(10), dp(10), dp(4));
        sectionBack = smallButton("‹"); sectionBack.setTextSize(26); sectionBack.setVisibility(View.GONE);
        header.addView(sectionBack, new LinearLayout.LayoutParams(dp(44), dp(46)));
        pageTitle = label("Мне нравится", 26, Color.WHITE);
        pageTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        pageTitle.setSingleLine(true);
        pageTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        header.addView(pageTitle, new LinearLayout.LayoutParams(0, dp(54), 1));
        Button explore = headerButton("♫", "Для вас, исполнители и альбомы"); header.addView(explore, new LinearLayout.LayoutParams(dp(44), dp(48)));
        selectButton = headerButton("✓", "Выбрать несколько треков");
        Button upload = headerButton("＋", "Загрузить музыку"); header.addView(upload, new LinearLayout.LayoutParams(dp(44), dp(48)));
        Button settingsButton = headerButton("⋯", "Настройки"); header.addView(settingsButton, new LinearLayout.LayoutParams(dp(44), dp(48)));
        LinearLayout tabs = new LinearLayout(activity);
        tabs.setPadding(dp(5), dp(3), dp(5), dp(3)); tabs.setBackgroundColor(Color.rgb(20, 23, 29));
        likedButton = navItem(R.drawable.ic_player_heart_filled, "Нравится");
        allButton = navItem(R.drawable.ic_nav_tracks, "Треки");
        albumsButton = navItem(R.drawable.ic_nav_album, "Каталог");
        playlistsButton = navItem(R.drawable.ic_nav_playlist, "Плейлисты");
        downloadedButton = navItem(R.drawable.ic_nav_download, "Офлайн");
        historyButton = navItem(R.drawable.ic_nav_history, "История");
        tabs.addView(likedButton, new LinearLayout.LayoutParams(0, dp(58), 1));
        tabs.addView(allButton, new LinearLayout.LayoutParams(0, dp(58), 1));
        tabs.addView(albumsButton, new LinearLayout.LayoutParams(0, dp(58), 1));
        tabs.addView(playlistsButton, new LinearLayout.LayoutParams(0, dp(58), 1));
        tabs.addView(downloadedButton, new LinearLayout.LayoutParams(0, dp(58), 1));
        tabs.addView(historyButton, new LinearLayout.LayoutParams(0, dp(58), 1));
        EditText search = input("Поиск по трекам, артистам и альбомам", false);
        librarySearch = search;
        search.setSingleLine(true);
        search.setTextSize(14);
        collectionHero = likedCollectionHero();
        status = label("Загрузка…", 14, Color.rgb(167, 171, 182));
        status.setPadding(dp(16), dp(4), dp(16), dp(8));
        SelectionBarViews selection = new SelectionBarViews(activity, this::smallButton,
                () -> host.bulkAddToPlaylist(adapter.selectedTracks()),
                () -> host.bulkDownload(adapter.selectedTracks()),
                () -> host.confirmBulkDelete(adapter.selectedTracks()),
                () -> adapter.setSelectionMode(false));
        selectionBar = selection.screen;
        selectionTitle = selection.title;
        RecyclerView list = new RecyclerView(activity); trackList = list;
        LinearLayoutManager listLayout = new LinearLayoutManager(activity); list.setLayoutManager(listLayout);
        adapter = new TrackAdapter(host.trackListener(), host.images(), host.offline());
        list.setAdapter(adapter);
        list.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                if (dy > 0 && libraryLists != null && libraryLists.hasMore() && !libraryLists.loading() && listLayout.findLastVisibleItemPosition() >= adapter.getItemCount() - 18) libraryLists.next();
            }
        });
        screen.addView(header);
        screen.addView(collectionHero, margin(-1, dp(148), 12, 4, 12, 10));
        screen.addView(search, margin(-1, dp(44), 12, 0, 12, 5));
        screen.addView(status);
        screen.addView(selectionBar, margin(-1, dp(56), 10, 0, 10, 5));
        screen.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        screen.addView(host.playerBar(), margin(-1, dp(76), 8, 0, 8, 6));
        screen.addView(tabs, new LinearLayout.LayoutParams(-1, dp(62)));
        setContentView(screen);
        applySystemInsets(screen);
        settingsButton.setOnClickListener(view -> host.showSettings());
        explore.setOnClickListener(view -> showCatalogBrowser());
        selectButton.setOnClickListener(view -> adapter.setSelectionMode(!adapter.selectionMode()));
        sectionBack.setOnClickListener(view -> showPlaylistChooser());
        likedButton.setOnClickListener(view -> selectLibraryTab("liked"));
        allButton.setOnClickListener(view -> selectLibraryTab("all"));
        albumsButton.setOnClickListener(view -> showAlbumBrowser());
        downloadedButton.setOnClickListener(view -> selectLibraryTab("downloaded"));
        historyButton.setOnClickListener(view -> selectLibraryTab("history"));
        playlistsButton.setOnClickListener(view -> showPlaylistChooser());
        playlistsButton.setOnLongClickListener(view -> { if (playlistMode) host.manageActivePlaylist(); else showPlaylistChooser(); return true; });
        upload.setOnClickListener(view -> host.audioPicker().launch(new String[]{"audio/*"}));
        upload.setOnLongClickListener(view -> { showUploadHistory(); return true; });
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence value, int start, int before, int count) {
                searchQuery = value.toString().trim();
                cancelLibraryRequest();
                searchHandler.removeCallbacks(librarySearchRefresh);
                searchHandler.postDelayed(librarySearchRefresh, 350);
            }
            @Override public void afterTextChanged(Editable value) {}
        });
        updateTabs();
        loadTracks();
        int generation = host.playbackSection().controllerConnectGeneration;
        PlaybackCache.warm(activity, () -> {
            if (generation == host.playbackSection().controllerConnectGeneration && !isFinishing() && !isDestroyed()) host.connectController();
        });
    }

    void showRecommendations() {
        ReadScope scope = host.newNavigationScope();
        scope.get("/recommendations", new UiCallback() {
            @Override void ok(JSONObject json) {
                Dialog dialog = new Dialog(activity);
                dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
                RecommendationsViews views = new RecommendationsViews(activity,
                        LibrarySection.this::smallButton, (path, target) -> host.images().load(path, target));
                LinearLayout screen = views.create(json, dialog::dismiss, (tracks, index, sourceName) -> {
                    if (host.playbackSection().controller == null) {
                        toast("Плеер ещё подключается");
                        return;
                    }
                    dialog.dismiss();
                    host.startQueue(tracks, index, tracks.get(index), true, sourceName);
                });
                host.ownReadDialog(dialog, scope);
                dialog.setContentView(screen);
                dialog.show();
                if (dialog.getWindow() != null) {
                    dialog.getWindow().setLayout(-1, -1);
                    dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
                }
                applySystemInsets(screen);
            }
            @Override void fail(String message) { scope.close(); toast(message); }
        });
    }

    void showCatalogBrowser(){
        ReadScope scope=host.newNavigationScope();
        scope.get("/catalog",new UiCallback(){@Override void ok(JSONObject json){
            Dialog dialog=new Dialog(activity);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);LinearLayout screen=column();screen.setPadding(dp(14),dp(8),dp(14),dp(18));LinearLayout top=new LinearLayout(activity);top.setGravity(Gravity.CENTER_VERTICAL);Button close=smallButton("‹");close.setTextSize(28);TextView heading=label("Медиатека",22,Color.WHITE);heading.setTypeface(null,android.graphics.Typeface.BOLD);heading.setGravity(Gravity.CENTER);Button forYou=smallButton("✦");forYou.setContentDescription("Для вас");top.addView(close,new LinearLayout.LayoutParams(dp(52),dp(52)));top.addView(heading,new LinearLayout.LayoutParams(0,dp(52),1));top.addView(forYou,new LinearLayout.LayoutParams(dp(52),dp(52)));screen.addView(top);ScrollView scroll=new ScrollView(activity);LinearLayout content=column();scroll.addView(content);screen.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
            JSONArray artists=json.optJSONArray("artists"),albums=json.optJSONArray("albums");content.addView(sectionTitle("ИСПОЛНИТЕЛИ"));if(artists!=null)for(int i=0;i<artists.length();i++)addCatalogRow(content,artists.optJSONObject(i),false,dialog);content.addView(sectionTitle("АЛЬБОМЫ"));if(albums!=null)for(int i=0;i<albums.length();i++)addCatalogRow(content,albums.optJSONObject(i),true,dialog);
            close.setOnClickListener(v->dialog.dismiss());forYou.setOnClickListener(v->{dialog.dismiss();showRecommendations();});host.ownReadDialog(dialog,scope);dialog.setContentView(screen);dialog.show();if(dialog.getWindow()!=null){dialog.getWindow().setLayout(-1,-1);dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);}applySystemInsets(screen);
        }@Override void fail(String message){scope.close();toast(message);}});
    }

    void showAlbumBrowser(){
        showCatalogSections("albums");
    }

    void showCatalogSections(String initialView){
        ReadScope catalogScope=host.newNavigationScope();
        Dialog dialog=new Dialog(activity);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);LinearLayout screen=column();screen.setPadding(dp(14),dp(8),dp(14),dp(18));LinearLayout top=new LinearLayout(activity);top.setGravity(Gravity.CENTER_VERTICAL);Button close=smallButton("‹");close.setTextSize(28);TextView heading=label("Каталог",22,Color.WHITE);heading.setTypeface(null,android.graphics.Typeface.BOLD);heading.setGravity(Gravity.CENTER);top.addView(close,new LinearLayout.LayoutParams(dp(52),dp(52)));top.addView(heading,new LinearLayout.LayoutParams(0,dp(52),1));top.addView(new View(activity),new LinearLayout.LayoutParams(dp(52),dp(52)));screen.addView(top);LinearLayout sections=new LinearLayout(activity);sections.setPadding(dp(4),dp(3),dp(4),dp(3));sections.setBackground(round(Color.rgb(25,28,35),13));Button albums=smallButton("Альбомы"),artists=smallButton("Исполнители");sections.addView(albums,new LinearLayout.LayoutParams(0,dp(44),1));sections.addView(artists,new LinearLayout.LayoutParams(0,dp(44),1));screen.addView(sections,margin(-1,dp(50),0,4,0,8));
        EditText search=input("Название альбома или исполнитель",false);search.setTextSize(14);screen.addView(search,margin(-1,dp(46),0,0,0,8));TextView state=label("Загрузка…",13,Color.rgb(167,171,182));screen.addView(state,margin(-1,dp(30),4,0,4,4));ScrollView scroll=new ScrollView(activity);LinearLayout content=column();scroll.addView(content);screen.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        class CatalogLoader {
            String view=initialView.equals("artists")?"artists":"albums";
            final Runnable refresh=this::reset;
            final ListController lists=new ListController(catalogScope,new ListController.Listener(){
                public void loading(boolean first,boolean retained){
                    if(first&&!retained)content.removeAllViews();state.setOnClickListener(null);
                    state.setText(first?"Загрузка…":"Загружаем ещё…");
                }
                public void loaded(List<JSONObject> items,boolean first,int offset,int total,boolean hasMore){
                    if(first)content.removeAllViews();
                    for(JSONObject item:items){if(view.equals("albums"))addAlbumCard(content,item,dialog);else addArtistCard(content,item,dialog);}
                    state.setText(total==0?(view.equals("albums")?"Альбомы не найдены":"Исполнители не найдены"):"Показано "+offset+" из "+total);
                    scroll.post(()->{if(!dialog.isShowing())return;if(first)scroll.scrollTo(0,catalogScrollPositions.getOrDefault(view,0));if(hasMore&&content.getHeight()-scroll.getScrollY()<=scroll.getHeight()+dp(320))next();});
                }
                public void failed(int code,String message,boolean retained){
                    if(code==401){host.api().clearSession();dialog.dismiss();host.showLogin();return;}
                    state.setText((code==403?"Недостаточно прав":message)+" · Нажми, чтобы повторить");state.setOnClickListener(v->lists.retry());
                }
            });
            void select(String nextView){
                searchHandler.removeCallbacks(refresh);lists.invalidate();
                if(!nextView.equals(view)||content.getChildCount()>0)catalogScrollPositions.put(view,scroll.getScrollY());
                view=nextView;albums.setTextColor(view.equals("albums")?Color.rgb(255,77,115):Color.WHITE);artists.setTextColor(view.equals("artists")?Color.rgb(255,77,115):Color.WHITE);
                albums.setBackground(round(view.equals("albums")?Color.rgb(57,31,43):Color.TRANSPARENT,11));artists.setBackground(round(view.equals("artists")?Color.rgb(57,31,43):Color.TRANSPARENT,11));
                search.setHint(view.equals("albums")?"Название альбома или исполнитель":"Имя исполнителя");
                if(search.length()>0)search.setText("");else reset();
            }
            void reset(){String query=search.getText().toString().trim(),selected=view;
                String base="/catalog?view="+selected+"&limit=50"+(query.isEmpty()?"":"&q="+Uri.encode(query));
                lists.load(new ListController.Source(base,offset->base+"&offset="+offset));
            }
            void cancel(){catalogScrollPositions.put(view,scroll.getScrollY());lists.close();}
            void next(){lists.next();}
        }
        CatalogLoader loader=new CatalogLoader();Runnable refresh=loader.refresh;
        albums.setOnClickListener(v->loader.select("albums"));artists.setOnClickListener(v->loader.select("artists"));
        scroll.setOnScrollChangeListener((view,x,y,oldX,oldY)->{catalogScrollPositions.put(loader.view,y);if(y>oldY&&content.getHeight()-y<=scroll.getHeight()+dp(320))loader.next();});search.addTextChangedListener(new TextWatcher(){@Override public void beforeTextChanged(CharSequence value,int start,int count,int after){}@Override public void onTextChanged(CharSequence value,int start,int before,int count){loader.lists.invalidate();catalogScrollPositions.put(loader.view,0);searchHandler.removeCallbacks(refresh);searchHandler.postDelayed(refresh,300);}@Override public void afterTextChanged(Editable value){}});close.setOnClickListener(v->dialog.dismiss());host.registerReadDialog(dialog);dialog.setOnDismissListener(v->{host.unregisterReadDialog(dialog);loader.cancel();searchHandler.removeCallbacks(refresh);updateTabs();});dialog.setContentView(screen);dialog.show();if(dialog.getWindow()!=null){dialog.getWindow().setLayout(-1,-1);dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);}applySystemInsets(screen);setNavActive(albumsButton,true);loader.select(initialView);
    }

    CatalogCardViews catalogCards() {
        return new CatalogCardViews(activity, (path, target) -> host.images().load(path, target));
    }

    void addAlbumCard(LinearLayout content, JSONObject item, Dialog parent) {
        if (item == null) return;
        View card = catalogCards().album(item, () -> {
            parent.dismiss();
            showAlbumCollectionPage(item.optString("artist"), item.optString("name"), item.optLong("id"));
        });
        content.addView(card, margin(-1, dp(80), 0, 0, 0, 9));
    }

    void addArtistCard(LinearLayout content, JSONObject item, Dialog parent) {
        if (item == null) return;
        View card = catalogCards().artist(item, () -> {
            parent.dismiss();
            showCollectionPage(item.optString("name"), "", item.optLong("id"), 0, "artists");
        });
        content.addView(card, margin(-1, dp(80), 0, 0, 0, 9));
    }

    void addArtistAlbumSection(LinearLayout target, JSONArray items, String role, String title,
                                       String artist, long artistId, Dialog parent) {
        catalogCards().artistAlbumSection(target, items, role, title, item -> {
            parent.dismiss();
            showCollectionPage(artist, item.optString("name"), artistId, item.optLong("id"));
        });
    }

    void showAlbumCollectionPage(String artist,String album,long albumId){
        showCollectionPage(artist,album,0,albumId,"albums");
    }

    void addCatalogRow(LinearLayout content, JSONObject item, boolean album, Dialog parent) {
        if (item == null) return;
        View row = catalogCards().compact(item, album, () -> {
            parent.dismiss();
            showCollectionPage(item.optString("artist", item.optString("name")), album ? item.optString("name") : "",
                    album ? 0 : item.optLong("id"), album ? item.optLong("id") : 0);
        });
        content.addView(row, margin(-1, dp(70), 0, 0, 0, 8));
    }

    void showCollectionPage(String artist,String album){showCollectionPage(artist,album,0,0);}

    void showCollectionPage(String artist,String album,long artistId){showCollectionPage(artist,album,artistId,0);}

    void showCollectionPage(String artist,String album,long artistId,long albumId){showCollectionPage(artist,album,artistId,albumId,"");}

    void showCollectionPage(String artist, String album, long artistId, long albumId, String returnToCatalog) {
        ReadScope scope = host.newNavigationScope();
        String path = "/tracks?queue=1&limit=10000&sort=" + (album.isEmpty() ? "popular" : "album")
                + "&artist=" + Uri.encode(artist)
                + (album.isEmpty() && artistId > 0 ? "&artist_id=" + artistId : "")
                + (album.isEmpty() ? "" : "&album=" + Uri.encode(album))
                + (albumId > 0 ? "&album_id=" + albumId : "");
        scope.get(path, new UiCallback() {
            @Override void ok(JSONObject json) {
                List<Track> tracks = CollectionTrackViews.order(host.tracksFrom(json), album.isEmpty() && artistId > 0);
                Dialog dialog = new Dialog(activity);
                dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
                CollectionPageViews views = new CollectionPageViews(activity,
                        LibrarySection.this::button, LibrarySection.this::smallButton,
                        (image, target) -> host.images().load(image, target));
                CollectionPageViews.Page page = views.create(artist, album, tracks, album.isEmpty() && artistId > 0,
                        new CollectionPageViews.Actions() {
                            public void back() {
                                dialog.dismiss();
                                if (returnToCatalog.isEmpty()) showCatalogBrowser(); else showCatalogSections(returnToCatalog);
                            }
                            public void play(boolean shuffle) {
                                dialog.dismiss();
                                host.startQueue(tracks, 0, tracks.get(0), true, album.isEmpty() ? artist : album, shuffle);
                            }
                            public void download() { host.bulkDownload(tracks); }
                        });
                new CollectionTrackViews(activity).append(page.tracks, tracks, !album.isEmpty(),
                        LibrarySection.this::collectionLikeButton, LibrarySection.this::collectionDownloadButton,
                        (track, position) -> {
                            dialog.dismiss();
                            host.startQueue(tracks, position, track, true,
                                    (album.isEmpty() ? "Исполнитель · " : "Альбом · ") + (album.isEmpty() ? artist : album));
                        });
                host.ownReadDialog(dialog, scope);
                dialog.setContentView(page.screen);
                dialog.show();
                if (dialog.getWindow() != null) {
                    dialog.getWindow().setLayout(-1, -1);
                    dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
                }
                applySystemInsets(page.screen);
                if (album.isEmpty() && artistId > 0) scope.get("/artists/" + artistId, new UiCallback() {
                    @Override void ok(JSONObject card) {
                        views.bindArtist(page, card);
                        JSONArray albums = card.optJSONArray("albums");
                        if (albums != null && albums.length() > 0) {
                            page.relatedAlbums.removeAllViews();
                            addArtistAlbumSection(page.relatedAlbums, albums, "primary", "АЛЬБОМЫ", artist, artistId, dialog);
                            addArtistAlbumSection(page.relatedAlbums, albums, "featured", "С УЧАСТИЕМ", artist, artistId, dialog);
                            page.relatedAlbums.setVisibility(page.relatedAlbums.getChildCount() > 0 ? View.VISIBLE : View.GONE);
                        }
                    }
                    @Override void fail(String message) {}
                });
                if (!album.isEmpty() && albumId > 0) scope.get("/albums/" + albumId, new UiCallback() {
                    @Override void ok(JSONObject card) {
                        views.bindAlbum(page, card, () -> {
                            dialog.dismiss();
                            showCollectionPage(card.optString("artist", artist), "", card.optLong("artist_id"), 0, "artists");
                        });
                    }
                    @Override void fail(String message) {}
                });
            }
            @Override void fail(String message) { scope.close(); toast(message); }
        });
    }

    View likedCollectionHero() {
        LinearLayout hero = new LinearLayout(activity);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.CENTER_VERTICAL);
        hero.setPadding(dp(18), dp(14), dp(14), dp(12));
        GradientDrawable background = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{Color.rgb(100, 35, 67), Color.rgb(47, 30, 54), Color.rgb(25, 28, 35)});
        background.setCornerRadius(dp(20));
        hero.setBackground(background);
        TextView eyebrow = label("ВАША КОЛЛЕКЦИЯ", 10, Color.rgb(255, 176, 198));
        eyebrow.setTypeface(null, android.graphics.Typeface.BOLD);
        TextView title = label("Мне нравится", 22, Color.WHITE);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        collectionMeta = label("Загружаем любимые треки…", 12, Color.rgb(215, 204, 213));
        LinearLayout actions = new LinearLayout(activity);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        Button play = button("▶  Слушать");
        play.setTextSize(13); play.setTypeface(null, android.graphics.Typeface.BOLD);
        Button shuffle = smallButton("Перемешать");
        shuffle.setTextSize(13); shuffle.setBackground(round(Color.argb(100, 255, 255, 255), 16));
        actions.addView(play, new LinearLayout.LayoutParams(0, dp(42), 1));
        actions.addView(shuffle, margin(dp(124), dp(42), 8, 0, 0, 0));
        hero.addView(eyebrow, new LinearLayout.LayoutParams(-1, dp(18)));
        hero.addView(title, new LinearLayout.LayoutParams(-1, dp(31)));
        hero.addView(collectionMeta, new LinearLayout.LayoutParams(-1, dp(24)));
        hero.addView(actions, new LinearLayout.LayoutParams(-1, dp(42)));
        play.setOnClickListener(v -> host.playCurrentCollection(false));
        shuffle.setOnClickListener(v -> host.playCurrentCollection(true));
        return hero;
    }

    void resetLibrarySearch() {
        searchQuery = "";
        if (librarySearch != null && librarySearch.length() > 0) librarySearch.setText("");
        searchHandler.removeCallbacks(librarySearchRefresh);
        cancelLibraryRequest();
    }

    void selectLibraryTab(String tab) {
        boolean nextHistory = tab.equals("history"), nextDownloaded = tab.equals("downloaded"), nextLiked = tab.equals("liked");
        boolean changed = playlistMode || historyMode != nextHistory || downloadedOnly != nextDownloaded || likedOnly != nextLiked;
        if (changed) resetLibrarySearch();
        else searchHandler.removeCallbacks(librarySearchRefresh);
        host.settings().putString("last_tab", tab);
        historyMode = nextHistory; downloadedOnly = nextDownloaded; likedOnly = nextLiked; playlistMode = false;
        updateTabs(); loadTracks();
    }

    void updateTabs() {
        setNavActive(likedButton, !historyMode && !downloadedOnly && likedOnly);
        setNavActive(allButton, !historyMode && !playlistMode && !downloadedOnly && !likedOnly);
        setNavActive(albumsButton, false);
        setNavActive(playlistsButton, playlistMode);
        setNavActive(downloadedButton, downloadedOnly);
        setNavActive(historyButton, historyMode);
        if (pageTitle != null) pageTitle.setText(playlistMode ? activePlaylistTitle : historyMode ? "История" : downloadedOnly ? "Офлайн" : likedOnly ? "Мне нравится" : "Все треки");
        if (sectionBack != null) sectionBack.setVisibility(playlistMode ? View.VISIBLE : View.GONE);
        if (collectionHero != null) collectionHero.setVisibility(!historyMode && !playlistMode && !downloadedOnly && likedOnly ? View.VISIBLE : View.GONE);
    }

    void loadTracks() {
        cancelLibraryRequest();
        status.setOnClickListener(null);
        final String loadOrigin = host.api().origin(), loadCookie = host.api().cookie();
        if (downloadedOnly) {
            if (libraryLists != null) { libraryLists.close(); libraryLists = null; }
            final int generation = trackLoadGeneration;
            final String query = searchQuery.toLowerCase(java.util.Locale.getDefault());
            status.setText("Проверяем доступную без сети музыку…");
            host.catalogExecutor().execute(() -> {
                List<Track> savedTracks = host.offline().all();
                Map<String, Track> available = new java.util.LinkedHashMap<>();
                for (Track track : savedTracks) available.put(track.id, track);
                for (Track track : host.smartCacheCatalog().available(PlaybackCache.get(activity))) available.putIfAbsent(track.id, track);
                runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || generation != trackLoadGeneration || !downloadedOnly
                        || !loadOrigin.equals(host.api().origin()) || !loadCookie.equals(host.api().cookie())) return;
                List<Track> tracks = new ArrayList<>();
                for (Track track : available.values()) {
                    String searchable = (track.title + " " + track.artist + " " + track.album).toLowerCase(java.util.Locale.getDefault());
                    if (query.isEmpty() || searchable.contains(query)) tracks.add(track);
                }
                adapter.setTracks(tracks);
                status.setText(tracks.isEmpty() ? (query.isEmpty() ? "Офлайн-треков пока нет" : "Ничего не найдено") : tracks.size() + " доступно без сети");
                });
            });
            return;
        }
        ensureLibraryLists();
        final String query = searchQuery.toLowerCase(java.util.Locale.getDefault());
        if (historyMode) libraryLists.load(new ListController.Source("history:" + query, offset -> "/history", false,
                item -> query.isEmpty() || (item.optString("title") + " " + item.optString("artist") + " " + item.optString("album")).toLowerCase(java.util.Locale.getDefault()).contains(query)));
        else {
            final String path = libraryQuery("newest", false, 0, 100, "");
            libraryLists.load(new ListController.Source(path, offset -> path.replace("&offset=0&", "&offset=" + offset + "&")));
        }
    }

    String libraryQuery(String sort, boolean queue, int offset, int limit, String seed) {
        String endpoint = playlistMode ? "/tracks" : likedOnly ? "/favorites" : "/library";
        String path = endpoint + "?sort=" + sort + "&offset=" + offset + "&limit=" + limit + (queue ? "&queue=1" : "") + (playlistMode ? "&playlist_id=" + Uri.encode(activePlaylistId) : !likedOnly ? "&scope="+host.settings().libraryScope() : "");
        if (!searchQuery.isEmpty()) path += "&q=" + Uri.encode(searchQuery);
        if (!seed.isEmpty()) path += "&seed=" + Uri.encode(seed);
        return path;
    }

    void ensureLibraryLists() {
        if (libraryLists != null) return;
        libraryLists = new ListController(host.newReadScope(), new ListController.Listener() {
            public void loading(boolean first, boolean retained) {
                if (first && !retained) adapter.setTracks(new ArrayList<>());
                status.setOnClickListener(null);
                status.setText(historyMode ? "Загрузка истории…" : first ? "Загрузка…" : "Загружаем ещё…");
            }
            public void loaded(List<JSONObject> items, boolean first, int offset, int total, boolean hasMore) {
                List<Track> tracks = new ArrayList<>();
                for (JSONObject item : items) tracks.add(new Track(item));
                if (first) adapter.setTracks(tracks); else adapter.appendTracks(tracks);
                status.setText(historyMode ? (tracks.isEmpty() ? "История пока пуста" : tracks.size() + " недавних треков")
                    : total == 0 ? (!searchQuery.isEmpty() ? "Ничего не найдено" : playlistMode ? "В этом плейлисте пока нет треков" : likedOnly ? "Здесь появятся отмеченные сердечком треки" : "Медиатека пуста") : "Показано " + offset + " из " + total);
                if (collectionMeta != null && likedOnly) collectionMeta.setText(total == 0 ? "Здесь появятся любимые песни" : total + " " + trackWord(total));
            }
            public void failed(int code, String message, boolean retained) {
                if (code == 401) { host.api().clearSession(); host.showLogin(); return; }
                if (code == 0 && !retained && (host.offline().hasTracks() || host.smartCacheCatalog().hasEntries())) {
                    historyMode = false; playlistMode = false; downloadedOnly = true; likedOnly = false; updateTabs(); loadTracks();
                } else {
                    status.setText((code == 403 ? "Недостаточно прав" : message) + " · Нажми, чтобы повторить");
                    status.setOnClickListener(view -> { if (libraryLists != null) libraryLists.retry(); });
                }
            }
        });
    }

    String currentQueueSource() {
        if (downloadedOnly) return "Офлайн";
        if (historyMode) return "Недавно слушали";
        if (playlistMode) return "Плейлист · " + activePlaylistTitle;
        String scopeSuffix=!likedOnly&&!host.settings().libraryScope().equals("all")?" · "+libraryScopeName(host.settings().libraryScope()):"";
        if (!searchQuery.isEmpty()) return "Поиск · " + searchQuery+scopeSuffix;
        return likedOnly ? "Мне нравится" : "Все треки"+scopeSuffix;
    }

    void showPlaylistChooser() {
        ReadScope scope = host.newNavigationScope();
        scope.get("/playlists", new UiCallback() {
            @Override void ok(JSONObject json) {
                if (playlistDialog != null) playlistDialog.dismiss();
                final Dialog dialog = new Dialog(activity);
                playlistDialog = dialog;
                dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
                PlaylistChooserViews views = new PlaylistChooserViews(activity,
                        LibrarySection.this::smallButton, host.images()::load, MusicText::formatDuration);
                LinearLayout screen = views.create(json.optJSONArray("items"), dialog::dismiss,
                        () -> {
                            if (!acceptsResponse()) return;
                            dialog.dismiss(); host.promptNewPlaylist();
                        }, (id, title) -> {
                            if (!acceptsResponse()) return;
                            if (!playlistMode || !activePlaylistId.equals(id)) resetLibrarySearch();
                            else searchHandler.removeCallbacks(librarySearchRefresh);
                            activePlaylistId = id; activePlaylistTitle = title;
                            historyMode = false; playlistMode = true; downloadedOnly = false; likedOnly = false;
                            dialog.dismiss(); updateTabs(); loadTracks();
                        }, (id, title) -> {
                            if (!acceptsResponse()) return;
                            activePlaylistId = id; activePlaylistTitle = title;
                            dialog.dismiss(); host.manageActivePlaylist();
                        });
                dialog.setContentView(screen);
                host.registerReadDialog(dialog);
                dialog.setOnDismissListener(dismissed -> {
                    host.unregisterReadDialog(dialog); scope.close();
                    if (playlistDialog == dialog) playlistDialog = null;
                });
                dialog.show();
                if (dialog.getWindow() != null) {
                    dialog.getWindow().setLayout(-1, -1);
                    dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
                }
                applySystemInsets(screen);
            }
            @Override void fail(String message) { scope.close(); toast(message); }
        });
    }

    void showUploadHistory() {
        host.api().get("/uploads", new UiCallback() {
            @Override void ok(JSONObject json) {
                JSONArray items = json.optJSONArray("items"); int count = items == null ? 0 : items.length();
                if (count == 0) { new AlertDialog.Builder(activity).setTitle("Загрузки").setMessage("История пока пуста").setPositiveButton("Закрыть", null).show(); return; }
                String[] rows = UploadHistoryPresentation.rows(items);
                new AlertDialog.Builder(activity).setTitle("Последние загрузки").setItems(rows, null).setPositiveButton("Закрыть", null).show();
            }
            @Override void fail(String message) { toast(message); }
        });
    }

    void cancelLibraryRequest() {
        trackLoadGeneration++;
        if (libraryLists != null) libraryLists.invalidate();
    }

    void close() {
        cancelLibraryRequest();
        if (libraryLists != null) { libraryLists.close(); libraryLists = null; }
        searchHandler.removeCallbacksAndMessages(null);
    }

    Button collectionDownloadButton(Track track) {
        final SessionUiCallback owner = viewOwner();
        Button button = smallButton(host.offline().contains(track.id) ? "✓" : "↓");
        button.setOnClickListener(view -> {
            if (!owner.acceptsResponse()) return;
            if (host.offline().contains(track.id)) { host.offline().remove(track.id); button.setText("↓"); }
            else { host.downloadTrack(track, true); button.setText("…"); }
        });
        return button;
    }

    ImageButton collectionLikeButton(Track track) {
        final SessionUiCallback owner = viewOwner();
        ImageButton button=iconButton(R.drawable.ic_player_heart,"Добавить в Мне нравится",Color.TRANSPARENT);
        button.setPadding(dp(8),dp(8),dp(8),dp(8));
        LikeIcon.bind(button,track.liked,LikeIcon.ACCENT);
        button.setOnClickListener(v->{
            if (!owner.acceptsResponse()) return;
            boolean next=!track.liked;button.setEnabled(false);LikeIcon.bind(button,next,LikeIcon.ACCENT);
            host.setTrackLiked(track,next,-1,()->{LikeIcon.bind(button,track.liked,LikeIcon.ACCENT);button.setEnabled(true);});
        });
        return button;
    }

    private SessionUiCallback viewOwner() {
        return new UiCallback() {
            @Override void ok(JSONObject json) {}
            @Override void fail(String message) {}
        };
    }
}
