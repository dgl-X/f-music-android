package org.familymusic.client;

import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** Local setting choices. The caller owns dialogs, navigation and playback services. */
final class SettingsChoices {
    interface Show {
        void show(String title, String[] names, int selected, IntConsumer selectedAction);
    }

    private final AppSettings settings;
    private final Show choices;
    private final Runnable refresh;
    private final Consumer<String> notice;

    SettingsChoices(AppSettings settings, Show choices, Runnable refresh, Consumer<String> notice) {
        this.settings = settings;
        this.choices = choices;
        this.refresh = refresh;
        this.notice = notice;
    }

    void chooseQuality(int target) {
        String[] names = {"Автоматически", "Оригинал", "Высокое · AAC 192", "Экономия · AAC 96"};
        String[] values = {"auto", "original", "high", "compact"};
        String current = target == 0 ? settings.wifiQuality() : target == 1 ? settings.mobileQuality() : settings.downloadQuality();
        choices.show("Качество аудио", names, java.util.Arrays.asList(values).indexOf(current), index -> {
            settings.putString(target == 0 ? "wifi_quality" : target == 1 ? "mobile_quality" : "download_quality", values[index]);
            refresh.run();
        });
    }

    void chooseCacheSize() {
        String[] names = {"512 МБ", "1 ГБ", "2 ГБ", "5 ГБ", "10 ГБ"};
        long mb = 1024L * 1024L;
        long[] sizes = {512 * mb, 1024 * mb, 2048 * mb, 5120 * mb, 10240 * mb};
        int selected = 0; for (int i = 0; i < sizes.length; i++) if (sizes[i] == settings.cacheBytes()) selected = i;
        choices.show("Размер Smart Cache", names, selected, i -> { settings.putLong("cache_bytes", sizes[i]); notice.accept("Новый лимит полностью применится после перезапуска приложения"); refresh.run(); });
    }

    void chooseSmartCacheDepth() {
        String[] names = {"1 следующий трек", "2 следующих трека", "3 следующих трека", "5 следующих треков"};
        int[] values = {1, 2, 3, 5}; int selected = 0;
        for (int i = 0; i < values.length; i++) if (values[i] == settings.smartCacheDepth()) selected = i;
        choices.show("Глубина Smart Cache", names, selected, i -> { settings.putInt("smart_cache_depth", values[i]); refresh.run(); });
    }

    void chooseAutoSaveMode() {
        choices.show("Когда сохранять", new String[]{"После полного прослушивания", "Сразу после нажатия сердечка"}, settings.autoSaveMode().equals("immediately") ? 1 : 0, i -> { settings.putString("auto_save_mode", i == 0 ? "after_listen" : "immediately"); refresh.run(); });
    }

    void choosePrefetchSize() {
        String[] names = {"Выключена", "1 МБ", "3 МБ", "5 МБ", "8 МБ"}; long mb = 1024L * 1024L;
        long[] sizes = {0, mb, 3 * mb, 5 * mb, 8 * mb};
        int selected = 0; for (int i = 0; i < sizes.length; i++) if (sizes[i] == settings.prefetchBytes()) selected = i;
        choices.show("Объём начала трека", names, selected, i -> { settings.putLong("prefetch_bytes", sizes[i]); refresh.run(); });
    }

    void chooseStartTab() {
        String[] names = {"Слушать", "Мне нравится", "Моя волна", "Все треки", "Офлайн", "История", "Последний раздел"};
        String[] values = {"listen", "liked", "wave", "all", "downloaded", "history", "last"};
        choices.show("Стартовый раздел", names, java.util.Arrays.asList(values).indexOf(settings.startTab()), i -> { settings.putString("start_tab", values[i]); refresh.run(); });
    }
}
