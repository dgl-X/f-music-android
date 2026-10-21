package org.familymusic.client;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntFunction;
import java.util.function.Predicate;
import org.json.JSONArray;
import org.json.JSONObject;

/** UI-thread state machine for one list, never a playback queue. No automatic retries. */
final class ListController implements AutoCloseable {
    static final class Source {
        final String key;
        final IntFunction<String> path;
        final boolean paged;
        final Predicate<JSONObject> filter;
        Source(String key, IntFunction<String> path, boolean paged, Predicate<JSONObject> filter) {
            this.key = key; this.path = path; this.paged = paged; this.filter = filter;
        }
        Source(String key, IntFunction<String> path) { this(key, path, true, item -> true); }
    }
    interface Listener {
        void loading(boolean first, boolean retained);
        void loaded(List<JSONObject> items, boolean first, int offset, int total, boolean hasMore);
        void failed(int status, String message, boolean retained);
    }
    private final ReadScope scope;
    private final Listener listener;
    private final Set<String> seen = new HashSet<>();
    private Source source;
    private String visibleSource = "";
    private int offset, total;
    private boolean loading, hasMore, failed, delivered, retained, closed;
    ListController(ReadScope scope, Listener listener) { this.scope = scope; this.listener = listener; }

    void load(Source source) {
        if (closed) return;
        invalidate(); this.source = source;
        retained = delivered && source.key.equals(visibleSource);
        if (!retained) { visibleSource = ""; delivered = false; }
        offset = 0; total = 0; hasMore = true; seen.clear(); next();
    }
    void invalidate() { scope.invalidate(); loading = false; failed = false; hasMore = false; }
    void next() {
        if (closed || source == null || loading || failed || !hasMore) return;
        final Source requestedSource = source;
        final int requestedOffset = offset;
        final boolean first = requestedOffset == 0;
        loading = true; listener.loading(first, first ? retained : delivered);
        boolean sent = scope.get(requestedSource.path.apply(requestedOffset), new ApiClient.Callback() {
            public void success(JSONObject json) {
                loading = false; failed = false;
                JSONArray raw = json.optJSONArray("items");
                int count = raw == null ? 0 : raw.length();
                List<JSONObject> items = new ArrayList<>();
                for (int i = 0; i < count; i++) {
                    JSONObject item = raw.optJSONObject(i);
                    if (item == null || !requestedSource.filter.test(item)) continue;
                    String id = item.optString("id", "");
                    if (!id.isEmpty() && !seen.add(id)) continue;
                    items.add(item);
                }
                offset = requestedOffset + count;
                total = Math.max(offset, json.optInt("total", offset));
                hasMore = requestedSource.paged && count > 0 && json.optBoolean("has_more", offset < total);
                visibleSource = requestedSource.key; delivered = true; retained = true;
                listener.loaded(items, first, offset, total, hasMore);
            }
            public void failure(String message) { failure(0, message); }
            public void failure(int status, String message) {
                loading = false; failed = true;
                listener.failed(status, message, first ? retained : delivered);
            }
        });
        if (!sent) loading = false;
    }
    void retry() { if (!closed && failed) { failed = false; next(); } }
    boolean loading() { return loading; }
    boolean hasMore() { return hasMore && !failed; }
    public void close() { if (!closed) { closed = true; scope.close(); } }
}
