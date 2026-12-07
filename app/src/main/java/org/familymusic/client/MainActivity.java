package org.familymusic.client;


import android.Manifest;
import android.app.Dialog;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ImageView;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.media3.common.MediaItem;
import androidx.media3.common.util.UnstableApi;


import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@UnstableApi
public final class MainActivity extends AppCompatActivity implements TrackAdapter.Listener, LibrarySection.Host, PlaybackSection.Host, ConnectSection.Host {
    private final MusicUi musicUi = new MusicUi(this);
    private final LibrarySection librarySection = new LibrarySection(this, this);
    private final PlaybackSection playbackSection = new PlaybackSection(this, this);
    private final ConnectSection connectSection = new ConnectSection(this, this);
    public LibrarySection librarySection() { return librarySection; }
    public PlaybackSection playbackSection() { return playbackSection; }
    public ConnectSection connectSection() { return connectSection; }
    public ApiClient api() { return api; }
    public ImageLoader images() { return images; }
    public OfflineStore offline() { return offline; }
    public AppSettings settings() { return settings; }
    public SmartCacheCatalog smartCacheCatalog() { return smartCacheCatalog; }
    public ExecutorService catalogExecutor() { return smartCacheCatalogExecutor; }
    public boolean uiAlive() { return !uiClosed && !isFinishing() && !isDestroyed(); }
    public boolean showingLogin() { return showingLogin; }
    public void showingLogin(boolean value) { showingLogin = value; }
    public void authenticationFailed() { api.clearSession(); showLogin(); }
    public void resetImages() { if (images != null) images.close(); images = new ImageLoader(this); }
    public TrackAdapter.Listener trackListener() { return this; }
    public ActivityResultLauncher<String[]> audioPicker() { return audioPicker; }
    public void registerReadDialog(Dialog dialog) { readDialogs.add(dialog); }
    public void unregisterReadDialog(Dialog dialog) { readDialogs.remove(dialog); }
    private ApiClient api;

    private ImageLoader images;

    private OfflineStore offline;

    private AppSettings settings;

    private SmartCacheCatalog smartCacheCatalog;

    private final ExecutorService smartCacheCatalogExecutor = Executors.newSingleThreadExecutor();

    private SettingsScreen settingsScreen;

    private AccountScreens accountScreens;

    private ProblemReportScreen problemReportScreen;

    private DownloadManagerScreen downloadManagerScreen;

    private PlaylistActions playlistActionsController;

    private TrackActions trackActionsController;

    private ActivityResultLauncher<Intent> serverSettingsLauncher;

    private final Set<ReadScope> readScopes = new HashSet<>();

    private ReadScope navigationReads;

    private final Set<Dialog> readDialogs = new HashSet<>();

    private boolean uiClosed;

    private ActivityResultLauncher<String[]> audioPicker;

    private ActivityResultLauncher<String> coverPicker;

    private boolean uploadReceiverRegistered;

    private boolean showingLogin;

