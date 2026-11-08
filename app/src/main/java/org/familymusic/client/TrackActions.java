package org.familymusic.client;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.net.Uri;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import org.json.JSONObject;

/** Track mutations and their UI; playback/queue and store ownership stay with the host. */
final class TrackActions implements AutoCloseable {
    interface Transport {
        void request(String method, String path, JSONObject body, ApiClient.Callback callback);
        void cover(String path, byte[] bytes, String mime, ApiClient.Callback callback);
    }
    interface Host {
        boolean hasCover(Track track);
        boolean offline(Track track);
        boolean canDownload(Track track);
        void download(Track track, boolean notify);
        void removeOffline(Track track);
        void offlineRemoved(Track track);
        void clearSelection();
        void reload();
        void tagsSaved(Track track, TrackTagChanges changes);
        void coverSaved(Track track, String url, byte[] bytes);
        void likeSaved(Track track, boolean liked);
        void likeFollowup(Track track, boolean liked);
        void likeFailed();
    }
    private final Activity activity;
    private final EditorViews editors;
    private final PlaylistActions.Choice choices;
    private final Consumer<View> insets;
    private final BooleanSupplier owner;
    private final Transport transport;
    private final Host host;
    private final Consumer<String> notice;
    private final Runnable pickCover;
    private final Set<Dialog> dialogs = new HashSet<>();
    private Track pendingCoverTrack;
    private BooleanSupplier pendingCoverOwner;
    private boolean closed;

    TrackActions(Activity activity, EditorViews editors, PlaylistActions.Choice choices, Consumer<View> insets,
            BooleanSupplier owner, Transport transport, Host host, Consumer<String> notice, Runnable pickCover) {
        this.activity = activity; this.editors = editors; this.choices = choices; this.insets = insets;
        this.owner = owner; this.transport = transport; this.host = host; this.notice = notice; this.pickCover = pickCover;
    }

    boolean active() { return !closed && owner.getAsBoolean() && !activity.isFinishing() && !activity.isDestroyed(); }

    void menu(Track track, Runnable playNext, Runnable playlist) {
        if (!active()) return;
        List<TrackActionMenu.Action> items = TrackActionMenu.track(track.remote);
        choices.show(track.title, TrackActionMenu.labels(items), -1, index -> {
            if (!active()) return;
            switch (items.get(index)) {
                case PLAY_NEXT -> playNext.run();
                case PLAYLIST -> playlist.run();
                case EDIT_TAGS -> tags(track);
                case COVER -> cover(track);
                case DELETE_TRACK -> confirmDelete(track);
                default -> throw new IllegalStateException("Unexpected track action");
            }
        }, () -> {});
    }

    void like(Track track, boolean liked, Runnable completed) {
        if (!active()) return;
        String path = track.remote ? "/federation/like?ref=" + Uri.encode(track.remoteRef) : "/tracks/" + track.id + "/like";
        transport.request(liked ? "PUT" : "DELETE", path, liked ? new JSONObject() : null,
                reply(json -> { track.liked = liked; host.likeSaved(track, liked); completed.run(); host.likeFollowup(track, liked); },
                        () -> { host.likeFailed(); completed.run(); }));
    }

