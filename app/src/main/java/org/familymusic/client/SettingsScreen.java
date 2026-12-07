package org.familymusic.client;

import android.app.Activity;
import android.app.Dialog;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import org.json.JSONObject;

/** Root settings screen. External navigation and playback commands belong to the host. */
final class SettingsScreen implements AutoCloseable {
    enum Action {
        WIFI_QUALITY, MOBILE_QUALITY, DOWNLOAD_QUALITY, NORMALIZATION_CHANGED,
        AUTO_SAVE_MODE, CACHE_SIZE, CACHE_DEPTH, PREFETCH_SIZE, DOWNLOAD_LIKED,
        DOWNLOADS, STORAGE, START_TAB, LIBRARY_SCOPE, SLEEP_TIMER,
        SESSIONS, DIAGNOSTICS, REPORT, LOGOUT
    }
    interface MeReader { ApiRequest read(ApiClient.Callback callback); }
    static final class Summary {
        final String likedDownloads, downloads, storage, sleepTimer;
        Summary(String likedDownloads, String downloads, String storage, String sleepTimer) {
            this.likedDownloads = likedDownloads; this.downloads = downloads;
            this.storage = storage; this.sleepTimer = sleepTimer;
        }
    }

    private final Activity activity;
    private final AppSettings settings;
    private final SettingsViews widgets;
    private final Function<String, Button> buttons, menuRows;
    private final Consumer<View> insets;
    private final BooleanSupplier ownerCurrent;
    private final Consumer<Action> actions;
    private final Consumer<String> serverSection;
    private final MeReader me;
    private Dialog dialog;
    private ApiRequest request;

    SettingsScreen(Activity activity, AppSettings settings, Function<String, Button> buttons,
            Function<String, Button> menuRows, Consumer<View> insets, BooleanSupplier ownerCurrent,
            Consumer<Action> actions, Consumer<String> serverSection, MeReader me) {
        this.activity = activity; this.settings = settings; this.widgets = new SettingsViews(activity);
        this.buttons = buttons; this.menuRows = menuRows; this.insets = insets;
        this.ownerCurrent = ownerCurrent; this.actions = actions;
        this.serverSection = serverSection; this.me = me;
    }

