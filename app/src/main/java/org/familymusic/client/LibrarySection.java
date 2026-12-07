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
        boolean connectRemoteActive();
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

    private String hub = "";
    private String destination = "library";
    private NavigationHubViews navigationViews;
    private View hubContent;
    private ReadScope hubScope;
    private Button uploadAction;

    View libraryButton;

    View searchButton;

    View listenButton;

    boolean waveMode;

    View waveContent;

    WaveViews waveViews;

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

    private String startupTab() {
        String tab = host.settings().startTab();
        return tab.equals("last") ? host.settings().lastTab() : tab;
    }

    private void applyStartupTab() {
        if (initialTabApplied) return;
        String tab = startupTab();
        waveMode = tab.equals("wave");
        destination = waveMode ? "listen" : "library";
        likedOnly = tab.equals("liked");
        downloadedOnly = tab.equals("downloaded");
        historyMode = tab.equals("history");
        playlistMode = false;
        initialTabApplied = true;
    }

    void finishStartupVerification() {
        if (initialTabApplied) return;
        applyStartupTab();
        if (startupTab().equals("listen")) showHub("listen");
        else { updateTabs(); loadTracks(); }
    }

    void showLibrary() {
        leaveHub();
        host.showingLogin(false);
        host.resetImages();
        if (waveViews != null) waveViews.close();
        if (libraryLists != null) { libraryLists.close(); libraryLists = null; }
        host.disconnectController();
        boolean openHome = !initialTabApplied && startupTab().equals("listen");
        if (!downloadedOnly || startupTab().equals("wave") || openHome) applyStartupTab();
        LinearLayout screen = column();
        screen.setBackgroundColor(activity.getColor(R.color.signal_background));
        LinearLayout header = new LinearLayout(activity);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(16), dp(10), dp(10), dp(4));
        sectionBack = headerButton("‹", "Назад");
        sectionBack.setTextSize(28);
        sectionBack.setVisibility(View.GONE);
        LinearLayout.LayoutParams backLayout = new LinearLayout.LayoutParams(dp(48), dp(48));
        backLayout.setMarginEnd(dp(8));
        header.addView(sectionBack, backLayout);
        pageTitle = label("Мне нравится", 24, activity.getColor(R.color.signal_text));
        pageTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        pageTitle.setMaxLines(2);
        pageTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        pageTitle.setMinHeight(dp(54));
        header.addView(pageTitle, new LinearLayout.LayoutParams(0, -2, 1));
        selectButton = headerButton("✓", "Выбрать несколько треков");
        Button upload = headerButton("＋", "Загрузить музыку"); header.addView(upload, new LinearLayout.LayoutParams(dp(48), dp(48)));
        Button settingsButton = headerButton("⋯", "Настройки"); header.addView(settingsButton, new LinearLayout.LayoutParams(dp(48), dp(48)));
        for (Button action : new Button[]{sectionBack, selectButton, upload, settingsButton}) {
            action.setTextColor(activity.getColor(R.color.signal_text));
        }
        LinearLayout tabs = new LinearLayout(activity);
        tabs.setPadding(dp(4), dp(2), dp(4), dp(3));
        tabs.setBackground(round(Color.TRANSPARENT, 14));
        listenButton = navItem(R.drawable.ic_nav_listen, "Слушать");
        searchButton = navItem(R.drawable.ic_nav_search, "Поиск");
        libraryButton = navItem(R.drawable.ic_nav_album, "Библиотека");
        tabs.addView(listenButton, new LinearLayout.LayoutParams(0, dp(64), 1));
        tabs.addView(searchButton, new LinearLayout.LayoutParams(0, dp(64), 1));
        tabs.addView(libraryButton, new LinearLayout.LayoutParams(0, dp(64), 1));
        uploadAction = upload;
        EditText search = input("Поиск музыки", false);
        librarySearch = search;
        search.setContentDescription("Поиск музыки");
        search.setSingleLine(true);
        search.setMinHeight(dp(52));
        search.setTextSize(14);
        search.setTextColor(activity.getColor(R.color.signal_text));
        search.setHintTextColor(activity.getColor(R.color.signal_muted));
        GradientDrawable searchSurface = round(activity.getColor(R.color.signal_surface), 14);
        searchSurface.setStroke(dp(1), activity.getColor(R.color.signal_outline));
        search.setBackground(searchSurface);
        android.graphics.drawable.Drawable magnifier = activity.getDrawable(android.R.drawable.ic_menu_search);
        if (magnifier != null) {
            magnifier = magnifier.mutate();
            magnifier.setTint(activity.getColor(R.color.signal_muted));
            magnifier.setBounds(0, 0, dp(20), dp(20));
            search.setCompoundDrawablesRelative(magnifier, null, null, null);
            search.setCompoundDrawablePadding(dp(10));
        }
        collectionHero = likedCollectionHero();
        status = label("Загрузка…", 14, activity.getColor(R.color.signal_muted));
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
        screen.addView(collectionHero, margin(-1, -2, 12, 4, 12, 12));
        screen.addView(search, margin(-1, -2, 12, 0, 12, 5));
        screen.addView(status);
        screen.addView(selectionBar, margin(-1, dp(56), 10, 0, 10, 5));
        screen.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        waveViews = host.playbackSection().wavePage();
        waveContent = host.playbackSection().createWavePage(waveViews);
        waveContent.setVisibility(View.GONE);
        screen.addView(waveContent, new LinearLayout.LayoutParams(-1, 0, 1));
        navigationViews = new NavigationHubViews(activity, route -> openHubRoute(route),
                query -> {
                    destination = "search";
                    selectLibraryTab("all");
                    librarySearch.setText(query);
                });
        hubContent = navigationViews.screen;
        hubContent.setVisibility(View.GONE);
        screen.addView(hubContent, new LinearLayout.LayoutParams(-1, 0, 1));
        screen.addView(host.playerBar(), margin(-1, -2, 8, 0, 8, 6));
        screen.addView(tabs, margin(-1, -2, 4, 0, 4, 0));
        setContentView(screen);
        applySystemInsets(screen);
        settingsButton.setOnClickListener(view -> host.showSettings());
        selectButton.setOnClickListener(view -> adapter.setSelectionMode(!adapter.selectionMode()));
        sectionBack.setOnClickListener(view -> showHub(waveMode ? "listen" : "library"));
        libraryButton.setOnClickListener(view -> showHub("library"));
        searchButton.setOnClickListener(view -> showHub("search"));
        listenButton.setOnClickListener(view -> showHub("listen"));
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
        if (openHome) showHub("listen");
        else { updateTabs(); loadTracks(); }
        int generation = host.playbackSection().controllerConnectGeneration;
        PlaybackCache.warm(activity, () -> {
            if (generation == host.playbackSection().controllerConnectGeneration && !isFinishing() && !isDestroyed()) host.connectController();
        });
    }

    void showDiscoveries() { showDiscoveries(false); }

    private void showDiscoveries(boolean autoStart) {
        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        final DiscoveryPageViews[] page = new DiscoveryPageViews[1];
        page[0] = new DiscoveryPageViews(activity, () -> {
            if (host.connectRemoteActive()) { page[0].message("Сначала передайте воспроизведение на телефон"); return; }
            DiscoveryPlayback discovery = PlaybackService.discovery();
            if (discovery == null) { page[0].message("Плеер подключается. Попробуйте ещё раз."); return; }
            discovery.start();
        }, () -> host.playbackSection().openFullPlayer(),
                (path, image) -> host.images().load(path, image), track -> {
                    if (host.connectRemoteActive()) { page[0].message("Сначала передайте воспроизведение на телефон"); return; }
                    DiscoveryPlayback discovery = PlaybackService.discovery();
                    if (discovery != null) discovery.select(track.id);
                }, (track, liked, completed) -> host.setTrackLiked(track, liked, -1, completed));
        page[0].setFeedback((track, blocked, completed) -> {
            DiscoveryPlayback discovery = PlaybackService.discovery();
            if (discovery == null) completed.accept("Плеер недоступен");
            else discovery.feedback(track,blocked,completed);
        });
        Handler handler = new Handler(Looper.getMainLooper());
        Runnable refresh = new Runnable() {
            public void run() {
                if (!dialog.isShowing() || !host.uiAlive()) return;
                DiscoveryPlayback discovery = PlaybackService.discovery();
                if (discovery == null) page[0].bind(java.util.Collections.emptyList(), null, false, false, "Плеер подключается…");
                else page[0].bind(discovery.queue(), discovery.current(), discovery.playing(), discovery.loading(), discovery.status());
                handler.postDelayed(this, 700);
            }
        };
        page[0].close.setOnClickListener(view -> dialog.dismiss());
        host.registerReadDialog(dialog);
        dialog.setOnDismissListener(view -> {
            handler.removeCallbacksAndMessages(null);
            host.unregisterReadDialog(dialog);
        });
        dialog.setContentView(page[0].screen);
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(-1, -1);
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }
        applySystemInsets(page[0].screen);
        handler.post(refresh);
        if (autoStart) page[0].startListening();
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
            Dialog dialog=new Dialog(activity);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);LinearLayout screen=column();screen.setPadding(dp(14),dp(8),dp(14),dp(18));LinearLayout top=new LinearLayout(activity);top.setGravity(Gravity.CENTER_VERTICAL);Button close=smallButton("‹");close.setTextSize(28);TextView heading=label("Медиатека",22,activity.getColor(R.color.signal_text));heading.setTypeface(null,android.graphics.Typeface.BOLD);heading.setGravity(Gravity.CENTER);Button forYou=smallButton("✦");forYou.setContentDescription("Для вас");top.addView(close,new LinearLayout.LayoutParams(dp(52),dp(52)));top.addView(heading,new LinearLayout.LayoutParams(0,dp(52),1));top.addView(forYou,new LinearLayout.LayoutParams(dp(52),dp(52)));screen.addView(top);ScrollView scroll=new ScrollView(activity);LinearLayout content=column();scroll.addView(content);screen.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
            JSONArray artists=json.optJSONArray("artists"),albums=json.optJSONArray("albums");content.addView(sectionTitle("ИСПОЛНИТЕЛИ"));if(artists!=null)for(int i=0;i<artists.length();i++)addCatalogRow(content,artists.optJSONObject(i),false,dialog);content.addView(sectionTitle("АЛЬБОМЫ"));if(albums!=null)for(int i=0;i<albums.length();i++)addCatalogRow(content,albums.optJSONObject(i),true,dialog);
            close.setOnClickListener(v->dialog.dismiss());forYou.setOnClickListener(v->{dialog.dismiss();showRecommendations();});host.ownReadDialog(dialog,scope);dialog.setContentView(screen);dialog.show();if(dialog.getWindow()!=null){dialog.getWindow().setLayout(-1,-1);dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);}applySystemInsets(screen);
        }@Override void fail(String message){scope.close();toast(message);}});
    }

    void showAlbumBrowser(){
        showCatalogSections("albums");
    }

    void showCatalogSections(String initialView){
        ReadScope catalogScope = host.newNavigationScope();
        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout screen = column();
        screen.setPadding(dp(14), dp(8), dp(14), dp(14));
        LinearLayout top = new LinearLayout(activity);
        top.setGravity(Gravity.CENTER_VERTICAL);
        Button close = headerButton("‹", "Назад");
        TextView heading = label("Каталог", 26, activity.getColor(R.color.signal_text));
        heading.setTypeface(null, android.graphics.Typeface.BOLD);
        ScreenHeader.bind(top, close, heading, null);
        screen.addView(top, margin(-1, -2, 0, 0, 0, 8));

        EditText search = input("Название альбома или исполнитель", false);
        search.setTextSize(14);
        search.setContentDescription("Поиск по каталогу");
        GradientDrawable field = round(activity.getColor(R.color.signal_surface), 14);
        field.setStroke(dp(1), activity.getColor(R.color.signal_outline));
        search.setBackground(field);
        screen.addView(search, margin(-1, dp(48), 0, 0, 0, 8));

        LinearLayout sections = new LinearLayout(activity);
        sections.setPadding(dp(4), dp(4), dp(4), dp(4));
        sections.setBackground(round(activity.getColor(R.color.signal_surface), 14));
        Button albums = smallButton("Альбомы"), artists = smallButton("Исполнители");
        albums.setTextSize(14);
        artists.setTextSize(14);
        albums.setMinHeight(dp(48));
        artists.setMinHeight(dp(48));
        sections.addView(albums, margin(0, -2, 0, 0, 4, 0, 1));
        sections.addView(artists, margin(0, -2, 4, 0, 0, 0, 1));
        screen.addView(sections, margin(-1, -2, 0, 0, 0, 8));

        TextView state = label("Загрузка…", 13, activity.getColor(R.color.signal_muted));
        state.setPadding(dp(4), dp(3), dp(4), dp(6));
        screen.addView(state, new LinearLayout.LayoutParams(-1, -2));
        ScrollView scroll = new ScrollView(activity);
        LinearLayout content = column();
        scroll.addView(content);
        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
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
                view=nextView;albums.setSelected(view.equals("albums"));artists.setSelected(view.equals("artists"));
                albums.setTextColor(view.equals("albums")?activity.getColor(R.color.signal_accent):activity.getColor(R.color.signal_text));artists.setTextColor(view.equals("artists")?activity.getColor(R.color.signal_accent):activity.getColor(R.color.signal_text));
                albums.setBackground(round(view.equals("albums")?activity.getColor(R.color.signal_selected):Color.TRANSPARENT,11));artists.setBackground(round(view.equals("artists")?activity.getColor(R.color.signal_selected):Color.TRANSPARENT,11));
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
        scroll.setOnScrollChangeListener((view,x,y,oldX,oldY)->{catalogScrollPositions.put(loader.view,y);if(y>oldY&&content.getHeight()-y<=scroll.getHeight()+dp(320))loader.next();});search.addTextChangedListener(new TextWatcher(){@Override public void beforeTextChanged(CharSequence value,int start,int count,int after){}@Override public void onTextChanged(CharSequence value,int start,int before,int count){loader.lists.invalidate();catalogScrollPositions.put(loader.view,0);searchHandler.removeCallbacks(refresh);searchHandler.postDelayed(refresh,300);}@Override public void afterTextChanged(Editable value){}});close.setOnClickListener(v->dialog.dismiss());host.registerReadDialog(dialog);dialog.setOnDismissListener(v->{host.unregisterReadDialog(dialog);loader.cancel();searchHandler.removeCallbacks(refresh);updateTabs();});dialog.setContentView(screen);dialog.show();if(dialog.getWindow()!=null){dialog.getWindow().setLayout(-1,-1);dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);}applySystemInsets(screen);loader.select(initialView);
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
        content.addView(card, margin(-1, -2, 0, 0, 0, 8));
    }

    void addArtistCard(LinearLayout content, JSONObject item, Dialog parent) {
        if (item == null) return;
        View card = catalogCards().artist(item, () -> {
            parent.dismiss();
            showCollectionPage(item.optString("name"), "", item.optLong("id"), 0, "artists");
        });
        content.addView(card, margin(-1, -2, 0, 0, 0, 8));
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
        row.setMinimumHeight(dp(70));
        content.addView(row, margin(-1, -2, 0, 0, 0, 8));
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
        GradientDrawable background = round(activity.getColor(R.color.signal_surface), 14);
        background.setStroke(dp(1), activity.getColor(R.color.signal_outline));
        hero.setBackground(background);
        collectionMeta = label("Загружаем любимые треки…", 12, activity.getColor(R.color.signal_muted));
        LinearLayout actions = new LinearLayout(activity);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        Button play = button("▶  Слушать");
        play.setTextSize(13); play.setTypeface(null, android.graphics.Typeface.BOLD);
        play.setTextColor(activity.getColor(R.color.signal_on_accent));
        play.setBackground(round(activity.getColor(R.color.signal_accent), 14));
        Button shuffle = smallButton("Перемешать");
        shuffle.setTextSize(13); shuffle.setTextColor(activity.getColor(R.color.signal_text));
        shuffle.setBackground(round(activity.getColor(R.color.signal_raised), 14));
        actions.addView(play, new LinearLayout.LayoutParams(0, dp(48), 1));
        actions.addView(shuffle, margin(dp(124), dp(48), 8, 0, 0, 0));
        hero.addView(collectionMeta, margin(-1, -2, 0, 0, 0, 10));
        hero.addView(actions, new LinearLayout.LayoutParams(-1, dp(48)));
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

    private void leaveHub() {
        hub = "";
        if (hubScope != null) { hubScope.close(); hubScope = null; }
    }

    private void showHub(String target) {
        leaveHub();
        resetLibrarySearch();
        if (adapter.selectionMode()) adapter.setSelectionMode(false);
        destination = target;
        hub = target;
        if (target.equals("listen")) host.settings().putString("last_tab", "listen");
        navigationViews.show(target);
        renderHubVisibility();
        if (target.equals("listen")) loadHubRecommendations();
    }

    private void renderHubVisibility() {
        setNavActive(libraryButton, destination.equals("library"));
        setNavActive(searchButton, destination.equals("search"));
        setNavActive(listenButton, destination.equals("listen"));
        hubContent.setVisibility(View.VISIBLE);
        waveContent.setVisibility(View.GONE);
        waveViews.setVisible(false);
        trackList.setVisibility(View.GONE);
        librarySearch.setVisibility(View.GONE);
        status.setVisibility(View.GONE);
        collectionHero.setVisibility(View.GONE);
        selectionBar.setVisibility(View.GONE);
        sectionBack.setVisibility(View.GONE);
        uploadAction.setVisibility(View.GONE);
        pageTitle.setText(hub.equals("listen") ? "Слушать" : hub.equals("search") ? "Поиск" : "Библиотека");
    }

    private void openHubRoute(String route) {
        switch (route) {
            case "wave-play": selectLibraryTab("wave"); host.playbackSection().playWaveFromHome(); break;
            case "wave": selectLibraryTab("wave"); break;
            case "discoveries": showDiscoveries(); break;
            case "discoveries-play": showDiscoveries(true); break;
            case "recommendations": showRecommendations(); break;
            case "albums": showCatalogSections("albums"); break;
            case "artists": showCatalogSections("artists"); break;
            case "playlists": showPlaylistChooser(); break;
            case "external": showExternalSearch(); break;
            case "upload": host.audioPicker().launch(new String[]{"audio/*"}); break;
            case "uploads": showUploadHistory(); break;
            default: destination = "library"; selectLibraryTab(route);
        }
    }

    private void loadHubRecommendations() {
        final ReadScope scope = host.newReadScope();
        hubScope = scope;
        for (String key : new String[]{"history", "library"}) {
            String path = key.equals("history") ? "/history?limit=12&offset=0"
                    : "/library?scope=all&limit=12&offset=0&sort=newest";
            scope.get(path, new UiCallback() {
                @Override void ok(JSONObject json) {
                    if (hubScope != scope || !hub.equals("listen")) return;
                    navigationViews.homeShelf(key, json, (url, image) -> host.images().load(url, image),
                            (tracks, index, source) -> {
                                if (host.playbackSection().controller == null) { toast("Плеер ещё подключается"); return; }
                                host.startQueue(tracks, index, tracks.get(index), true, source);
                            });
                }
                @Override void fail(String message) {
                    if (hubScope == scope && hub.equals("listen")) navigationViews.homeShelfFailed(key, message, () -> {
                        scope.close(); loadHubRecommendations();
                    });
                }
            });
        }
    }

    void selectLibraryTab(String tab) {
        leaveHub();
        destination = tab.equals("wave") ? "listen" : destination.equals("search") ? "search" : "library";
        initialTabApplied = true;
        boolean nextHistory = tab.equals("history"), nextDownloaded = tab.equals("downloaded"), nextLiked = tab.equals("liked");
        boolean changed = waveMode != tab.equals("wave") || playlistMode || historyMode != nextHistory || downloadedOnly != nextDownloaded || likedOnly != nextLiked;
        if (changed) resetLibrarySearch();
        else searchHandler.removeCallbacks(librarySearchRefresh);
        host.settings().putString("last_tab", tab);
        waveMode = tab.equals("wave");
        historyMode = nextHistory; downloadedOnly = nextDownloaded; likedOnly = nextLiked; playlistMode = false;
        updateTabs(); loadTracks();
    }

    void updateTabs() {
        if (!hub.isEmpty()) { renderHubVisibility(); return; }
        setNavActive(libraryButton, destination.equals("library"));
        setNavActive(searchButton, destination.equals("search"));
        setNavActive(listenButton, destination.equals("listen") || waveMode);
        hubContent.setVisibility(View.GONE);
        uploadAction.setVisibility(View.VISIBLE);
        waveContent.setVisibility(waveMode ? View.VISIBLE : View.GONE);
        waveViews.setVisible(waveMode);
        trackList.setVisibility(waveMode ? View.GONE : View.VISIBLE);
        librarySearch.setVisibility(waveMode ? View.GONE : View.VISIBLE);
        status.setVisibility(waveMode ? View.GONE : View.VISIBLE);
        if (waveMode && adapter.selectionMode()) adapter.setSelectionMode(false);
        if (pageTitle != null) pageTitle.setText(waveMode ? "Моя волна" : playlistMode ? activePlaylistTitle : historyMode ? "История" : downloadedOnly ? "Офлайн" : likedOnly ? "Мне нравится" : "Все треки");
        if (sectionBack != null) sectionBack.setVisibility(View.VISIBLE);
        if (collectionHero != null) collectionHero.setVisibility(!waveMode && !historyMode && !playlistMode && !downloadedOnly && likedOnly ? View.VISIBLE : View.GONE);
    }

    void loadTracks() {
        cancelLibraryRequest();
        if (waveMode) return;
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
                status.setMinHeight(dp(28));
                status.setText(historyMode ? "Загрузка истории…" : first ? "Загрузка…" : "Загружаем ещё…");
            }
            public void loaded(List<JSONObject> items, boolean first, int offset, int total, boolean hasMore) {
                List<Track> tracks = new ArrayList<>();
                for (JSONObject item : items) tracks.add(new Track(item));
                if (first) adapter.setTracks(tracks); else adapter.appendTracks(tracks);
                if (historyMode) status.setText(tracks.isEmpty() ? "История пока пуста" : tracks.size() + " недавних треков");
                else if (total == 0) status.setText(!searchQuery.isEmpty() ? "Ничего не найдено" : playlistMode ? "В этом плейлисте пока нет треков" : likedOnly ? "Здесь появятся отмеченные сердечком треки" : "Медиатека пуста");
                else {
                    String count = String.format(java.util.Locale.getDefault(), "%,d", total) + " " + trackWord(total);
                    status.setText(count + (!searchQuery.isEmpty() ? " · поиск" : !playlistMode && !likedOnly ? " · сначала новые" : ""));
                }
                if (collectionMeta != null && likedOnly) collectionMeta.setText(total == 0 ? "Здесь появятся любимые песни" : total + " " + trackWord(total));
            }
            public void failed(int code, String message, boolean retained) {
                if (code == 401) { host.api().clearSession(); host.showLogin(); return; }
                if (code == 0 && !retained && (host.offline().hasTracks() || host.smartCacheCatalog().hasEntries())) {
                    waveMode = false; historyMode = false; playlistMode = false; downloadedOnly = true; likedOnly = false; updateTabs(); loadTracks();
                } else {
                    status.setText((code == 403 ? "Недостаточно прав" : message) + " · Нажми, чтобы повторить");
                    status.setMinHeight(dp(48));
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
                            waveMode = false; historyMode = false; playlistMode = true; downloadedOnly = false; likedOnly = false;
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

    private void showExternalSearch() {
        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout screen = column();
        screen.setPadding(dp(16), dp(8), dp(16), dp(8));
        LinearLayout header = new LinearLayout(activity);
        header.setGravity(Gravity.CENTER_VERTICAL);
        Button back = headerButton("‹", "Назад");
        back.setOnClickListener(view -> dialog.dismiss());
        TextView searchHeading = label("Внешний поиск", 24, activity.getColor(R.color.signal_text));
        Button stop = smallButton("Стоп");
        stop.setEnabled(false);
        ScreenHeader.bind(header, back, searchHeading, stop);
        screen.addView(header);

        LinearLayout providers = new LinearLayout(activity);
        Button openvk = smallButton("OpenVK");
        Button hitmos = smallButton("Hitmos");
        providers.addView(openvk, new LinearLayout.LayoutParams(0, -2, 1));
        providers.addView(hitmos, margin(0, -2, 8, 0, 0, 0, 1));
        screen.addView(providers, margin(-1, -2, 0, 4, 0, 8));
        EditText query = input("Песня или исполнитель", false);
        query.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        query.setContentDescription("Поиск во внешних источниках");
        LinearLayout searchBar = new LinearLayout(activity);
        searchBar.addView(query, new LinearLayout.LayoutParams(0, -2, 1));
        Button submit = button("Найти");
        searchBar.addView(submit, margin(-2, -2, 8, 0, 0, 0));
        screen.addView(searchBar);
        TextView result = label("Найдите трек, прослушайте и добавьте в библиотеку", 14, activity.getColor(R.color.signal_muted));
        screen.addView(result, margin(-1, -2, 0, 8, 0, 4));
        ScrollView scroll = new ScrollView(activity);
        LinearLayout matches = column();
        scroll.addView(matches);
        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        ExternalPreview preview = new ExternalPreview(activity, message -> result.setText(message), stop::setEnabled);
        stop.setOnClickListener(view -> { preview.close(); result.setText(""); });
        final String[] selected = {"openvk"};
        Runnable updateSources = () -> {
            openvk.setSelected(selected[0].equals("openvk"));
            hitmos.setSelected(selected[0].equals("hitmos"));
            openvk.setBackground(round(openvk.isSelected() ? activity.getColor(R.color.signal_selected) : activity.getColor(R.color.signal_surface), 14));
            hitmos.setBackground(round(hitmos.isSelected() ? activity.getColor(R.color.signal_selected) : activity.getColor(R.color.signal_surface), 14));
        };
        openvk.setOnClickListener(view -> { selected[0] = "openvk"; updateSources.run(); if (query.length() >= 2) submit.performClick(); });
        hitmos.setOnClickListener(view -> { selected[0] = "hitmos"; updateSources.run(); if (query.length() >= 2) submit.performClick(); });
        updateSources.run();
        query.setOnEditorActionListener((view, action, event) -> {
            if (action != android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) return false;
            submit.performClick();
            return true;
        });
        host.registerReadDialog(dialog);
        dialog.setOnDismissListener(ignored -> {
            preview.close();
            host.unregisterReadDialog(dialog);
        });
        dialog.setContentView(screen);
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(-1, -1);
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        applySystemInsets(screen);
        submit.setOnClickListener(view -> {
            String text = query.getText().toString().trim();
            if (text.length() < 2) {
                result.setText("Введи хотя бы два символа");
                return;
            }
            String provider = selected[0];
            ((android.view.inputmethod.InputMethodManager) activity.getSystemService(android.content.Context.INPUT_METHOD_SERVICE))
                    .hideSoftInputFromWindow(query.getWindowToken(), 0);
            submit.setEnabled(false);
            query.setEnabled(false);
            openvk.setEnabled(false);
            hitmos.setEnabled(false);
            matches.removeAllViews();
            preview.close();
            result.setText("Ищем…");
            host.api().get("/" + provider + "/search?q=" + Uri.encode(text) + "&limit=30", new UiCallback() {
                private void display(String message) {
                    if (!dialog.isShowing()) return;
                    result.setText(message);
                    submit.setEnabled(true);
                    query.setEnabled(true);
                    openvk.setEnabled(true);
                    hitmos.setEnabled(true);
                }

                @Override void ok(JSONObject json) {
                    JSONArray items = json.optJSONArray("items");
                    display(items == null || items.length() == 0 ? "Ничего не найдено" : "");
                    for (int i = 0; items != null && i < items.length(); i++) {
                        JSONObject track = items.optJSONObject(i);
                        if (track == null || !dialog.isShowing()) continue;
                        String id = track.optString("source_id");
                        if (id.isEmpty()) continue;
                        LinearLayout row = column();
                        row.setPadding(dp(12), dp(8), dp(12), dp(8));
                        row.setBackground(round(activity.getColor(R.color.signal_surface), 16));
                        TextView title = label(track.optString("title"), 16, activity.getColor(R.color.signal_text));
                        title.setTypeface(null, android.graphics.Typeface.BOLD);
                        row.addView(title);
                        row.addView(label(track.optString("artist") + " · " + formatDuration(track.optDouble("duration_seconds", 0)),
                                13, activity.getColor(R.color.signal_muted)));
                        LinearLayout actions = new LinearLayout(activity);
                        Button listen = smallButton("Слушать");
                        listen.setOnClickListener(ignored -> {
                            if (!acceptsResponse()) return;
                            preview.play(host.api().origin() + "/api/v1/" + provider + "/stream?source_id=" + Uri.encode(id),
                                    host.api().cookie(), host.playbackSection().controller);
                        });
                        actions.addView(listen, new LinearLayout.LayoutParams(0, -2, 1));
                        Button add = smallButton("Добавить");
                        if (!track.isNull("local_track_id")) {
                            add.setText("Добавлено");
                            add.setEnabled(false);
                        }
                        add.setOnClickListener(ignored -> {
                            if (!acceptsResponse()) return;
                            add.setEnabled(false);
                            JSONObject body = new JSONObject(java.util.Map.of("source_id", id));
                            host.api().post("/" + provider + "/import", body, new UiCallback() {
                                @Override void ok(JSONObject response) {
                                    if (!dialog.isShowing()) return;
                                    add.setText(response.isNull("track_id") ? "В обработке" : "Добавлено");
                                }

                                @Override void fail(String message) {
                                    if (!dialog.isShowing()) return;
                                    add.setEnabled(true);
                                    result.setText(message);
                                }

                                @Override void failStatus(int status, String message) { fail(message); }
                            });
                        });
                        actions.addView(add, margin(0, -2, 8, 0, 0, 0, 1));
                        row.addView(actions, margin(-1, -2, 0, 12, 0, 0));
                        matches.addView(row, margin(-1, -2, 0, 5, 0, 3));
                    }
                }

                @Override void fail(String message) { display(message); }

                @Override void failStatus(int status, String message) {
                    // A source search must not clear the account session.
                    display(message);
                }
            });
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
        leaveHub();
        if (waveViews != null) waveViews.close();
        cancelLibraryRequest();
        if (libraryLists != null) { libraryLists.close(); libraryLists = null; }
        searchHandler.removeCallbacksAndMessages(null);
    }

    Button collectionDownloadButton(Track track) {
        final SessionUiCallback owner = viewOwner();
        Button button = smallButton(host.offline().contains(track.id) ? "✓" : "↓");
        button.setTextColor(activity.getColor(R.color.signal_text));
        button.setBackground(round(activity.getColor(R.color.signal_surface), 12));
        button.setContentDescription("Офлайн-копия трека");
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
        LikeIcon.bind(button,track.liked,activity.getColor(R.color.signal_muted));
        button.setOnClickListener(v->{
            if (!owner.acceptsResponse()) return;
            boolean next=!track.liked;button.setEnabled(false);LikeIcon.bind(button,next,activity.getColor(R.color.signal_muted));
            host.setTrackLiked(track,next,-1,()->{LikeIcon.bind(button,track.liked,activity.getColor(R.color.signal_muted));button.setEnabled(true);});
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
