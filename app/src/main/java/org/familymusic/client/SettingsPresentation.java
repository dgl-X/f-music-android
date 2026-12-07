package org.familymusic.client;

/** Text for local settings and storage snapshots; no destructive operations or network access. */
final class SettingsPresentation {
    private SettingsPresentation() {}

    static String qualityName(String value) { return value.equals("auto") ? "авто" : value.equals("high") ? "AAC 192" : value.equals("compact") ? "AAC 96" : "оригинал"; }

    static String sizeName(long bytes) { if (bytes == 0) return "выключена"; long mb = bytes / 1024 / 1024; return mb >= 1024 ? (mb / 1024) + " ГБ" : mb + " МБ"; }

    static String startTabName(String value) {
        return switch (value) {
            case "listen" -> "Слушать";
            case "wave" -> "Моя волна";
            case "all" -> "Все треки";
            case "downloaded" -> "Офлайн";
            case "history" -> "История";
            case "last" -> "Последний";
            default -> "Мне нравится";
        };
    }


    static String humanBytes(long bytes) { if (bytes >= 1024L * 1024 * 1024) return String.format(java.util.Locale.getDefault(), "%.1f ГБ", bytes / 1073741824.0); if (bytes >= 1024L * 1024) return String.format(java.util.Locale.getDefault(), "%.1f МБ", bytes / 1048576.0); return Math.max(0, bytes / 1024) + " КБ"; }

    static String libraryScopeName(String scope){return scope.equals("local")?"Только этот сервер":scope.equals("remote")?"Только федерация":"Общая библиотека";}

    static String sleepTimerName(long deadline, long now) {
        long remaining = deadline - now;
        if (remaining <= 0) return "Выключен";
        return "Осталось около " + Math.max(1, (remaining + 59_999) / 60_000) + " мин";
    }

    static String diagnostics(String version, String origin, long cache, long saved) {
        return "Android " + version + "\nСервер: " + origin + "\nКэш: " + humanBytes(cache)
                + "\nОфлайн: " + humanBytes(saved)
                + "\n\nПароли и сессионные данные здесь не отображаются.";
    }

    static String[] storageActions(long cache, long saved, int complete, int knownSmartTracks,
            int downloadedTracks, SmartCacheStats stats) {
        int smartTracks = knownSmartTracks >= 0 ? knownSmartTracks : complete;
        return new String[]{
                "Smart Cache · " + humanBytes(cache) + " · " + smartTracks + " треков (" + complete + " версий)",
                "Эффективность · " + stats.cacheHits() + " из " + stats.meaningfulListens() + " · " + stats.hitPercent() + "%",
                "Офлайн-переходы · " + stats.offlineSkips() + " пропущено · " + stats.offlineStops() + " остановок",
                "Скачано вручную · " + downloadedTracks + " · " + humanBytes(saved)
        };
    }
}
