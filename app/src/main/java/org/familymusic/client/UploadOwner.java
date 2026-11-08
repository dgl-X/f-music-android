package org.familymusic.client;

import android.content.Context;
import android.content.SharedPreferences;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

final class UploadOwner {
    final String origin, cookie, fingerprint;
    UploadOwner(String origin, String cookie) {
        this.origin = origin; this.cookie = cookie;
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest((origin + "\n" + cookie).getBytes(StandardCharsets.UTF_8));
            StringBuilder value = new StringBuilder(64);
            for (byte part : bytes) value.append("0123456789abcdef".charAt((part & 255) >>> 4)).append("0123456789abcdef".charAt(part & 15));
            fingerprint = value.toString();
        } catch (java.security.NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
    static UploadOwner capture(Context context) {
        return new UploadOwner(ApiClient.ORIGIN, context.getSharedPreferences("session", Context.MODE_PRIVATE).getString("cookie", ""));
    }
    boolean matches(UploadOwner current) {
        return !cookie.isEmpty() && origin.equals(current.origin) && cookie.equals(current.cookie);
    }
    SharedPreferences state(Context context) {
        return context.getSharedPreferences("active_upload_v2_" + fingerprint, Context.MODE_PRIVATE);
    }
}
