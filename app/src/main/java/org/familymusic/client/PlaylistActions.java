package org.familymusic.client;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import org.json.JSONObject;

/** Playlist workflows; host owns library navigation, track batches and session-bound transport. */
final class PlaylistActions implements AutoCloseable {
    interface Transport { ApiRequest request(String method, String path, JSONObject body, ApiClient.Callback callback); }
    interface Choice { void show(String title, String[] items, int selected, IntConsumer action, Runnable back); }
    interface Editor { Dialog show(String title, String initial, Consumer<String> save); }
    interface Host {
        int generation();
        String playlistId();
        void created(String id, String title);
        void renamed(String title);
        void deleted();
        void chooser();
        void reload();
        void addBatch(String playlistId, List<Track> tracks);
    }
    private final Activity activity;
    private final BooleanSupplier owner;
    private final Transport transport;
    private final Choice choice;
    private final Editor editor;
    private final Host host;
    private final Consumer<String> notice;
    private final ReadScope reads;
    private final Set<Dialog> dialogs = new HashSet<>();
    private boolean closed;

    PlaylistActions(Activity activity, BooleanSupplier owner, Transport transport, Choice choice,
            Editor editor, Host host, Consumer<String> notice) {
        this.activity = activity; this.owner = owner; this.transport = transport;
        this.choice = choice; this.editor = editor; this.host = host; this.notice = notice;
        reads = new ReadScope((path, callback) -> transport.request("GET", path, null, callback),
                activity::runOnUiThread, this::active, ignored -> {});
    }

    boolean active() { return !closed && owner.getAsBoolean() && !activity.isFinishing() && !activity.isDestroyed(); }

    void create() {
        if (!active()) return;
        final int generation = host.generation();
        track(editor.show("Новый плейлист", "", value -> {
            if (!active() || value.isEmpty()) return;
            transport.request("POST", "/playlists", body(value), result(json -> {
                if (generation != host.generation()) { notice.accept("Плейлист создан"); return; }
                host.created(json.optString("id"), json.optString("title", value));
                notice.accept("Плейлист создан. Удерживайте трек для добавления");
            }));
        }));
    }

    void manage(String id, String title) {
        if (!active()) return;
        choice.show(title, new String[]{"Переименовать", "Удалить плейлист"}, -1, index -> {
            if (!active()) return;
            if (index == 0) rename(id, title); else confirmDelete(id, title);
        }, () -> { if (active()) host.chooser(); });
    }

    void rename(String id, String title) {
        if (!active()) return;
        final int generation = host.generation();
        track(editor.show("Переименовать", title, value -> {
            if (!active() || value.isEmpty()) return;
            transport.request("PATCH", "/playlists/" + id, body(value), result(json -> {
                if (id.equals(host.playlistId()) && generation == host.generation()) {
                    host.renamed(value); host.chooser();
                } else notice.accept("Плейлист переименован");
            }));
        }));
    }

    void confirmDelete(String id, String title) {
        if (!active()) return;
        final int generation = host.generation();
        AlertDialog dialog = new AlertDialog.Builder(activity).setTitle("Удалить плейлист?")
                .setMessage(title + "\nМузыкальные файлы останутся в общей библиотеке.")
                .setNegativeButton("Отмена", (ignored, which) -> { if (active()) host.chooser(); })
                .setPositiveButton("Удалить", (ignored, which) -> {
                    if (!active()) return;
                    transport.request("DELETE", "/playlists/" + id, null, result(json -> {
                        if (!id.equals(host.playlistId()) || generation != host.generation()) {
                            notice.accept("Плейлист удалён"); return;
                        }
                        host.deleted(); host.chooser();
                    }));
                }).create();
        track(dialog); dialog.show();
    }

    void chooseForTrack(Track track, String sourceId, String sourceTitle) {
        if (!active()) return;
        reads.get("/playlists", result(json -> {
            TrackPlaylistChoices options = new TrackPlaylistChoices(track, sourceId, sourceTitle, json.optJSONArray("items"));
            if (options.isEmpty()) { notice.accept("Сначала создайте плейлист"); return; }
            choice.show("Плейлисты · " + track.title, options.labels(), -1, index -> {
                if (!active()) return;
                TrackPlaylistChoices.Choice selected = options.get(index);
                boolean remove = selected.operation == TrackPlaylistChoices.Operation.REMOVE;
                transport.request(remove ? "DELETE" : "POST", selected.path, remove ? null : selected.body(), result(response -> {
                    if (remove) host.reload(); else notice.accept("Добавлено в плейлист");
                }));
            }, () -> {});
        }));
    }

    void chooseForBatch(List<Track> tracks) {
        if (!active()) return;
        if (tracks.isEmpty()) { notice.accept("Выберите треки"); return; }
        final List<Track> selected = new ArrayList<>(tracks);
        reads.get("/playlists", result(json -> {
            PlaylistTargets targets = new PlaylistTargets(json.optJSONArray("items"));
            if (targets.isEmpty()) { notice.accept("Сначала создайте плейлист"); return; }
            choice.show("Добавить " + selected.size() + " треков", targets.labels(), -1, index -> {
                if (active()) host.addBatch(targets.get(index).id, selected);
            }, () -> {});
        }));
    }

    private JSONObject body(String title) {
        JSONObject body = new JSONObject();
        try { body.put("title", title).put("description", ""); }
        catch (org.json.JSONException impossible) { throw new IllegalStateException(impossible); }
        return body;
    }
    private ApiClient.Callback result(Consumer<JSONObject> success) {
        return new ApiClient.Callback() {
            @Override public void success(JSONObject json) { activity.runOnUiThread(() -> { if (active()) success.accept(json); }); }
            @Override public void failure(String message) { activity.runOnUiThread(() -> { if (active()) notice.accept(message); }); }
        };
    }
    private void track(Dialog dialog) {
        // The editor owns its dismiss listener; discarded closed windows are pruned here.
        dialogs.removeIf(previous -> !previous.isShowing()); dialogs.add(dialog);
    }
    @Override public void close() {
        closed = true; reads.close();
        for (Dialog dialog : new ArrayList<>(dialogs)) dialog.dismiss(); dialogs.clear();
    }
}
