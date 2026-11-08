package org.familymusic.client;

import android.content.Context;
import android.content.SharedPreferences;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Connect identity and command acknowledgements belong to one server login. */
final class ConnectSessionScope {
    private final String origin, cookie, namespace;

    ConnectSessionScope(ConnectApi api) {
        origin = api.origin();
        cookie = api.cookie();
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest((origin + "\n" + cookie).getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(64);
            for (byte value : digest) hex.append(String.format(java.util.Locale.ROOT, "%02x", value & 255));
            namespace = "connect_session_" + hex;
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    boolean matches(ConnectApi api) {
        return !cookie.isEmpty() && origin.equals(api.origin()) && cookie.equals(api.cookie());
    }

    SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(namespace, Context.MODE_PRIVATE);
    }
}