    void tags(Track track) {
        if (!active()) return;
        Dialog dialog = new Dialog(activity); dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        EditorViews.Tags page = editors.tags(track);
        page.close.setOnClickListener(view -> dialog.dismiss());
        page.save.setOnClickListener(view -> {
            if (!active() || !dialog.isShowing() || !page.save.isEnabled()) return;
            final TrackTagChanges changes;
            try {
                changes = new TrackTagChanges(page.title.getText().toString(), page.artist.getText().toString(),
                        page.album.getText().toString(), page.genre.getText().toString(), page.year.getText().toString());
            } catch (IllegalArgumentException invalid) { notice.accept(invalid.getMessage()); return; }
            page.save.setEnabled(false);
            transport.request("PATCH", "/tracks/" + track.id, changes.body(), reply(json -> {
                changes.applyTo(track); host.tagsSaved(track, changes); notice.accept("Метаданные сохранены"); dialog.dismiss();
            }, () -> { if (dialog.isShowing()) page.save.setEnabled(true); }));
        });
        dialog.setContentView(page.screen); track(dialog); dialog.show();
        if (dialog.getWindow() != null) { dialog.getWindow().setLayout(-1, -1); dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent); }
        insets.accept(page.screen);
    }

    void cover(Track track) {
        if (!active()) return;
        List<TrackActionMenu.Action> items = TrackActionMenu.cover(!track.coverUrl.isEmpty() || host.hasCover(track));
        choices.show("Обложка · " + track.title, TrackActionMenu.labels(items), -1, index -> {
            if (!active()) return;
            if (items.get(index) == TrackActionMenu.Action.PICK_COVER) {
                pendingCoverTrack = track; pendingCoverOwner = this::active; pickCover.run();
            } else if (items.get(index) == TrackActionMenu.Action.REMOVE_COVER) {
                transport.request("DELETE", "/tracks/" + track.id + "/cover", null, reply(json -> {
                    host.coverSaved(track, "", null); notice.accept("Обложка удалена");
                }, () -> {}));
            }
        }, () -> {});
    }

    void coverPicked(Uri uri) {
        Track track = pendingCoverTrack; BooleanSupplier expected = pendingCoverOwner;
        pendingCoverTrack = null; pendingCoverOwner = null;
        if (uri == null || track == null || expected == null || !expected.getAsBoolean() || !active()) return;
        new Thread(() -> {
            try {
                final byte[] bytes;
                try (InputStream input = activity.getContentResolver().openInputStream(uri)) { bytes = CoverImageData.read(input); }
                String type = activity.getContentResolver().getType(uri);
                final String mime = type == null ? "image/jpeg" : type;
                activity.runOnUiThread(() -> sendCover(expected, track, bytes, mime));
            } catch (Exception error) {
                activity.runOnUiThread(() -> { if (active() && expected.getAsBoolean()) notice.accept(error.getMessage() == null ? "Ошибка изображения" : error.getMessage()); });
            }
        }).start();
    }

    void sendCover(BooleanSupplier expected, Track track, byte[] bytes, String mime) {
        if (!active() || !expected.getAsBoolean()) return;
        transport.cover("/tracks/" + track.id + "/cover", bytes, mime, reply(json -> {
            host.coverSaved(track, json.optString("cover_url", "/api/v1/tracks/" + track.id + "/cover?v=" + System.currentTimeMillis()), bytes);
            notice.accept("Обложка сохранена");
        }, () -> {}));
    }

    void toggleOffline(Track track) {
        if (!active()) return;
        if (!host.offline(track)) { host.download(track, true); return; }
        AlertDialog dialog = new AlertDialog.Builder(activity).setTitle("Удалить скачанный трек?")
                .setMessage(track.artist + " — " + track.title).setNegativeButton("Отмена", null)
                .setPositiveButton("Удалить", (ignored, which) -> {
                    if (!active()) return;
                    host.removeOffline(track); host.offlineRemoved(track); notice.accept("Удалено с устройства");
                }).create();
        track(dialog); dialog.show();
    }

    void downloadBatch(List<Track> tracks) {
        if (!active()) return;
        if (tracks.isEmpty()) { notice.accept("Выберите треки"); return; }
        int queued = 0;
        for (Track track : tracks) if (host.canDownload(track)) { host.download(track, false); queued++; }
        host.clearSelection(); notice.accept(queued == 0 ? "Все выбранные треки уже скачаны" : "Начато скачивание: " + queued);
    }

    TrackBatchActions batches() {
        return new TrackBatchActions(new TrackBatchActions.Transport() {
            public void post(String path, JSONObject body, ApiClient.Callback callback) {
                if (active()) transport.request("POST", path, body, guarded(callback));
            }
            public void delete(String path, ApiClient.Callback callback) {
                if (active()) transport.request("DELETE", path, null, guarded(callback));
            }
        });
    }
    private ApiClient.Callback guarded(ApiClient.Callback callback) {
        return new ApiClient.Callback() {
            public void success(JSONObject json) { activity.runOnUiThread(() -> { if (active()) callback.success(json); }); }
            public void failure(String message) { activity.runOnUiThread(() -> { if (active()) callback.failure(message); }); }
        };
    }
    void addBatch(String playlistId, List<Track> tracks) {
        if (!active()) return;
        host.clearSelection(); batches().addToPlaylist(playlistId, tracks, (ok, failed) ->
                notice.accept(failed == 0 ? "Треки добавлены в плейлист" : "Добавлено: " + ok + ", ошибок: " + failed));
    }
    void confirmDeleteBatch(List<Track> tracks) {
        if (!active()) return;
        List<Track> local = new ArrayList<>(); for (Track track : tracks) if (!track.remote) local.add(track);
        if (local.isEmpty()) { notice.accept("Удалять можно только локальные треки"); return; }
        AlertDialog dialog = new AlertDialog.Builder(activity).setTitle("Удалить " + local.size() + " треков?")
                .setMessage("Файлы, лайки и упоминания в плейлистах будут удалены для всех.").setNegativeButton("Отмена", null)
                .setPositiveButton("Удалить", (ignored, which) -> { if (active()) deleteBatch(local); }).create();
        track(dialog); dialog.show();
    }
    private void deleteBatch(List<Track> tracks) {
        host.clearSelection(); batches().delete(tracks, host::removeOffline, (ok, failed) -> {
            host.reload(); notice.accept(failed == 0 ? "Треки удалены" : "Удалено: " + ok + ", ошибок: " + failed);
        });
    }
    void confirmDelete(Track track) {
        if (!active()) return;
        AlertDialog dialog = new AlertDialog.Builder(activity).setTitle("Удалить трек из библиотеки?")
                .setMessage(track.artist + " — " + track.title + "\n\nФайл, лайки и упоминания в плейлистах будут удалены для всех.")
                .setNegativeButton("Отмена", null).setPositiveButton("Удалить", (ignored, which) -> {
                    if (!active()) return;
                    transport.request("DELETE", "/tracks/" + track.id, null, reply(json -> {
                        host.removeOffline(track); host.reload(); notice.accept("Трек удалён");
                    }, () -> {}));
                }).create();
        track(dialog); dialog.show();
    }
    private ApiClient.Callback reply(Consumer<JSONObject> success, Runnable failure) {
        return new ApiClient.Callback() {
            public void success(JSONObject json) { activity.runOnUiThread(() -> { if (active()) success.accept(json); }); }
            public void failure(String message) { activity.runOnUiThread(() -> { if (active()) { notice.accept(message); failure.run(); } }); }
        };
    }
    private void track(Dialog dialog) { dialogs.removeIf(previous -> !previous.isShowing()); dialogs.add(dialog); }
    public void close() {
        closed = true; pendingCoverTrack = null; pendingCoverOwner = null;
        for (Dialog dialog : new ArrayList<>(dialogs)) dialog.dismiss(); dialogs.clear();
    }
}
