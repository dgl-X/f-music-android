package org.familymusic.client;

import android.app.Application;
import java.util.Locale;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class SettingsPresentationTest {
    @Test public void byteFormattingKeepsDisabledAndUnitBoundaries() {
        assertEquals("выключена", SettingsPresentation.sizeName(0));
        assertEquals("512 МБ", SettingsPresentation.sizeName(512L * 1024 * 1024));
        assertEquals("1 ГБ", SettingsPresentation.sizeName(1024L * 1024 * 1024));
        assertEquals("0 КБ", SettingsPresentation.humanBytes(-1));
        assertEquals("1 КБ", SettingsPresentation.humanBytes(1024));
        assertEquals(String.format(Locale.getDefault(), "%.1f МБ", 1.5),
                SettingsPresentation.humanBytes(1536L * 1024));
    }

    @Test public void settingLabelsKeepExistingFallbacks() {
        assertEquals("авто", SettingsPresentation.qualityName("auto"));
        assertEquals("AAC 192", SettingsPresentation.qualityName("high"));
        assertEquals("AAC 96", SettingsPresentation.qualityName("compact"));
        assertEquals("оригинал", SettingsPresentation.qualityName("future"));
        assertEquals("Последний", SettingsPresentation.startTabName("last"));
        assertEquals("Мне нравится", SettingsPresentation.startTabName("future"));
        assertEquals("Только федерация", SettingsPresentation.libraryScopeName("remote"));
        assertEquals("Общая библиотека", SettingsPresentation.libraryScopeName("future"));
    }

    @Test public void sleepTimerRoundsUpAndHandlesExpiration() {
        assertEquals("Выключен", SettingsPresentation.sleepTimerName(1000, 1000));
        assertEquals("Выключен", SettingsPresentation.sleepTimerName(999, 1000));
        assertEquals("Осталось около 1 мин", SettingsPresentation.sleepTimerName(1001, 1000));
        assertEquals("Осталось около 1 мин", SettingsPresentation.sleepTimerName(61000, 1000));
        assertEquals("Осталось около 2 мин", SettingsPresentation.sleepTimerName(61001, 1000));
    }

    @Test public void storageSummaryUsesCatalogCountAndFallsBackToCompleteVersions() {
        SmartCacheStats stats = new SmartCacheStats(RuntimeEnvironment.getApplication());
        String[] known = SettingsPresentation.storageActions(1024, 2048, 5, 3, 2, stats);
        assertEquals(4, known.length);
        assertTrue(known[0].contains("3 треков (5 версий)"));
        assertEquals("Скачано вручную · 2 · 2 КБ", known[3]);
        String[] unknown = SettingsPresentation.storageActions(1024, 2048, 5, -1, 2, stats);
        assertTrue(unknown[0].contains("5 треков (5 версий)"));
    }

    @Test public void diagnosticsIncludesOnlySuppliedVersionOriginAndStorageSummary() {
        assertEquals("Android fixture\nСервер: https://music.example.com\nКэш: 1 КБ\nОфлайн: 2 КБ"
                + "\n\nПароли и сессионные данные здесь не отображаются.",
                SettingsPresentation.diagnostics("fixture", "https://music.example.com", 1024, 2048));
    }
}
