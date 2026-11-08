package org.familymusic.client;

import android.app.Activity;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import org.json.JSONObject;

/** Shared session/lifecycle delivery rules; a section never invents its own auth policy. */
abstract class SessionUiCallback implements ApiClient.Callback {
    private final Activity activity;
    private final Supplier<ApiClient> api;
    private final BooleanSupplier alive;
    private final Runnable authenticationFailed;
    private final String requestOrigin, requestCookie;
    private final boolean sessionChangeResponse;
    private String responseCookie;

    SessionUiCallback(Activity activity, Supplier<ApiClient> api, BooleanSupplier alive,
            Runnable authenticationFailed, boolean sessionChangeResponse) {
        this.activity = activity; this.api = api; this.alive = alive;
        this.authenticationFailed = authenticationFailed; this.sessionChangeResponse = sessionChangeResponse;
        requestOrigin = api.get().origin(); requestCookie = api.get().cookie();
    }
    boolean acceptsResponse() {
        return alive.getAsBoolean() && !activity.isFinishing() && !activity.isDestroyed()
                && requestOrigin.equals(api.get().origin())
                && (responseCookie == null ? requestCookie : responseCookie).equals(api.get().cookie());
    }
    abstract void ok(JSONObject json);
    abstract void fail(String message);
    void failStatus(int status, String message) {
        if (ApiClient.isAuthenticationFailure(status) && api.get().hasSession()) authenticationFailed.run();
        else fail(message);
    }
    @Override public final void success(JSONObject json) { success(json, api.get().origin(), api.get().cookie()); }
    @Override public final void success(JSONObject json, String origin, String cookie) {
        if (!requestOrigin.equals(origin)) return;
        if (sessionChangeResponse) responseCookie = cookie;
        activity.runOnUiThread(() -> { if (acceptsResponse()) ok(json); });
    }
    @Override public final void failure(String message) { activity.runOnUiThread(() -> { if (acceptsResponse()) fail(message); }); }
    @Override public final void failure(int status, String message) { activity.runOnUiThread(() -> { if (acceptsResponse()) failStatus(status, message); }); }
}
