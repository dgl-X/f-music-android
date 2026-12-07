package org.familymusic.client;

import android.app.Application;
import android.content.Context;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class SettingsChoicesTest {
    private AppSettings settings;
    private SettingsChoices choices;
    private String[] names;
    private int selected, refreshes;
    private IntConsumer pick;
    private final List<String> notices = new ArrayList<>();

    @Before public void setUp() {
        Context context = RuntimeEnvironment.getApplication();
        context.getSharedPreferences("app_settings", Context.MODE_PRIVATE).edit().clear().commit();
        settings = new AppSettings(context);
        choices = new SettingsChoices(settings, (title, names, selected, callback) -> {
            this.names = names; this.selected = selected; this.pick = callback;
        }, () -> refreshes++, notices::add);
    }

    @Test public void qualityWritesOnlySelectedNetworkOrDownloadSetting() {
        choices.chooseQuality(0);
        assertEquals(1, selected);
        assertEquals(0, refreshes);
        pick.accept(2);
        assertEquals("high", settings.wifiQuality());
        assertEquals("original", settings.mobileQuality());
        choices.chooseQuality(1); pick.accept(3);
        assertEquals("compact", settings.mobileQuality());
        choices.chooseQuality(2); pick.accept(0);
        assertEquals("auto", settings.downloadQuality());
        assertEquals(3, refreshes);
    }

    @Test public void unknownQualityHasNoSelectedRow() {
        settings.putString("wifi_quality", "future");
        choices.chooseQuality(0);
        assertEquals(-1, selected);
        assertEquals("future", settings.wifiQuality());
    }

    @Test public void cacheSizeWritesBytesAndExplainsRestartRequirement() {
        choices.chooseCacheSize();
        assertEquals(1, selected);
        assertEquals(5, names.length);
        assertTrue(notices.isEmpty());
        pick.accept(4);
        assertEquals(10L * 1024 * 1024 * 1024, settings.cacheBytes());
        assertEquals(1, refreshes);
        assertTrue(notices.get(0).contains("перезапуска"));
    }

    @Test public void depthPreservesChoiceValuesAndFallbackForUnsupportedDepth() {
        settings.putInt("smart_cache_depth", 4);
        choices.chooseSmartCacheDepth();
        assertEquals(0, selected);
        pick.accept(3);
        assertEquals(5, settings.smartCacheDepth());
        assertEquals(1, refreshes);
    }

    @Test public void prefetchCanBeDisabledAndSetToEightMiB() {
        choices.choosePrefetchSize();
        assertEquals(2, selected);
        pick.accept(0);
        assertEquals(0, settings.prefetchBytes());
        choices.choosePrefetchSize();
        assertEquals(0, selected);
        pick.accept(4);
        assertEquals(8L * 1024 * 1024, settings.prefetchBytes());
    }

    @Test public void autoSaveChoiceMapsBothModes() {
        choices.chooseAutoSaveMode();
        assertEquals(0, selected);
        pick.accept(1);
        assertEquals("immediately", settings.autoSaveMode());
        choices.chooseAutoSaveMode();
        assertEquals(1, selected);
        pick.accept(0);
        assertEquals("after_listen", settings.autoSaveMode());
    }

    @Test public void startTabChoicePersistsLastTabOption() {
        choices.chooseStartTab();
        assertEquals("Мне нравится", names[selected]);
        pick.accept(java.util.Arrays.asList(names).indexOf("Последний раздел"));
        assertEquals("last", settings.startTab());
        assertEquals(1, refreshes);
        assertTrue(notices.isEmpty());
    }
    @Test public void waveCanBeSelectedAsTheStartupPage() {
        choices.chooseStartTab();
        pick.accept(java.util.Arrays.asList(names).indexOf("Моя волна"));
        assertEquals("wave", settings.startTab());
        assertEquals("Моя волна", SettingsPresentation.startTabName(settings.startTab()));
        assertEquals(1, refreshes);
    }
    @Test public void homeCanBeSelectedWithoutOverwritingTheExistingPreference() {
        assertEquals("liked", settings.startTab());
        choices.chooseStartTab();
        pick.accept(java.util.Arrays.asList(names).indexOf("Слушать"));
        assertEquals("listen", settings.startTab());
        assertEquals("Слушать", SettingsPresentation.startTabName(settings.startTab()));
    }
}