    private final BroadcastReceiver uploadReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (!UploadOwner.capture(MainActivity.this).fingerprint.equals(intent.getStringExtra(UploadService.EXTRA_OWNER))) return;
            String message = intent.getStringExtra(UploadService.EXTRA_MESSAGE);
            if (message != null) { if (librarySection.status != null) librarySection.status.setText(message); else toast(message); }
            if (intent.getBooleanExtra(UploadService.EXTRA_DONE, false) && librarySection.adapter != null && !librarySection.downloadedOnly) loadTracks();
        }
    };

    private final Set<String> downloadsInProgress = new HashSet<>();

    @Override protected void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        DiagnosticLog.add(this,"activity create restored="+(state!=null));
        api = new ApiClient(this);
        images = new ImageLoader(this);
        offline = new OfflineStore(this);
        settings = new AppSettings(this);
        serverSettingsLauncher=getActivityResultRegistry().register("server-settings",this,new ActivityResultContracts.StartActivityForResult(),result->{if(api.hasSession()&&!showingLogin)showSettings();});
        smartCacheCatalog = SmartCacheCatalog.get(this);
        audioPicker = registerForActivityResult(new ActivityResultContracts.OpenMultipleDocuments(), uris -> {
            if (uris.isEmpty()) return;
            for (Uri uri : uris) {
                try { getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception ignored) {}
                UploadService.enqueue(this, uri);
            }
            toast(uris.size() == 1 ? "Файл добавлен в загрузку" : "Файлов в очереди: " + uris.size());
        });
        coverPicker = registerForActivityResult(new ActivityResultContracts.GetContent(), this::coverPicked);
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.POST_NOTIFICATIONS}, 50);
        }
        if (api.hasSession()) {
            UploadService.resumePending(this);
            if (offline.hasTracks() || smartCacheCatalog.hasEntries()) {
                librarySection.downloadedOnly = true; librarySection.likedOnly = false; showLibrary();
                sessionGet("/me", new UiCallback() {
                    @Override void ok(JSONObject json) { librarySection.finishStartupVerification(); }
                    @Override void fail(String message) { /* Offline library is already usable. */ }
                    @Override void failStatus(int status, String message) {
                        if (ApiClient.isAuthenticationFailure(status)) { api.clearSession(); showLogin(); }
                        else fail(message);
                    }
                });
            }
            else verifySession();
        } else showLogin();
    }

    private void verifySession() {
        sessionGet("/me", new UiCallback() {
            @Override void ok(JSONObject json) { showLibrary(); }
            @Override void fail(String message) {
                if (offline.hasTracks() || smartCacheCatalog.hasEntries()) { librarySection.downloadedOnly = true; librarySection.likedOnly = false; showLibrary(); }
                else showLibrary();
            }
            @Override void failStatus(int status, String message) {
                if (ApiClient.isAuthenticationFailure(status)) { api.clearSession(); showLogin(); }
                else fail(message);
            }
        });
    }

    public void showLogin() {
        if (showingLogin) return;
        if (settingsScreen != null) settingsScreen.close();
        if (accountScreens != null) accountScreens.close();
        if (problemReportScreen != null) problemReportScreen.close();
        if (downloadManagerScreen != null) downloadManagerScreen.close();
        if (playlistActionsController != null) playlistActionsController.close();
        if (trackActionsController != null) trackActionsController.close();
        playbackSection.queueTrackPreparation.cancel();
        librarySection.close();
        for (ReadScope scope : new ArrayList<>(readScopes)) scope.close();
        for (Dialog dialog : new ArrayList<>(readDialogs)) dialog.dismiss();
        showingLogin = true;
        if (connectSection.connectManager != null) connectSection.connectManager.stop();
        disconnectController();
        stopService(new Intent(this, PlaybackService.class));
        stopService(new Intent(this, LikedDownloadService.class));
        stopService(new Intent(this, UploadService.class));
        LoginViews.Page page = new LoginViews(this).create(api.origin());
        EditText server = page.server, username = page.username, password = page.password;
        Button login = page.login;
        TextView error = page.error;
        login.setOnClickListener(view -> {
            String loginValue = username.getText().toString().trim();
            if (loginValue.isEmpty() || password.getText().length() == 0) { error.setText("Введите логин и пароль"); return; }
            try {
                api.setOrigin(server.getText().toString());
                if (!offline.origin.equals(api.origin())) {
                    cancelLibraryRequest();
                    offline.finish();
                    offline = new OfflineStore(this);
                    smartCacheCatalog = SmartCacheCatalog.get(this);
                    downloadsInProgress.clear(); playbackSection.playbackTracks.clear();
                    stopService(new Intent(this, PlaybackService.class));
                    stopService(new Intent(this, LikedDownloadService.class));
                }
                server.setText(api.origin());
            } catch (Exception invalid) { error.setText(invalid.getMessage()); return; }
            login.setEnabled(false); login.setText("Входим…"); error.setText("");
            JSONObject body = new JSONObject();
            try {
                body.put("username", loginValue);
                body.put("password", password.getText().toString());
                body.put("device_name", Build.MANUFACTURER + " " + Build.MODEL);
                body.put("client_name", "Family Music Android " + appVersion());
            } catch (Exception ignored) {}
            api.post("/login", body, new UiCallback(true) {
                @Override void ok(JSONObject json) {
                    sessionGet("/me", new UiCallback() {
                        @Override void ok(JSONObject user) { showLibrary(); }

                        @Override void fail(String message) { restoreLoginButton(message); }

                        @Override void failStatus(int status, String message) {
                            if (ApiClient.isAuthenticationFailure(status)) {
                                api.clearSession();
                                restoreLoginButton("Сервер отклонил новую сессию. Попробуй войти ещё раз");
                            } else restoreLoginButton(message);
                        }
                    });
                }

                private void restoreLoginButton(String message) {
                    login.setEnabled(true);
                    login.setText("Войти  →");
                    error.setText(message);
                }

                @Override void fail(String message) { restoreLoginButton(message); }
            });
        });
        setContentView(page.root);
        androidx.core.view.ViewCompat.requestApplyInsets(page.root);
    }

    private void showLibrary() { librarySection.showLibrary(); }

    private void showRecommendations() { librarySection.showRecommendations(); }

    private void showCatalogBrowser() { librarySection.showCatalogBrowser(); }

    private void showAlbumBrowser() { librarySection.showAlbumBrowser(); }

    private void showCatalogSections(String initialView) { librarySection.showCatalogSections(initialView); }

    private CatalogCardViews catalogCards() { return librarySection.catalogCards(); }

    private void addAlbumCard(LinearLayout content, JSONObject item, Dialog parent) { librarySection.addAlbumCard(content, item, parent); }

    private void addArtistCard(LinearLayout content, JSONObject item, Dialog parent) { librarySection.addArtistCard(content, item, parent); }

    private void addArtistAlbumSection(LinearLayout target, JSONArray items, String role, String title,
                                       String artist, long artistId, Dialog parent) { librarySection.addArtistAlbumSection(target, items, role, title, artist, artistId, parent); }

    private void showAlbumCollectionPage(String artist,String album,long albumId) { librarySection.showAlbumCollectionPage(artist, album, albumId); }

    private void addCatalogRow(LinearLayout content, JSONObject item, boolean album, Dialog parent) { librarySection.addCatalogRow(content, item, album, parent); }

    private void showCollectionPage(String artist,String album) { librarySection.showCollectionPage(artist, album); }

    private void showCollectionPage(String artist,String album,long artistId) { librarySection.showCollectionPage(artist, album, artistId); }

    private void showCollectionPage(String artist,String album,long artistId,long albumId) { librarySection.showCollectionPage(artist, album, artistId, albumId); }

    private void showCollectionPage(String artist, String album, long artistId, long albumId, String returnToCatalog) { librarySection.showCollectionPage(artist, album, artistId, albumId, returnToCatalog); }

    public View playerBar() { return playbackSection.playerBar(); }

    private View likedCollectionHero() { return librarySection.likedCollectionHero(); }

    public void playCurrentCollection(boolean shuffle) { playbackSection.playCurrentCollection(shuffle); }

    public void showSettings() {
        if (settingsScreen != null) settingsScreen.close();
        final UiCallback owner = actionOwner();
        final String origin = api.origin(), cookie = api.cookie();
        SmartCacheStats stats = new SmartCacheStats(this);
        SettingsScreen.Summary summary = new SettingsScreen.Summary(likedDownloadSummary(),
                downloadsInProgress.size() + " активных · " + offline.all().size() + " сохранено",
                humanBytes(PlaybackCache.get(this).sizeBytes() + offline.sizeBytes())
                        + " · попаданий " + stats.hitPercent() + "%",
                sleepTimerName());
        settingsScreen = new SettingsScreen(this, settings, this::smallButton, this::menuRow,
                this::applySystemInsets, owner::acceptsResponse, this::handleSetting,
                this::openServerSetting,
                callback -> api.sessionRequest("GET", "/me", null, origin, cookie, callback));
        settingsScreen.show(summary);
    }

    private void handleSetting(SettingsScreen.Action action) {
        switch (action) {
            case WIFI_QUALITY -> chooseQuality(0);
            case MOBILE_QUALITY -> chooseQuality(1);
            case DOWNLOAD_QUALITY -> chooseQuality(2);
            case NORMALIZATION_CHANGED -> startService(new Intent(this, PlaybackService.class)
                    .setAction(PlaybackService.ACTION_NORMALIZATION_CHANGED));
            case AUTO_SAVE_MODE -> chooseAutoSaveMode();
            case CACHE_SIZE -> chooseCacheSize();
            case CACHE_DEPTH -> chooseSmartCacheDepth();
            case PREFETCH_SIZE -> choosePrefetchSize();
            case DOWNLOAD_LIKED -> confirmDownloadLiked();
            case DOWNLOADS -> showDownloadManager();
            case STORAGE -> showStorageSettings();
            case START_TAB -> chooseStartTab();
            case LIBRARY_SCOPE -> chooseLibraryScope();
            case SLEEP_TIMER -> chooseSleepTimer();
            case SESSIONS -> showSessions();
            case DIAGNOSTICS -> showDiagnostics();
            case REPORT -> showProblemReport();
            case LOGOUT -> confirmLogout();
        }
    }

    private void openServerSetting(String section){serverSettingsLauncher.launch(new Intent(this,ServerSettingsActivity.class).putExtra(ServerSettingsActivity.EXTRA_SECTION,section));}

    private String libraryScopeName(String scope) { return musicUi.libraryScopeName(scope); }

    private void chooseLibraryScope(){
        String[] values={"all","local","remote"},names={"Общая библиотека","Только этот сервер","Только федерация"};
        showChoiceScreen("«Все треки» по умолчанию",names,java.util.Arrays.asList(values).indexOf(settings.libraryScope()),index->{
            settings.putString("library_scope",values[index]);if(!librarySection.likedOnly&&!librarySection.downloadedOnly&&!librarySection.historyMode&&!librarySection.playlistMode)loadTracks();showSettings();
        });
    }

    private AccountScreens newAccountScreens() {
        if (accountScreens != null) accountScreens.close();
        final UiCallback owner = actionOwner();
        final String origin = api.origin(), cookie = api.cookie();
        accountScreens = new AccountScreens(this, this::smallButton, this::menuRow, this::applySystemInsets,
                owner::acceptsResponse, new AccountScreens.Transport() {
                    @Override public ApiRequest get(String path, ApiClient.Callback callback) {
                        return api.sessionRequest("GET", path, null, origin, cookie, screenCallback(callback, false));
                    }
                    @Override public void mutate(String method, String path, JSONObject body,
                            boolean changesSession, ApiClient.Callback callback) {
                        if (changesSession) api.post(path, body, screenCallback(callback, true));
                        else api.sessionRequest(method, path, body, origin, cookie, screenCallback(callback, false));
                    }
                }, this::toast, this::showSettings, () -> {
                    api.clearSession(); stopService(new Intent(this, PlaybackService.class)); showLogin();
                });
        return accountScreens;
    }

    private UiCallback screenCallback(ApiClient.Callback callback, boolean changesSession) {
        return new UiCallback(changesSession) {
            @Override void ok(JSONObject json) { callback.success(json); }
            @Override void fail(String message) { callback.failure(message); }
        };
    }

    private void showSessions() { newAccountScreens().showSessions(); }

    private String appVersion() { try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception ignored) { return ""; } }

    private SettingsChoices settingChoices() {
        return new SettingsChoices(settings, this::showChoiceScreen, this::showSettings, this::toast);
    }

    private void chooseQuality(int target) { settingChoices().chooseQuality(target); }

    private void chooseCacheSize() { settingChoices().chooseCacheSize(); }

    private void chooseSmartCacheDepth() { settingChoices().chooseSmartCacheDepth(); }

    private void chooseAutoSaveMode() { settingChoices().chooseAutoSaveMode(); }

    private void choosePrefetchSize() { settingChoices().choosePrefetchSize(); }

    private void chooseStartTab() { settingChoices().chooseStartTab(); }

    private void chooseSleepTimer() {
        String[] names = {"Выключить таймер", "15 минут", "30 минут", "45 минут", "60 минут", "90 минут"};
        int[] minutes = {0, 15, 30, 45, 60, 90};
        showChoiceScreen("Таймер сна", names, -1, i -> {
            Intent intent = new Intent(this, PlaybackService.class).setAction(PlaybackService.ACTION_SLEEP_TIMER).putExtra(PlaybackService.EXTRA_SLEEP_MINUTES, minutes[i]);
            startService(intent); toast(minutes[i] == 0 ? "Таймер выключен" : "Музыка остановится через " + minutes[i] + " минут"); showSettings();
        });
    }

    private void showStorageSettings() {
        long cache = PlaybackCache.get(this).sizeBytes(), saved = offline.sizeBytes();
        int complete = PlaybackCache.get(this).completeTrackCount();
        int knownSmartTracks = smartCacheCatalog.lastAvailableCount();
        int downloadedTracks = offline.all().size();
        SmartCacheStats stats = new SmartCacheStats(this);
        String[] actions = SettingsPresentation.storageActions(cache, saved, complete, knownSmartTracks, downloadedTracks, stats);
        showChoiceScreen("Хранилище · " + humanBytes(cache + saved), actions, -1, i -> {
            if (i == 0) new AlertDialog.Builder(this).setTitle("Очистить Smart Cache?").setMessage("Ручные загрузки и сохранённые лайки останутся.").setNegativeButton("Отмена", (x, y) -> showSettings()).setPositiveButton("Очистить", (x, y) -> { PlaybackCache.get(this).clear(); smartCacheCatalog.clear(); toast("Smart Cache очищен"); showSettings(); }).show();
            else if (i == 1) new AlertDialog.Builder(this).setTitle("Эффективность Smart Cache").setMessage("Попадание засчитывается, когда трек уже целиком находился в Smart Cache и играл не менее 20 секунд. Коротко пролистанные песни не занимают место целиком.").setPositiveButton("Понятно", (x, y) -> showStorageSettings()).show();
            else if (i == 2) new AlertDialog.Builder(this).setTitle("Офлайн-переходы").setMessage("«Пропущено» — недоступный по сети трек был заменён следующим закэшированным. «Остановок» — в оставшейся очереди не нашлось доступной композиции.").setPositiveButton("Понятно", (x, y) -> showStorageSettings()).show();
            else new AlertDialog.Builder(this).setTitle("Удалить все скачанные треки?").setMessage("Серверная библиотека и лайки останутся.").setNegativeButton("Отмена", (x, y) -> showSettings()).setPositiveButton("Удалить", (x, y) -> { offline.clearAll(); if (librarySection.downloadedOnly) loadTracks(); toast("Скачанные треки удалены"); showSettings(); }).show();
        });
    }

    private DownloadManagerScreen newDownloadManagerScreen() {
        if (downloadManagerScreen != null) downloadManagerScreen.close();
        final UiCallback owner = actionOwner();
        final String origin = api.origin(), cookie = api.cookie();
        downloadManagerScreen = new DownloadManagerScreen(this, this::smallButton, this::menuRow,
                new DownloadManagerScreen.Data() {
                    @Override public SharedPreferences uploadState() { return UploadService.stateForSession(MainActivity.this); }
                    @Override public SharedPreferences likedState() { return LikedDownloadService.stateForServer(MainActivity.this); }
                    @Override public JSONArray tasks() { return offline.transferTasks(); }
                    @Override public List<Track> saved() { return offline.all(); }
                }, new DownloadManagerScreen.Actions() {
                    @Override public void pauseDownload(Track track) { offline.pause(track.id); }
                    @Override public void resumeDownload(Track track) {
                        downloadsInProgress.remove(track.id); downloadTrack(track, true);
                    }
                    @Override public void removeSaved(Track track) {
                        offline.remove(track.id);
                        if (librarySection.adapter != null) librarySection.adapter.notifyDataSetChanged();
                    }
                    @Override public void pauseOrResumeUpload(boolean stopped) {
                        if (stopped) UploadService.resume(MainActivity.this);
                        else startService(new Intent(MainActivity.this, UploadService.class).setAction(UploadService.ACTION_PAUSE));
                    }
                    @Override public void cancelUpload(Uri uri) { UploadService.cancel(MainActivity.this, uri); }
                    @Override public void downloadLiked() { LikedDownloadService.enqueue(MainActivity.this); }
                }, callback -> api.sessionRequest("GET", "/uploads", null, origin, cookie, screenCallback(callback, false)),
                owner::acceptsResponse, this::applySystemInsets, this::toast, this::showSettings);
        return downloadManagerScreen;
    }

    private void showDownloadManager() { newDownloadManagerScreen().show(); }

    private TextView sectionTitle(String text) { return musicUi.sectionTitle(text); }

    private String likedDownloadSummary() {
        return DownloadManagerScreen.likedSummary(LikedDownloadService.stateForServer(this));
    }

    private void confirmDownloadLiked() { newDownloadManagerScreen().confirmDownloadLiked(); }

    private void showDiagnostics() {
        String version = "0.16";
        try { version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception ignored) {}
        new AlertDialog.Builder(this).setTitle("Family Music").setMessage(SettingsPresentation.diagnostics(version, ApiClient.ORIGIN, PlaybackCache.get(this).sizeBytes(), offline.sizeBytes())).setPositiveButton("Закрыть", null).show();
    }

    private void showProblemReport() {
        if (problemReportScreen != null) problemReportScreen.close();
        final UiCallback owner = actionOwner();
        final String origin = api.origin(), cookie = api.cookie();
        problemReportScreen = new ProblemReportScreen(this, owner::acceptsResponse, this::buildProblemReport,
                (body, callback) -> api.sessionRequest("POST", "/reports", body, origin, cookie,
                        screenCallback(callback, false)),
                this::toast, this::showSettings);
        problemReportScreen.show();
    }

    private JSONObject buildProblemReport(String description) {
        return new ProblemReportBuilder(this, settings, offline, smartCacheCatalog)
                .build(description, playbackSection.controller, currentTrack(), playbackSection.queueSource, isWifi(), connectSection.connectManager,
                        connectSection.connectRemoteActive() ? connectSection.connectState : null);
    }

    private void confirmLogout() { newAccountScreens().confirmLogout(); }

    private String qualityName(String value) { return musicUi.qualityName(value); }

    private String humanBytes(long bytes) { return SettingsPresentation.humanBytes(bytes); }

    private String sleepTimerName() {
        return SettingsPresentation.sleepTimerName(settings.sleepDeadline(), System.currentTimeMillis());
    }

    private void resetLibrarySearch() { librarySection.resetLibrarySearch(); }

    private void selectLibraryTab(String tab) { librarySection.selectLibraryTab(tab); }

    private void updateTabs() { librarySection.updateTabs(); }

    private void loadTracks() { librarySection.loadTracks(); }

    public String libraryQuery(String sort, boolean queue, int offset, int limit, String seed) { return librarySection.libraryQuery(sort, queue, offset, limit, seed); }

    private void ensureLibraryLists() { librarySection.ensureLibraryLists(); }

    @Override public void play(Track selected, int position) { playbackSection.play(selected, position); }

    private boolean playFromCurrentQueue(Track selected, String sourceName) { return playbackSection.playFromCurrentQueue(selected, sourceName); }

    private void rebuildCurrentQueue(Track selected, String sourceName) { playbackSection.rebuildCurrentQueue(selected, sourceName); }

    public List<Track> tracksFrom(JSONObject json) { return playbackSection.tracksFrom(json); }

    private boolean acceptsQueuePreparation(QueuePreparationGuard guard) { return playbackSection.acceptsQueuePreparation(guard); }

    private void prepareQueueTracks(JSONObject json, QueuePreparationGuard guard,
                                    java.util.function.Consumer<List<Track>> ready,
                                    java.util.function.Consumer<String> failed) { playbackSection.prepareQueueTracks(json, guard, ready, failed); }

    private List<String> trackIdsFrom(JSONArray items) { return playbackSection.trackIdsFrom(items); }

    private int mediaItemIndex(String trackId) { return playbackSection.mediaItemIndex(trackId); }

    public void startQueue(List<Track> tracks, int position, Track selected, boolean playNow, String sourceName) { playbackSection.startQueue(tracks, position, selected, playNow, sourceName); }

    public void startQueue(List<Track> tracks, int position, Track selected, boolean playNow, String sourceName, boolean shuffle) { playbackSection.startQueue(tracks, position, selected, playNow, sourceName, shuffle); }

    public String currentQueueSource() { return librarySection.currentQueueSource(); }

    @Override public void toggleLike(Track track, int position) {
        setTrackLiked(track, !track.liked, position);
    }

    public void setTrackLiked(Track track, boolean liked, int adapterPosition) {
        setTrackLiked(track,liked,adapterPosition,()->{});
    }

    private TrackActions trackActions() {
        if (trackActionsController != null && trackActionsController.active()) return trackActionsController;
        if (trackActionsController != null) trackActionsController.close();
        final UiCallback owner = actionOwner();
        final String origin = api.origin(), cookie = api.cookie();
        trackActionsController = new TrackActions(this, editorViews(), this::showChoiceScreen, this::applySystemInsets,
                owner::acceptsResponse, new TrackActions.Transport() {
                    public void request(String method, String path, JSONObject body, ApiClient.Callback callback) {
                        api.sessionRequest(method, path, body, origin, cookie, screenCallback(callback, false));
                    }
                    public void cover(String path, byte[] bytes, String mime, ApiClient.Callback callback) {
                        api.putBytes(path, bytes, mime, screenCallback(callback, false));
                    }
                }, new TrackActions.Host() {
                    public boolean hasCover(Track track) { return !offline.cover(track.id).isEmpty(); }
                    public boolean offline(Track track) { return offline.contains(track.id); }
                    public boolean canDownload(Track track) { return !offline.contains(track.id) && !downloadsInProgress.contains(track.id); }
                    public void download(Track track, boolean notify) { downloadTrack(track, notify); }
                    public void removeOffline(Track track) { offline.remove(track.id); }
                    public void offlineRemoved(Track track) {
                        if (librarySection.downloadedOnly) loadTracks(); else if (librarySection.adapter != null) librarySection.adapter.updateTrack(track, visible -> {});
                    }
                    public void clearSelection() { if (librarySection.adapter != null) librarySection.adapter.setSelectionMode(false); }
                    public void reload() { loadTracks(); }
                    public void tagsSaved(Track track, TrackTagChanges changes) {
                        offline.updateMetadata(track);
                        if (librarySection.adapter != null) librarySection.adapter.updateTrack(track, changes::applyTo);
                    }
                    public void coverSaved(Track track, String url, byte[] bytes) {
                        if (bytes == null) offline.removeCover(track.id); else offline.saveCover(track.id, bytes);
                        applyTrackCover(track, url);
                    }
                    public void likeSaved(Track track, boolean liked) {
                        Track queued = playbackSection.playbackTracks.get(track.id); if (queued != null) queued.liked = liked;
                        if (librarySection.likedOnly && !liked) loadTracks();
                        else if (librarySection.adapter != null) librarySection.adapter.updateTrack(track, visible -> visible.liked = liked);
                        updateFullPlayer();
                    }
                    public void likeFollowup(Track track, boolean liked) {
                        if (liked && track.remote) {
                            toast("Песня импортируется на ваш сервер");
                            playbackSection.stateHandler.postDelayed(() -> { if (owner.acceptsResponse()) loadTracks(); }, 3000);
                        } else if (liked && settings.autoSaveLikes() && settings.autoSaveMode().equals("immediately")
                                && (!settings.autoSaveWifiOnly() || isWifi())) downloadTrack(track, false);
                    }
                    public void likeFailed() { updateFullPlayer(); }
                }, this::toast, () -> coverPicker.launch("image/*"));
        return trackActionsController;
    }

    public void setTrackLiked(Track track, boolean liked, int adapterPosition, Runnable completed) {
        if (track.external) { likeDiscovery(track, liked, completed); return; }
        trackActions().like(track, liked, completed);
    }

    private final java.util.Map<String, String> discoveryImports = new java.util.HashMap<>();
    private final java.util.Set<String> discoveryLikesPending = new java.util.HashSet<>();

    private void likeDiscovery(Track track, boolean liked, Runnable completed) {
        if (!discoveryLikesPending.add(track.id)) return;
        final UiCallback owner = actionOwner();
        final String origin = api.origin(), cookie = api.cookie();
        final String key = origin + "\n" + cookie + "\n" + track.id;
        java.util.function.Consumer<String> apply = localId -> {
            if (!owner.acceptsResponse()) { discoveryLikesPending.remove(track.id); return; }
            api.sessionRequest(liked ? "PUT" : "DELETE", "/tracks/" + localId + "/like", null, origin, cookie, new UiCallback() {
                @Override void ok(JSONObject result) {
                    discoveryLikesPending.remove(track.id);
                    if (!owner.acceptsResponse()) return;
                    discoveryImports.put(key, localId);
                    track.liked = liked;
                    updateFullPlayer();
                    if (completed != null) completed.run();
                    if (liked) toast("Трек добавлен в библиотеку и Мне нравится");
                }
                @Override void fail(String message) { discoveryLikesPending.remove(track.id); if (owner.acceptsResponse()) toast(message); }
            });
        };
        if (discoveryImports.containsKey(key)) { apply.accept(discoveryImports.get(key)); return; }
        api.sessionRequest("POST", "/hitmos/import", new JSONObject(java.util.Map.of("source_id", track.sourceId)),
                origin, cookie, new UiCallback() {
            @Override void ok(JSONObject result) {
                if (!owner.acceptsResponse()) { discoveryLikesPending.remove(track.id); return; }
                if (!result.isNull("track_id") && !result.optString("track_id").isEmpty()) {
                    apply.accept(result.optString("track_id")); return;
                }
                pollDiscoveryImport(track, result.optString("upload_id"), owner, apply, 0);
            }
            @Override void fail(String message) { discoveryLikesPending.remove(track.id); if (owner.acceptsResponse()) toast(message); }
        });
    }

    private void pollDiscoveryImport(Track track, String upload, UiCallback owner,
            java.util.function.Consumer<String> apply, int attempt) {
        if (!owner.acceptsResponse()) { discoveryLikesPending.remove(track.id); return; }
        if (attempt >= 60 || upload.isEmpty()) {
            discoveryLikesPending.remove(track.id); toast("Трек ещё обрабатывается. Повтори лайк позже."); return;
        }
        api.get("/uploads/" + android.net.Uri.encode(upload), new UiCallback() {
            @Override void ok(JSONObject result) {
                if (!owner.acceptsResponse()) { discoveryLikesPending.remove(track.id); return; }
                String status = result.optString("status");
                if (status.equals("ready") || status.equals("duplicate")) { apply.accept(result.optString("track_id")); return; }
                if (status.equals("failed")) { fail(result.optString("error","Не удалось добавить трек")); return; }
                playbackSection.stateHandler.postDelayed(() -> pollDiscoveryImport(track,upload,owner,apply,attempt+1),1500);
            }
            @Override void fail(String message) { discoveryLikesPending.remove(track.id); if (owner.acceptsResponse()) toast(message); }
        });
    }

    private Track currentTrack() { return playbackSection.currentTrack(); }

    public long effectiveDuration() { return playbackSection.effectiveDuration(); }

    @Override public void toggleOffline(Track track, int position) { trackActions().toggleOffline(track); }

    public void downloadTrack(Track track, boolean notifyUser) {
        final String ownerOrigin=api.origin(),ownerCookie=api.cookie();
        if (offline.contains(track.id) || !downloadsInProgress.add(track.id)) return;
        if (librarySection.adapter != null) librarySection.adapter.setDownloading(track.id, true);
        if (notifyUser) toast("Скачивание началось");
        offline.download(track, api.cookie(), settings.downloadQuality(), new OfflineStore.Callback() {
            @Override public void done() { runOnUiThread(() -> {
                if(uiClosed||!ownerOrigin.equals(api.origin())||!ownerCookie.equals(api.cookie()))return;
                downloadsInProgress.remove(track.id);
                if (librarySection.adapter != null) librarySection.adapter.setDownloading(track.id, false);
                if (notifyUser) toast("Трек доступен без интернета");
            }); }
            @Override public void failure(String message) { runOnUiThread(() -> {
                if(uiClosed||!ownerOrigin.equals(api.origin())||!ownerCookie.equals(api.cookie()))return;
                downloadsInProgress.remove(track.id);
                if (librarySection.adapter != null) librarySection.adapter.setDownloading(track.id, false);
                if (notifyUser) toast(message);
            }); }
        });
    }

    public void saveListenedLikedTrack(String mediaId) {
        final String ownerOrigin=api.origin(),ownerCookie=api.cookie();
        Track listened = playbackSection.playbackTracks.get(mediaId);
        if (!settings.autoSaveLikes() || settings.autoSaveWifiOnly() && !isWifi() || listened == null || listened.remote || listened.external || !listened.liked || offline.contains(listened.id) || !downloadsInProgress.add(listened.id)) return;
        if (librarySection.adapter != null) librarySection.adapter.setDownloading(listened.id, true);
        offline.saveFromPlaybackCache(listened, api.cookie(), playbackQuality(listened, streamQuality()), new OfflineStore.Callback() {
            @Override public void done() { runOnUiThread(() -> {
                if(uiClosed||!ownerOrigin.equals(api.origin())||!ownerCookie.equals(api.cookie()))return;
                downloadsInProgress.remove(listened.id);
                if (librarySection.adapter != null) librarySection.adapter.setDownloading(listened.id, false);
            }); }
            @Override public void failure(String message) { runOnUiThread(() -> {
                if(uiClosed||!ownerOrigin.equals(api.origin())||!ownerCookie.equals(api.cookie()))return;
                downloadsInProgress.remove(listened.id);
                if (librarySection.adapter != null) librarySection.adapter.setDownloading(listened.id, false);
                // Playback may finish with a partial cache or a different negotiated variant.
                // Complete the offline copy through the regular download path.
                if (settings.autoSaveLikes() && listened.liked && !offline.contains(listened.id)
                        && (!settings.autoSaveWifiOnly() || isWifi())) {
                    downloadTrack(listened, false);
                }
            }); }
        });
    }

    private void showPlaylistChooser() { librarySection.showPlaylistChooser(); }

    private PlaylistActions playlistActions() {
        if (playlistActionsController != null && playlistActionsController.active()) return playlistActionsController;
        if (playlistActionsController != null) playlistActionsController.close();
        final UiCallback owner = actionOwner();
        final String origin = api.origin(), cookie = api.cookie();
        playlistActionsController = new PlaylistActions(this, owner::acceptsResponse,
                (method, path, body, callback) -> api.sessionRequest(method, path, body, origin, cookie, screenCallback(callback, false)),
                this::showChoiceScreen, this::showPlaylistEditor, new PlaylistActions.Host() {
                    @Override public int generation() { return librarySection.trackLoadGeneration; }
                    @Override public String playlistId() { return librarySection.activePlaylistId; }
                    @Override public void created(String id, String title) {
                        librarySection.activePlaylistId = id; librarySection.activePlaylistTitle = title; resetLibrarySearch();
                        librarySection.historyMode = false; librarySection.playlistMode = true; librarySection.downloadedOnly = false; librarySection.likedOnly = false;
                        updateTabs(); loadTracks();
                    }
                    @Override public void renamed(String title) { librarySection.activePlaylistTitle = title; updateTabs(); }
                    @Override public void deleted() {
                        resetLibrarySearch(); librarySection.playlistMode = false;
                        librarySection.activePlaylistId = ""; librarySection.activePlaylistTitle = ""; librarySection.likedOnly = true; updateTabs(); loadTracks();
                    }
                    @Override public void chooser() { showPlaylistChooser(); }
                    @Override public void reload() { loadTracks(); }
                    @Override public void addBatch(String id, List<Track> tracks) { addTracksToPlaylist(id, tracks); }
                }, this::toast);
        return playlistActionsController;
    }

    public void promptNewPlaylist() { playlistActions().create(); }

    public void manageActivePlaylist() { playlistActions().manage(librarySection.activePlaylistId, librarySection.activePlaylistTitle); }

    private void promptRenamePlaylist() {
        promptRenamePlaylist(librarySection.activePlaylistId, librarySection.activePlaylistTitle);
    }

    public UiCallback actionOwner() {
        return new UiCallback() {
            @Override void ok(JSONObject json) {}
            @Override void fail(String message) {}
        };
    }

    private void promptRenamePlaylist(String id, String title) { playlistActions().rename(id, title); }

    private EditorViews editorViews() {
        return new EditorViews(this, this::input, this::button, this::smallButton);
    }

    private Dialog showPlaylistEditor(String headingText, String initial, Consumer<String> saveAction) {
        final UiCallback owner = actionOwner();
        return new PlaylistEditorDialog(this, editorViews(), this::applySystemInsets, this::toast)
                .show(headingText, initial, saveAction, () -> { if (owner.acceptsResponse()) showPlaylistChooser(); });
    }

    private void confirmDeletePlaylist() {
        confirmDeletePlaylist(librarySection.activePlaylistId, librarySection.activePlaylistTitle);
    }

    private void confirmDeletePlaylist(String id, String title) { playlistActions().confirmDelete(id, title); }

    @Override public void managePlaylists(Track track, int position) {
        trackActions().menu(track, () -> playNext(track, position), () -> choosePlaylistForTrack(track));
    }

    @Override public void selectionChanged(int count) {
        if (librarySection.selectionBar == null || librarySection.selectionTitle == null) return;
        boolean active = librarySection.adapter != null && librarySection.adapter.selectionMode();
        librarySection.selectionBar.setVisibility(active ? View.VISIBLE : View.GONE);
        librarySection.selectionTitle.setText("Выбрано: " + count);
        if (librarySection.selectButton != null) librarySection.selectButton.setText(active ? "✕" : "☑");
    }

    public void bulkDownload(List<Track> tracks) { trackActions().downloadBatch(tracks); }

    public void bulkAddToPlaylist(List<Track> tracks) { playlistActions().chooseForBatch(tracks); }

    private TrackBatchActions trackBatchActions() { return trackActions().batches(); }

    private void addTracksToPlaylist(String playlistId, List<Track> tracks) { trackActions().addBatch(playlistId, tracks); }

    public void confirmBulkDelete(List<Track> tracks) { trackActions().confirmDeleteBatch(tracks); }

    private void confirmDeleteTrack(Track track) { trackActions().confirmDelete(track); }

    private MediaItem mediaItemFor(Track track) { return playbackSection.mediaItemFor(track); }

    private String streamQuality() { return playbackSection.streamQuality(); }

    private String playbackQuality(Track track, String requested) { return playbackSection.playbackQuality(track, requested); }

    public boolean isWifi() {
        ConnectivityManager manager = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        NetworkCapabilities capabilities = manager == null ? null : manager.getNetworkCapabilities(manager.getActiveNetwork());
        return capabilities != null && capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
    }

    private void playNext(Track track, int position) { playbackSection.playNext(track, position); }

    private void manageTrackCover(Track track) { trackActions().cover(track); }

    private void coverPicked(Uri uri) { if (trackActionsController != null) trackActionsController.coverPicked(uri); }

    private void applyTrackCover(Track track, String url) {
        track.coverUrl = url;
        Track queued = playbackSection.playbackTracks.get(track.id);
        if (queued != null && !queued.remote) queued.coverUrl = url;
        offline.updateMetadata(track);
        if (librarySection.adapter != null) librarySection.adapter.updateTrack(track, visible -> visible.coverUrl = url);
        updatePlayer();
    }

    public void recordHistory(String trackId) {
        if (trackId.startsWith("hitmos:")) return;
        Track track=playbackSection.playbackTracks.get(trackId);if(track!=null&&track.remote)return;
        JSONObject body = new JSONObject(); try { body.put("track_id", trackId); } catch (Exception ignored) {}
        api.post("/history", body, new ApiClient.Callback() {
            @Override public void success(JSONObject json) {}
            @Override public void failure(String message) {}
        });
    }

    private void choosePlaylistForTrack(Track track) {
        playlistActions().chooseForTrack(track, librarySection.playlistMode ? librarySection.activePlaylistId : "", librarySection.activePlaylistTitle);
    }

    private void editTrackTags(Track track, int position) { trackActions().tags(track); }

    private void showUploadHistory() { librarySection.showUploadHistory(); }

    public void connectController() { playbackSection.connectController(); }

    public void updatePlayer() { playbackSection.updatePlayer(); }

    private void restorePlaybackState() { playbackSection.restorePlaybackState(); }

    private void scheduleStateSave() { playbackSection.scheduleStateSave(); }

    public boolean connectRemoteActive() { return connectSection.connectRemoteActive(); }

    public void applyConnectState(JSONObject state) { connectSection.applyConnectState(state); }

    public long connectRemotePositionMs() { return connectSection.connectRemotePositionMs(); }

    public JSONObject connectPlaybackState() { return connectSection.connectPlaybackState(); }

    private JSONObject connectTransferState(String targetDeviceId) { return connectSection.connectTransferState(targetDeviceId); }

    public void showConnectDevices() { connectSection.showConnectDevices(); }

    private void savePlaybackState() { playbackSection.savePlaybackState(); }

    private void openFullPlayer() { playbackSection.openFullPlayer(); }

    private void updateFullPlayer() { playbackSection.updateFullPlayer(); }

    private void showDefaultCover(ImageView target) { playbackSection.showDefaultCover(target); }

    private void enableGlobalShuffle() { playbackSection.enableGlobalShuffle(); }

    private void applyGlobalShuffle(List<Track> tracks) { playbackSection.applyGlobalShuffle(tracks); }

    private String coverFor(Track track) { return playbackSection.coverFor(track); }

    private void showRemoteQueue() { playbackSection.showRemoteQueue(); }

    private void showQueue() { playbackSection.showQueue(); }

    private void showQueueItemActions(int index) { playbackSection.showQueueItemActions(index); }

    private void keepOnlyCurrent() { playbackSection.keepOnlyCurrent(); }

    private void togglePlayback() { playbackSection.togglePlayback(); }

    private void seekPrevious() { playbackSection.seekPrevious(); }

    private void skipToNext() { playbackSection.skipToNext(); }

    private void applySystemInsets(View view) { musicUi.applySystemInsets(view); }

    public void disconnectController() { playbackSection.disconnectController(); }

    @Override protected void onDestroy() {
        uiClosed=true;DiagnosticLog.add(this,"activity destroy");
        if (accountScreens != null) accountScreens.close();
        if (problemReportScreen != null) problemReportScreen.close();
        if (downloadManagerScreen != null) downloadManagerScreen.close();
        if (playlistActionsController != null) playlistActionsController.close();
        if (trackActionsController != null) trackActionsController.close();
        librarySection.close();
        for(Dialog dialog:new ArrayList<>(readDialogs))dialog.dismiss();
        playbackSection.close();
        if(settingsScreen!=null)settingsScreen.close();
        for(ReadScope scope:new ArrayList<>(readScopes))scope.close();
        if(api!=null)api.finish();if(images!=null)images.close();if(offline!=null)offline.finish();smartCacheCatalogExecutor.shutdownNow();super.onDestroy();
    }

    @Override protected void onStart() {
        super.onStart();
        DiagnosticLog.add(this,"activity start");
        if (!uploadReceiverRegistered) {
            ContextCompat.registerReceiver(this, uploadReceiver, new IntentFilter(UploadService.ACTION_STATUS), ContextCompat.RECEIVER_NOT_EXPORTED);
            uploadReceiverRegistered = true;
        }
    }

    @Override protected void onStop() {
        DiagnosticLog.add(this,"activity stop");
        savePlaybackState();
        if (uploadReceiverRegistered) { unregisterReceiver(uploadReceiver); uploadReceiverRegistered = false; }
        super.onStop();
    }

    private void cancelLibraryRequest() { librarySection.cancelLibraryRequest(); }

    public ReadScope newReadScope() {
        final String origin = api.origin(), cookie = api.cookie();
        ReadScope scope = new ReadScope((path, callback) -> api.sessionRequest("GET", path, null, origin, cookie, callback),
                this::runOnUiThread, () -> !uiClosed && !isFinishing() && !isDestroyed() && origin.equals(api.origin()) && cookie.equals(api.cookie()), readScopes::remove);
        readScopes.add(scope); return scope;
    }

    public ReadScope newNavigationScope() {
        if (navigationReads != null) navigationReads.close();
        navigationReads = newReadScope(); return navigationReads;
    }

    public void ownReadDialog(Dialog dialog, ReadScope scope) {
        readDialogs.add(dialog);
        dialog.setOnDismissListener(d -> { readDialogs.remove(dialog); scope.close(); });
    }

    private ApiRequest sessionGet(String path, ApiClient.Callback callback) {
        return api.sessionRequest("GET", path, null, api.origin(), api.cookie(), callback);
    }

    abstract class UiCallback extends SessionUiCallback {
        UiCallback() { this(false); }
        UiCallback(boolean changesSession) {
            super(MainActivity.this, () -> api, MainActivity.this::uiAlive,
                    MainActivity.this::authenticationFailed, changesSession);
        }
    }

    private LinearLayout column() { return musicUi.column(); }

    private TextView label(String text, int sp, int color) { return musicUi.label(text, sp, color); }

    private EditText input(String hint, boolean password) { return musicUi.input(hint, password); }

    private Button button(String text) { return musicUi.button(text); }

    private Button smallButton(String text) { return musicUi.smallButton(text); }

    private Button headerButton(String text, String description) { return musicUi.headerButton(text, description); }

    private Button menuRow(String text) { return musicUi.menuRow(text); }

    private View navItem(int drawable, String text) { return musicUi.navItem(drawable, text); }

    private void setNavActive(View view, boolean active) { musicUi.setNavActive(view, active); }

    private void showChoiceScreen(String title, String[] choices, int selected, IntConsumer callback) {
        showChoiceScreen(title, choices, selected, callback, this::showSettings);
    }

    private void showChoiceScreen(String title, String[] choices, int selected, IntConsumer callback, Runnable backAction) {
        Dialog dialog = new Dialog(this); dialog.requestWindowFeature(Window.FEATURE_NO_TITLE); LinearLayout screen = column(); screen.setPadding(dp(16), dp(8), dp(16), dp(18));
        LinearLayout top = new LinearLayout(this); top.setGravity(Gravity.CENTER_VERTICAL); Button close = smallButton("‹"); close.setTextSize(28); TextView heading = label(title, 21, this.getColor(R.color.signal_text)); heading.setTypeface(null, android.graphics.Typeface.BOLD); heading.setGravity(Gravity.CENTER); ScreenHeader.bind(top, close, heading, null); screen.addView(top);
        View list = new SettingsViews(this).choices(choices, selected, this::menuRow, index -> {
            dialog.dismiss();
            callback.accept(index);
        });
        screen.addView(list, new LinearLayout.LayoutParams(-1, 0, 1)); close.setOnClickListener(v -> { dialog.dismiss(); backAction.run(); }); dialog.setOnCancelListener(d -> backAction.run()); dialog.setContentView(screen); dialog.show(); if (dialog.getWindow() != null) { dialog.getWindow().setLayout(-1, -1); dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent); } applySystemInsets(screen);
    }

    private Button collectionDownloadButton(Track track) { return librarySection.collectionDownloadButton(track); }

    private ImageButton collectionLikeButton(Track track) { return librarySection.collectionLikeButton(track); }

    private ImageButton iconButton(int drawable, String description, int backgroundColor) { return musicUi.iconButton(drawable, description, backgroundColor); }

    private GradientDrawable round(int color, int radiusDp) { return musicUi.round(color, radiusDp); }

    private void toast(String value) { musicUi.toast(value); }

    private int dp(int value) { return musicUi.dp(value); }

    private LinearLayout.LayoutParams margin(int width, int height, int left, int top, int right, int bottom) { return musicUi.margin(width, height, left, top, right, bottom); }

    private LinearLayout.LayoutParams margin(int width, int height, int left, int top, int right, int bottom, float weight) { return musicUi.margin(width, height, left, top, right, bottom, weight); }
}