    void show(Summary summary) {
        close();
        Dialog shown = new Dialog(activity);
        dialog = shown;
        shown.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout screen = column(); screen.setBackgroundColor(activity.getColor(R.color.signal_background));
        screen.setPadding(dp(16), dp(8), dp(16), dp(18));
        LinearLayout top = new LinearLayout(activity); top.setGravity(Gravity.CENTER_VERTICAL);
        Button back = buttons.apply("‹"); back.setTextSize(28);
        TextView title = label("Настройки", 22, activity.getColor(R.color.signal_text));
        title.setTypeface(null, android.graphics.Typeface.BOLD); title.setGravity(Gravity.CENTER);
        ScreenHeader.bind(top, back, title, null);

        screen.addView(top);
        ScrollView scroll = new ScrollView(activity);
        LinearLayout content = column(); content.setPadding(0, dp(10), 0, dp(14)); scroll.addView(content);
        TextView intro = label("Звук, музыка без интернета и настройки вашего аккаунта.", 14, activity.getColor(R.color.signal_muted));
        intro.setPadding(dp(4), dp(4), dp(4), dp(4));
        intro.setLineSpacing(dp(3), 1f); content.addView(intro);

        widgets.addSection(content, "ЗВУК И КАЧЕСТВО");
        row(content, "По Wi‑Fi", SettingsPresentation.qualityName(settings.wifiQuality()), Action.WIFI_QUALITY);
        row(content, "Через мобильную сеть", SettingsPresentation.qualityName(settings.mobileQuality()), Action.MOBILE_QUALITY);
        row(content, "Скачивание", SettingsPresentation.qualityName(settings.downloadQuality()), Action.DOWNLOAD_QUALITY);
        toggle(content, "Выравнивание громкости", "Песни звучат ровнее, оригиналы не меняются", settings.loudnessNormalization(), value -> {
            settings.putBoolean("loudness_normalization", value); actions.accept(Action.NORMALIZATION_CHANGED);
        });
        widgets.addSection(content, "КЭШ И ЗАГРУЗКИ");
        toggle(content, "Автосохранение лайков", "Хранить понравившиеся без интернета", settings.autoSaveLikes(), value -> settings.putBoolean("auto_save_likes", value));
        row(content, "Когда сохранять", settings.autoSaveMode().equals("immediately") ? "Сразу после лайка" : "После прослушивания", Action.AUTO_SAVE_MODE);
        toggle(content, "Только по Wi‑Fi", "Для автоматических сохранений", settings.autoSaveWifiOnly(), value -> settings.putBoolean("auto_save_wifi_only", value));
        toggle(content, "Smart Cache", "Хранить недавно прослушанные треки", settings.smartCacheEnabled(), value -> settings.putBoolean("smart_cache_enabled", value));
        toggle(content, "Smart Cache только по Wi‑Fi", "Фоновая догрузка целого трека", settings.smartCacheWifiOnly(), value -> settings.putBoolean("smart_cache_wifi_only", value));
        row(content, "Размер Smart Cache", SettingsPresentation.sizeName(settings.cacheBytes()), Action.CACHE_SIZE);
        row(content, "Подготовить заранее", settings.smartCacheDepth() + " · предзагрузка по " + SettingsPresentation.sizeName(settings.prefetchBytes()), Action.CACHE_DEPTH);
        row(content, "Предзагрузка начала трека", SettingsPresentation.sizeName(settings.prefetchBytes()), Action.PREFETCH_SIZE);
        row(content, "Скачать «Мне нравится»", summary.likedDownloads, Action.DOWNLOAD_LIKED);
        row(content, "Загрузки и офлайн", summary.downloads, Action.DOWNLOADS);
        row(content, "Хранилище и очистка", summary.storage, Action.STORAGE);
        widgets.addSection(content, "ИНТЕРФЕЙС И ВОСПРОИЗВЕДЕНИЕ");
        row(content, "Стартовый раздел", SettingsPresentation.startTabName(settings.startTab()), Action.START_TAB);
        row(content, "«Все треки» по умолчанию", SettingsPresentation.libraryScopeName(settings.libraryScope()), Action.LIBRARY_SCOPE);
        row(content, "Таймер сна", summary.sleepTimer, Action.SLEEP_TIMER);
        widgets.addSection(content, "АККАУНТ");
        for (String key : java.util.List.of("listening", "connect", "password")) {
            ServerSettingsCatalog.Section item = ServerSettingsCatalog.find(key);
            widgets.addSetting(content, item.title, key.equals("listening") ? "Время прослушивания и любимая музыка" : key.equals("connect") ? "Слушать и управлять на своих устройствах" : "Обновить пароль текущего аккаунта",
                    () -> open(() -> serverSection.accept(item.key)));
        }
        row(content, "Устройства", "Активные входы и управление сессиями", Action.SESSIONS);
        row(content, "О приложении и диагностика", "Версия и локальные данные", Action.DIAGNOSTICS);
        row(content, "Сообщить об ошибке", "Описание и журнал плеера", Action.REPORT);
        LinearLayout admin = column(); content.addView(admin);
        TextView loading = label("Проверяем доступ к администрированию…", 12, activity.getColor(R.color.signal_muted)); admin.addView(loading);
        Button logout = menuRows.apply("Выйти из аккаунта"); logout.setTextColor(activity.getColor(R.color.signal_danger));
        logout.setOnClickListener(view -> open(() -> actions.accept(Action.LOGOUT)));
        logout.setMinimumHeight(dp(58)); logout.setSingleLine(false);
        LinearLayout.LayoutParams logoutLayout = new LinearLayout.LayoutParams(-1, -2);
        logoutLayout.setMargins(0, 0, 0, dp(8)); content.addView(logout, logoutLayout);
        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        back.setOnClickListener(view -> { if (dialog == shown) close(); });
        shown.setContentView(screen);
        shown.setOnDismissListener(ignored -> { if (dialog == shown) { dialog = null; cancelRead(); } });
        shown.show();
        if (shown.getWindow() != null) {
            shown.getWindow().setLayout(-1, -1);
            shown.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }
        insets.accept(screen);
        request = me.read(new ApiClient.Callback() {
            @Override public void success(JSONObject user) { activity.runOnUiThread(() -> {
                if (!current(shown)) return;
                admin.removeAllViews();
                if (!ServerSettingsActivity.isAdmin(user)) return;
                widgets.addSection(admin, "АДМИНИСТРИРОВАНИЕ");
                for (ServerSettingsCatalog.Section item : ServerSettingsCatalog.SECTIONS) {
                    if (!item.admin || item.key.equals("web-statistics")) continue;
                    widgets.addSetting(admin, item.title, item.web ? "Настройки сервера · WEB внутри приложения" : "Статистика и настройки сервера",
                            () -> open(() -> serverSection.accept(item.key)));
                }
            }); }
            @Override public void failure(String message) { activity.runOnUiThread(() -> {
                if (current(shown)) loading.setText("Администрирование доступно после проверки входа в сети.");
            }); }
            @Override public void failure(int code, String message) { failure(message); }
        });
    }

    private boolean current(Dialog expected) {
        return dialog == expected && expected.isShowing() && ownerCurrent.getAsBoolean()
                && !activity.isFinishing() && !activity.isDestroyed();
    }
    private void open(Runnable action) {
        if (dialog == null || !current(dialog)) return;
        close(); action.run();
    }
    private void row(LinearLayout content, String title, String subtitle, Action action) {
        widgets.addSetting(content, title, subtitle, () -> open(() -> actions.accept(action)));
    }
    private void toggle(LinearLayout content, String title, String subtitle, boolean checked, Consumer<Boolean> update) {
        widgets.addToggle(content, title, subtitle, checked, value -> {
            if (dialog != null && current(dialog)) update.accept(value);
        });
    }
    @Override public void close() {
        Dialog previous = dialog; dialog = null;
        cancelRead();
        if (previous != null) previous.dismiss();
    }
    private void cancelRead() {
        if (request != null) { request.cancel(ApiRequest.Reason.OWNER_CLOSED); request = null; }
    }
    private LinearLayout column() {
        LinearLayout view = new LinearLayout(activity); view.setOrientation(LinearLayout.VERTICAL); return view;
    }
    private TextView label(String text, int sp, int color) {
        TextView view = new TextView(activity); view.setText(text); view.setTextSize(sp);
        view.setTextColor(color); view.setGravity(Gravity.CENTER_VERTICAL); return view;
    }
    private int dp(int value) { return Math.round(value * activity.getResources().getDisplayMetrics().density); }
}
