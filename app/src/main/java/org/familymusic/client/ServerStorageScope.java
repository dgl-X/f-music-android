package org.familymusic.client;

import android.content.Context;
import android.content.SharedPreferences;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** A server owns its local media even when the selected server changes. */
final class ServerStorageScope {
    private static volatile String legacyOrigin = "";
    private static final java.util.Map<String,String> fingerprints = new java.util.LinkedHashMap<String,String>() {
        @Override protected boolean removeEldestEntry(java.util.Map.Entry<String,String> entry) { return size() > 16; }
    };
    final String origin;
    final String suffix;

    ServerStorageScope(Context context, String origin) {
        this.origin = origin;
        initialize(context, origin);
        suffix = origin.equals(legacyOrigin) ? "" : "_server_" + digest(origin);
    }

    static synchronized void initialize(Context context, String origin) {
        SharedPreferences preferences = context.getSharedPreferences("media_storage_scopes", Context.MODE_PRIVATE);
        String owner = preferences.getString("legacy_origin", "");
        if (owner.isEmpty()) {
            owner = origin;
            if (!preferences.edit().putString("legacy_origin", owner).commit())
                throw new IllegalStateException("Не удалось закрепить сервер офлайн-музыки");
        }
        legacyOrigin = owner;
    }

    static String cacheNamespace(String origin) {
        return origin.equals(legacyOrigin) ? Integer.toHexString(origin.hashCode()) : "server-" + digest(origin);
    }

    private static synchronized String digest(String value) {
        String cached = fingerprints.get(value);
        if (cached != null) return cached;
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder(64);
            for (byte part : bytes) result.append("0123456789abcdef".charAt((part & 255) >>> 4)).append("0123456789abcdef".charAt(part & 15));
            String fingerprint = result.toString();
            fingerprints.put(value, fingerprint);
            return fingerprint;
        } catch (java.security.NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
}
