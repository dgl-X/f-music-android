package org.familymusic.client;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.BitmapDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;

/**
 * Opt-in native Android View renders, not screenshots from an emulator or device.
 * FM_UI_AUDIT_DIR=/absolute/output ./gradlew testDebugUnitTest --tests '*NativeUiAuditTest'
 * Uses only demonstration data; no network, accounts, playback or production storage.
 * Geometry findings are recorded separately so the same harness can capture a known-bad baseline.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class, qualifiers = "w390dp-h844dp-night-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class NativeUiAuditTest {
    private static final String LONG_TITLE = "Музыка, которая остаётся с нами после долгого дня";
    private File directory;
    private int width;
    private String variant;

    @Test public void renderNativeDestinationsForVisualAudit() throws Exception {
        String output = System.getenv("FM_UI_AUDIT_DIR");
        Assume.assumeTrue("Native UI renders are opt-in", output != null && !output.isBlank());
        directory = new File(output);
        assertTrue(directory.isDirectory() || directory.mkdirs());
        File findings = new File(directory, "geometry-findings.tsv");
        try (FileWriter writer = new FileWriter(findings)) { writer.write("variant\tscreen\tissue\tview\ttext\n"); }
        for (int dpWidth : new int[]{320, 390}) for (boolean night : new boolean[]{true, false}) {
            for (float scale : new float[]{1f, 1.5f}) renderVariant(dpWidth, night, scale);
        }
        try (FileWriter writer = new FileWriter(new File(directory, "README.txt"))) {
            writer.write("Native Android View renders via Robolectric NATIVE graphics, SDK28.\n"
                    + "320/390dp, light/dark, fontScale1/1.5, 844dp canvas.\n"
                    + "Geometry findings are audit observations, not end-to-end or device proof.\n"
                    + "Scroll containers intentionally permit off-screen content. No real user data.\n");
        }
    }

    private void renderVariant(int dpWidth, boolean night, float scale) throws Exception {
        RuntimeEnvironment.setQualifiers("w" + dpWidth + "dp-h844dp-" + (night ? "night" : "notnight") + "-mdpi");
        ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class);
        Activity activity = controller.get();
        activity.setTheme(R.style.Theme_FamilyMusic);
        controller.setup();
        Configuration configuration = new Configuration(activity.getResources().getConfiguration());
        configuration.fontScale = scale;
        activity.getResources().updateConfiguration(configuration, activity.getResources().getDisplayMetrics());
        width = dpWidth;
        variant = dpWidth + "-" + (night ? "dark" : "light") + "-font" + Math.round(scale * 100);
        MusicUi ui = new MusicUi(activity);
        try {
            JSONArray items = demoItems();
            NavigationHubViews navigation = new NavigationHubViews(activity, route -> {}, query -> {});
            for (String destination : new String[]{"listen", "library", "search"}) {
                navigation.show(destination);
                if (destination.equals("listen")) {
                    navigation.homeShelf("history", new JSONObject().put("items", items),
                            (url, image) -> artwork(image, url.hashCode()), (tracks, index, source) -> {});
                    navigation.homeShelf("library", new JSONObject().put("items", items),
                            (url, image) -> artwork(image, url.hashCode()), (tracks, index, source) -> {});
                }
                capture(activity, navigation.screen, "home-" + destination);
            }
            FullPlayerViews.Page full = new FullPlayerViews(activity, ui::headerButton, ui::iconButton).create(true);
            full.fullTitle.setText(LONG_TITLE);
            full.fullArtist.setText("Северный берег, Линии");
            full.fullQuality.setText("Оригинал · FLAC");
            full.fullTime.setText("1:24   ·   4:18");
            full.fullSeek.setProgress(320);
            full.fullDislike.setVisibility(View.VISIBLE);
            artwork(full.fullCover, 1);
            capture(activity, full.screen, "full-player");
            MiniPlayerViews.Page mini = new MiniPlayerViews(activity, ui::iconButton).create(() -> {}, () -> {}, () -> {}, () -> {});
            mini.title.setText(LONG_TITLE); mini.artist.setText("Северный берег, Линии"); mini.progress.setProgress(320); artwork(mini.cover, 1);
            LinearLayout miniCanvas = ui.column();
            miniCanvas.setPadding(8, 24, 8, 24);
            miniCanvas.addView(mini.root, new LinearLayout.LayoutParams(-1, -2));
            capture(activity, miniCanvas, "mini-player");
            QueueViews.Local queue = new QueueViews(activity, ui::smallButton, ui::menuRow).local("Мне нравится", 6, 1,
                    index -> new MediaItem.Builder().setMediaId("demo-" + index).setMediaMetadata(new MediaMetadata.Builder()
                            .setTitle(index == 3 ? LONG_TITLE : "Ночной маршрут " + (index + 1)).setArtist("Северный берег").build()).build(),
                    index -> {});
            capture(activity, queue.screen, "queue");
            QueueViews.Local emptyQueue = new QueueViews(activity, ui::smallButton, ui::menuRow).local("Очередь", 0, -1,
                    index -> MediaItem.EMPTY, index -> {});
            capture(activity, emptyQueue.screen, "queue-empty");
            LoginViews.Page login = new LoginViews(activity).create("https://music.example.com");
            capture(activity, login.root, "login");
            LinearLayout settings = ui.column();
            settings.setPadding(16, 16, 16, 16);
            SettingsViews settingsViews = new SettingsViews(activity);
            settingsViews.addSection(settings, "Воспроизведение");
            settingsViews.addSetting(settings, "Качество музыки", "Оригинал · Для этой сети", () -> {});
            settingsViews.addSetting(settings, "Умный кэш", "Музыка остаётся доступной при нестабильной связи", () -> {});
            settingsViews.addToggle(settings, "Сохранять любимые треки", "После полного прослушивания, только через Wi-Fi", true, value -> {});
            settingsViews.addSection(settings, "Ваш аккаунт");
            settingsViews.addSetting(settings, "Моя статистика", "Время прослушивания и любимые исполнители", () -> {});
            settingsViews.addSetting(settings, "Устройства", "Входы и активные сессии", () -> {});
            ScrollView settingsScroll = new ScrollView(activity); settingsScroll.addView(settings);
            capture(activity, settingsScroll, "settings-widgets");
            CatalogCardViews catalog = new CatalogCardViews(activity, (url, image) -> artwork(image, url.hashCode()));
            LinearLayout catalogRows = ui.column(); catalogRows.setPadding(16, 16, 16, 16);
            for (int i = 0; i < 4; i++) catalogRows.addView(catalog.album(new JSONObject().put("id", i + 1)
                    .put("name", i == 2 ? LONG_TITLE : "После полуночи " + (i + 1)).put("artist", "Северный берег")
                    .put("year", 2026).put("track_count", 12).put("cover_track_id", "demo-" + i), () -> {}));
            capture(activity, catalogRows, "catalog-albums");
            PlaylistChooserViews playlists = new PlaylistChooserViews(activity, ui::smallButton,
                    (url, image) -> artwork(image, url.hashCode()), seconds -> "4 мин.");
            capture(activity, playlists.create(new JSONArray(), () -> {}, () -> {}, (id, title) -> {}, (id, title) -> {}), "playlists-empty");
            JSONArray playlistItems = new JSONArray().put(new JSONObject().put("id", "demo-1").put("title", "Вечер дома")
                    .put("track_count", 12).put("cover_track_id", "demo-1"))
                    .put(new JSONObject().put("id", "demo-2").put("title", LONG_TITLE).put("track_count", 28));
            capture(activity, playlists.create(playlistItems, () -> {}, () -> {}, (id, title) -> {}, (id, title) -> {}), "playlists");
            EditorViews.Playlist editor = new EditorViews(activity, ui::input, ui::button, ui::smallButton)
                    .playlist("Новый плейлист", "Дорога домой");
            capture(activity, editor.screen, "playlist-editor");
            RecommendationsViews recommendations = new RecommendationsViews(activity, ui::smallButton,
                    (url, image) -> artwork(image, url.hashCode()));
            JSONObject selections = new JSONObject().put("sections", new JSONArray()
                    .put(new JSONObject().put("title", "На вечер").put("subtitle", "Знакомые мелодии и новые сочетания").put("items", items))
                    .put(new JSONObject().put("title", "Из вашей библиотеки").put("subtitle", "Музыка, к которой хочется вернуться").put("items", items)));
            capture(activity, recommendations.create(selections, () -> {}, (tracks, index, source) -> {}), "recommendations");
            List<Track> tracks = new ArrayList<>();
            for (int i = 0; i < items.length(); i++) tracks.add(new Track(items.getJSONObject(i)));
            CollectionPageViews.Page collection = new CollectionPageViews(activity, ui::button, ui::smallButton,
                    (url, image) -> artwork(image, url.hashCode())).create("Северный берег", "После полуночи", tracks, false,
                    new CollectionPageViews.Actions() { public void back() {} public void play(boolean shuffle) {} public void download() {} });
            new CollectionTrackViews(activity).append(collection.tracks, tracks, true,
                    track -> ui.iconButton(R.drawable.ic_player_heart, "Мне нравится", Color.TRANSPARENT),
                    track -> ui.iconButton(R.drawable.ic_nav_download, "Скачать трек", Color.TRANSPARENT), (track, index) -> {});
            capture(activity, collection.screen, "album");
            ScrollView albumScroll = (ScrollView) collection.screen.getChildAt(1);
            albumScroll.scrollTo(0, albumScroll.getChildAt(0).getHeight());
            capture(activity, collection.screen, "album-tracks");
            renderAdditionalDestinations(activity, ui, items, tracks);
        } finally { controller.pause().stop().destroy(); }
    }

    private void renderAdditionalDestinations(Activity activity, MusicUi ui, JSONArray items, List<Track> tracks) throws Exception {
        LinearLayout trackRows = ui.column(); trackRows.setPadding(12, 12, 12, 18);
        TextView listHeading = ui.label("Все треки", 26, activity.getColor(R.color.signal_text));
        listHeading.setTypeface(null, android.graphics.Typeface.BOLD); trackRows.addView(listHeading);
        trackRows.addView(ui.input("Поиск музыки", false), new LinearLayout.LayoutParams(-1, -2));
        TrackAdapter adapter = new TrackAdapter(null, null, null);
        for (int i = 0; i < items.length(); i++) {
            TrackAdapter.Holder holder = adapter.onCreateViewHolder(trackRows, 0);
            holder.title.setText(items.getJSONObject(i).getString("title"));
            holder.artist.setText("Северный берег · После полуночи");
            holder.download.setText(i == 0 ? "✓" : "↓");
            LikeIcon.bind(holder.like, i < 2, activity.getColor(R.color.signal_muted));
            artwork(holder.cover, i);
            if (i == 0) holder.itemView.setBackgroundColor(activity.getColor(R.color.signal_selected));
            holder.itemView.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
            trackRows.addView(holder.itemView);
        }
        ScrollView trackScroll = new ScrollView(activity); trackScroll.addView(trackRows);
        capture(activity, trackScroll, "track-rows");

        DownloadManagerViews downloads = new DownloadManagerViews(activity, ui::smallButton);
        SharedPreferences likedState = activity.getSharedPreferences("native_audit_likes", Context.MODE_PRIVATE);
        likedState.edit().clear().putString("status", "active").putString("message", "Сохранено 7 из 12 любимых треков")
                .putInt("progress", 58).commit();
        JSONArray history = new JSONArray().put(new JSONObject().put("name", "После полуночи.flac").put("status", "ready"))
                .put(new JSONObject().put("name", "Ночной маршрут.mp3").put("status", "failed").put("error", "Соединение прервано. Можно повторить."));
        DownloadManagerViews.Page downloadPage = downloads.shell();
        downloads.summaries(downloadPage.content, history, likedState);
        JSONArray tasks = new JSONArray().put(new JSONObject().put("track", items.getJSONObject(0)).put("status", "downloading").put("progress", 64))
                .put(new JSONObject().put("track", items.getJSONObject(3)).put("status", "failed").put("error", "Нет соединения с сервером"));
        downloadPage.content.addView(downloads.sectionTitle("Скачивание на устройство"));
        downloads.tasks(downloadPage.content, tasks, (track, pause) -> {});
        downloadPage.content.addView(downloads.sectionTitle("Сохранено на устройстве"));
        downloads.saved(downloadPage.content, tracks.subList(0, 2), track -> {});
        capture(activity, downloadPage.screen, "downloads");
        likedState.edit().clear().commit();
        DownloadManagerViews.Page emptyDownloads = downloads.shell();
        downloads.summaries(emptyDownloads.content, new JSONArray(), likedState);
        capture(activity, emptyDownloads.screen, "downloads-empty");

        SharedPreferences uploadState = activity.getSharedPreferences("native_audit_upload", Context.MODE_PRIVATE);
        List<Uri> uris = new ArrayList<>();
        for (int i = 0; i < 4; i++) uris.add(Uri.parse("content://native-audit/" + (i == 2 ? "Длинное название трека после долгого дня.flac" : "Ночной маршрут " + (i + 1) + ".mp3")));
        SharedPreferences.Editor uploadEdit = uploadState.edit().clear();
        UploadBatch.write(uploadEdit, uris);
        uploadEdit.putString("status", "failed").putString("uri", uris.get(0).toString()).putString("name", "Ночной маршрут 1.mp3")
                .putString("error", "Соединение прервано. Очередь сохранена, загрузку можно продолжить.")
                .putInt("progress", 48).putInt("batch_total", 6).putInt("batch_done", 2).commit();
        DownloadManagerViews.Page uploads = downloads.shell();
        new UploadBatchViews(activity, ui::smallButton, ui::menuRow, downloads::note).append(uploads.content, uploadState,
                new int[]{0}, () -> {}, new UploadBatchViews.Actions() {
                    public void pauseOrResume(boolean stopped) {} public void cancelAll() {} public void remove(Uri uri) {}
                });
        capture(activity, uploads.screen, "upload-batch-error");

        ProblemReportForm report = new ProblemReportForm(activity);
        report.description.setText("После нескольких переключений пропала перемотка. Музыка продолжала играть.");
        LinearLayout reportRoot = ui.column();
        TextView reportTitle = ui.label("Сообщить об ошибке", 24, activity.getColor(R.color.signal_text));
        reportTitle.setPadding(20, 20, 20, 12); reportRoot.addView(reportTitle);
        reportRoot.addView(report.content);
        reportRoot.addView(ui.button("Отправить"), new LinearLayout.LayoutParams(-1, -2));
        ScrollView reportScroll = new ScrollView(activity); reportScroll.addView(reportRoot);
        capture(activity, reportScroll, "problem-report-form");

        DiscoveryPageViews discovery = new DiscoveryPageViews(activity, () -> {}, () -> {},
                (url, image) -> artwork(image, url.hashCode()), track -> {}, (track, liked, completed) -> completed.run());
        discovery.setFeedback((track, blocked, completed) -> completed.accept(""));
        discovery.bind(tracks, tracks.get(0), true, false, "");
        capture(activity, discovery.screen, "discoveries");
        discovery.bind(new ArrayList<>(), null, false, true, "Подбираем музыку…");
        capture(activity, discovery.screen, "discoveries-loading");
        discovery.bind(new ArrayList<>(), null, false, false, "Источник временно недоступен. Попробуйте ещё раз.");
        capture(activity, discovery.screen, "discoveries-error");
        RecommendationsViews recommendations = new RecommendationsViews(activity, ui::smallButton,
                (url, image) -> artwork(image, url.hashCode()));
        capture(activity, recommendations.create(new JSONObject(), () -> {}, (selection, index, source) -> {}), "recommendations-empty");
        NavigationHubViews emptyHome = new NavigationHubViews(activity, route -> {}, query -> {});
        emptyHome.show("listen");
        emptyHome.homeShelf("history", new JSONObject().put("items", new JSONArray()), (url, image) -> {}, (selection, index, source) -> {});
        emptyHome.homeShelf("library", new JSONObject().put("items", new JSONArray()), (url, image) -> {}, (selection, index, source) -> {});
        capture(activity, emptyHome.screen, "home-empty");
        emptyHome.homeShelfFailed("library", "Нет соединения с сервером", () -> {});
        capture(activity, emptyHome.screen, "home-library-error");
        SessionViews sessions = new SessionViews(activity, ui::smallButton, ui::menuRow);
        LinearLayout sessionContent = ui.column(); sessionContent.setPadding(16, 16, 16, 20);
        JSONObject sessionData = new JSONObject().put("items", new JSONArray()
                .put(new JSONObject().put("id", "demo-session-1").put("current", true).put("device_name", "Android · это устройство")
                        .put("client_name", "Family Music Android").put("last_seen_at", "2026-01-01T10:00:00Z"))
                .put(new JSONObject().put("id", "demo-session-2").put("current", false).put("device_name", "Домашний компьютер")
                        .put("client_name", "WEB-плеер").put("last_seen_at", "2026-01-01T09:30:00Z")));
        sessions.bind(sessionContent, sessionData, item -> {}, () -> {});
        ScrollView sessionScroll = new ScrollView(activity); sessionScroll.addView(sessionContent);
        capture(activity, sessionScroll, "sessions");
        sessions.bind(sessionContent, new JSONObject(), item -> {}, () -> {});
        capture(activity, sessionScroll, "sessions-empty");
        QueueViews queueViews = new QueueViews(activity, ui::smallButton, ui::menuRow);
        QueueViews.Remote remoteQueue = queueViews.remote();
        List<ConnectRemoteQueue.Row> queueRows = new ArrayList<>();
        for (int i = 0; i < 4; i++) queueRows.add(new ConnectRemoteQueue.Row("demo-" + i,
                i == 2 ? LONG_TITLE : "Ночной маршрут " + (i + 1), "Северный берег", i == 1));
        queueViews.bindRemote(remoteQueue, new ConnectRemoteQueue.Page(0, 18, 1, queueRows, false, ""));
        capture(activity, remoteQueue.screen, "remote-queue");
        queueViews.bindRemote(remoteQueue, new ConnectRemoteQueue.Page(0, 0, -1, new ArrayList<>(), false,
                "Устройство временно недоступно. Нажмите Обновить."));
        capture(activity, remoteQueue.screen, "remote-queue-error");
        CollectionPageViews.Page emptyAlbum = new CollectionPageViews(activity, ui::button, ui::smallButton,
                (url, image) -> {}).create("Северный берег", "После полуночи", new ArrayList<>(), false,
                    new CollectionPageViews.Actions() { public void back() {} public void play(boolean shuffle) {} public void download() {} });
        capture(activity, emptyAlbum.screen, "album-empty");
        renderStatistics(activity, ui, false);
        renderStatistics(activity, ui, true);
    }

    /** Invokes only the existing pure statistics View factory; never creates its API/lifecycle. */
    private void renderStatistics(Activity activity, MusicUi ui, boolean server) throws Exception {
        ServerSettingsActivity presentation = Robolectric.buildActivity(ServerSettingsActivity.class).get();
        presentation.setTheme(R.style.Theme_FamilyMusic);
        Configuration configuration = new Configuration(activity.getResources().getConfiguration());
        presentation.getResources().updateConfiguration(configuration, presentation.getResources().getDisplayMetrics());
        LinearLayout content = new LinearLayout(presentation); content.setOrientation(LinearLayout.VERTICAL);
        content.setBackgroundColor(presentation.getColor(R.color.signal_background)); content.setPadding(16, 16, 16, 20);
        java.lang.reflect.Field contentField = ServerSettingsActivity.class.getDeclaredField("content");
        contentField.setAccessible(true); contentField.set(presentation, content);
        TextView title = ui.label(server ? "Статистика сервера" : "Моя статистика", 26, activity.getColor(R.color.signal_text));
        title.setTypeface(null, android.graphics.Typeface.BOLD); content.addView(title);
        if (!server) {
            content.addView(SettingsPeriodViews.create(presentation, new String[]{"7 дней", "30 дней", "Всё время"},
                    new String[]{"7", "30", "all"}, "7", ui::smallButton, value -> {}));
            content.addView(ui.smallButton("Обновить"), new LinearLayout.LayoutParams(-1, -2));
        }
        List<SettingsStatistics.Group> groups;
        if (server) {
            JSONObject stats = new JSONObject().put("library", new JSONObject().put("tracks", 128).put("artists", 12).put("albums", 24).put("duration_seconds", 18600))
                    .put("users", new JSONObject().put("users", 2).put("active_sessions", 2))
                    .put("disk", new JSONObject().put("free_bytes", 9000000000L).put("total_bytes", 20000000000L));
            JSONObject metrics = new JSONObject().put("api", new JSONObject().put("requests", 4821).put("errors_5xx", 0).put("uptime_seconds", 3600))
                    .put("worker", new JSONObject().put("status", "ok"));
            groups = SettingsStatistics.server(stats, metrics);
        } else {
            JSONObject legacy = new JSONObject().put("summary", new JSONObject().put("recorded_plays", 212).put("unique_tracks", 48).put("likes", 16).put("playlists", 2));
            JSONObject measured = new JSONObject().put("period", "7").put("listening_seconds", 12420).put("elapsed_ms", 12420000L)
                    .put("qualified_plays", 48).put("active_days", 4).put("top_tracks", new JSONArray()).put("top_artists", new JSONArray()).put("top_albums", new JSONArray()).put("daily", new JSONArray());
            groups = SettingsStatistics.listening(legacy, measured, false);
        }
        java.lang.reflect.Method render = ServerSettingsActivity.class.getDeclaredMethod("groups", List.class);
        render.setAccessible(true); render.invoke(presentation, groups);
        ScrollView scroll = new ScrollView(activity); scroll.addView(content);
        capture(activity, scroll, server ? "server-statistics" : "personal-statistics");
    }

    private JSONArray demoItems() throws Exception {
        JSONArray array = new JSONArray();
        for (int i = 0; i < 6; i++) array.put(new JSONObject().put("id", "demo-" + i)
                .put("title", i == 3 ? LONG_TITLE : new String[]{"Ночной маршрут", "Тихий океан", "Не отпускай", "Воздух", "Отражения", "Свет"}[i])
                .put("artist", "Северный берег").put("album", "После полуночи").put("duration_seconds", 185)
                .put("cover_url", "demo:" + i).put("liked", i < 2));
        return array;
    }

    private void artwork(ImageView image, int seed) {
        int[] colors = {0xffdd7552, 0xff689b9a, 0xff8384b9, 0xffd5aa64, 0xffab6787};
        Bitmap bitmap = Bitmap.createBitmap(320, 320, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap); canvas.drawColor(colors[Math.floorMod(seed, colors.length)]);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG); paint.setColor(0x35ffffff); canvas.drawCircle(240, 100, 145, paint);
        paint.setColor(0x55122133); canvas.drawRect(0, 205, 320, 320, paint);
        paint.setColor(Color.WHITE); paint.setTextSize(20); canvas.drawText("f-music", 22, 38, paint);
        image.setImageDrawable(new BitmapDrawable(image.getResources(), bitmap));
    }

    private void capture(Activity activity, View root, String name) throws Exception {
        if (root.getParent() instanceof ViewGroup parent) parent.removeView(root);
        activity.setContentView(root);
        root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(844, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, width, 844);
        assertEquals(width, root.getWidth()); assertEquals(844, root.getHeight());
        recordGeometry(name, root);
        Bitmap bitmap = Bitmap.createBitmap(width, 844, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap); canvas.drawColor(activity.getColor(R.color.signal_background)); root.draw(canvas);
        File destination = new File(directory, variant + "-" + name + ".png");
        try (FileOutputStream stream = new FileOutputStream(destination)) { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)); }
        assertTrue(destination.length() > 100); bitmap.recycle();
    }

    private void recordGeometry(String name, View view) throws Exception {
        if (view.getVisibility() != View.VISIBLE) return;
        if (view instanceof TextView text && text.getLayout() != null && text.getHeight() > 0) {
            int available = text.getHeight() - text.getCompoundPaddingTop() - text.getCompoundPaddingBottom();
            if (text.getLayout().getHeight() > available + 1) finding(name, "text-height-clipped", text);
        }
        if (!(view instanceof ViewGroup group)) return;
        boolean scrolling = group instanceof ScrollView || group instanceof HorizontalScrollView;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) continue;
            if (!scrolling && (child.getLeft() < -1 || child.getTop() < -1 || child.getRight() > group.getWidth() + 1
                    || child.getBottom() > group.getHeight() + 1)) finding(name, "child-outside-parent", child);
            recordGeometry(name, child);
        }
    }

    private void finding(String name, String issue, View view) throws Exception {
        String text = view instanceof TextView label ? label.getText().toString().replace('\n', ' ').replace('\t', ' ') : "";
        if (text.length() > 110) text = text.substring(0, 110);
        try (FileWriter writer = new FileWriter(new File(directory, "geometry-findings.tsv"), true)) {
            writer.write(variant + "\t" + name + "\t" + issue + "\t" + view.getClass().getSimpleName() + "\t" + text + "\n");
        }
    }
}
