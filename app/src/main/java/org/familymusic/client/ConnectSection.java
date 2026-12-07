package org.familymusic.client;


import android.app.Dialog;
import android.app.AlertDialog;

import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;


import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Remote presentation/transfer state; PlaybackService retains the Connect transport and audio owner. */
@UnstableApi
final class ConnectSection extends MusicUi {
    interface Host extends SectionHost {
        long effectiveDuration();
        List<Track> tracksFrom(JSONObject json);
        void updatePlayer();
    }
    private final Host host;
    ConnectSection(android.app.Activity activity, Host host) { super(activity); this.host = host; }
    abstract class UiCallback extends SessionUiCallback {
        UiCallback() { super(ConnectSection.this.activity, ConnectSection.this.host::api, ConnectSection.this.host::uiAlive, ConnectSection.this.host::authenticationFailed, false); }
    }
    ConnectManager connectManager;

    JSONObject connectState;

    Track connectRemoteTrack;

    String connectRemoteTrackId = "";

    long connectRemoteStateReceivedAt;

    final RemoteSeekGuard remoteSeekGuard = new RemoteSeekGuard();
    private int attachmentGeneration;
    private Dialog devicesDialog;

    void attach(ConnectManager manager) {
        stopObserving();
        connectManager = manager;
        if (manager == null) return;
        final int generation = attachmentGeneration;
        manager.observe(new ConnectManager.Listener() {
            @Override public void command(String action, JSONObject payload, ConnectManager.Completion completion) {}
            @Override public void state(JSONObject value) {
                if (generation == attachmentGeneration && connectManager == manager) applyConnectState(value);
            }
            @Override public JSONObject snapshot() { return PlaybackService.connectSnapshot(); }
            @Override public void enabled(boolean value) {
                if (generation == attachmentGeneration && connectManager == manager) host.updatePlayer();
            }
        });
    }

    void stopObserving() {
        attachmentGeneration++;
        if (connectManager != null) connectManager.observe(null);
        if (devicesDialog != null) { devicesDialog.dismiss(); devicesDialog = null; }
    }

    void reset() {
        connectManager = null; connectState = null; connectRemoteTrack = null; connectRemoteTrackId = "";
        remoteSeekGuard.cancel();
    }

    boolean connectRemoteActive() {
        return connectManager != null && connectManager.enabled() && connectState != null && !connectState.optString("active_device_id").isEmpty() && !connectManager.deviceId().equals(connectState.optString("active_device_id"));
    }

    void applyConnectState(JSONObject state) {
        connectState = state;
        if(connectManager.deviceId().equals(state.optString("active_device_id"))&&!PlaybackService.queueSource().isEmpty())host.playbackSection().queueSource=PlaybackService.queueSource();
        connectRemoteStateReceivedAt = android.os.SystemClock.elapsedRealtime();
        if (!connectRemoteActive()) { remoteSeekGuard.cancel(); connectRemoteTrack = null; connectRemoteTrackId = ""; host.updatePlayer(); return; }
        String trackId = state.optString("track_id", "");
        remoteSeekGuard.observe(Math.round(Math.max(0,state.optDouble("position_seconds"))*1000),ConnectPlaybackStatus.advances(state),trackId,state.optLong("playback_epoch"),connectRemoteStateReceivedAt);
        if (trackId.isEmpty()) { connectRemoteTrack = null; connectRemoteTrackId = ""; host.updatePlayer(); return; }
        if (trackId.equals(connectRemoteTrackId)) { host.updatePlayer(); return; }
        // Keep presenting the previous remote track until the replacement has
        // been resolved. Clearing it here briefly exposed the phone's local
        // Media3 metadata in the full player during every remote transition.
        connectRemoteTrackId = trackId;
        JSONArray ids = new JSONArray(); ids.put(trackId); JSONObject body = new JSONObject(); try { body.put("ids", ids); } catch (Exception ignored) {}
        host.api().post("/tracks/resolve", body, new UiCallback() {
            @Override void ok(JSONObject json) {
                if (!connectRemoteActive() || !trackId.equals(connectState.optString("track_id"))) return;
                List<Track> tracks = host.tracksFrom(json); connectRemoteTrack = tracks.isEmpty() ? null : tracks.get(0); host.updatePlayer();
            }
            @Override void fail(String message) {
                if (trackId.equals(connectRemoteTrackId)) { connectRemoteTrack = null; host.updatePlayer(); }
            }
        });
    }

    long connectRemotePositionMs() {
        if (connectState == null) return 0;
        long now=android.os.SystemClock.elapsedRealtime(),position = Math.round(Math.max(0, connectState.optDouble("position_seconds")) * 1000);
        boolean advancing=ConnectPlaybackStatus.advances(connectState);
        if (advancing) position += Math.max(0, now - connectRemoteStateReceivedAt);
        long duration = Math.round(Math.max(0, connectState.optDouble("duration_seconds")) * 1000);
        return remoteSeekGuard.position(position,duration,advancing,connectState.optString("track_id",""),connectState.optLong("playback_epoch"),now);
    }

    JSONObject connectPlaybackState() {
        if(PlaybackService.connectManager()!=null)return PlaybackService.connectSnapshot();
        JSONObject body = new JSONObject(); JSONArray items = new JSONArray();
        try {
            if (host.playbackSection().controller != null) for (int i=0;i<host.playbackSection().controller.getMediaItemCount();i++) items.put(host.playbackSection().controller.getMediaItemAt(i).mediaId);
            MediaItem current=host.playbackSection().controller==null?null:host.playbackSection().controller.getCurrentMediaItem();
            body.put("track_id",current==null?JSONObject.NULL:current.mediaId).put("position_seconds",host.playbackSection().controller==null?0:Math.max(0,host.playbackSection().controller.getCurrentPosition())/1000.0)
                    .put("duration_seconds",host.playbackSection().controller==null||host.effectiveDuration()==androidx.media3.common.C.TIME_UNSET?0:Math.max(0,host.effectiveDuration())/1000.0)
                    .put("queue",items).put("playing",host.playbackSection().controller!=null&&host.playbackSection().controller.getPlayWhenReady()).put("shuffle",host.playbackSection().controller!=null&&host.playbackSection().controller.getShuffleModeEnabled())
                    .put("repeat_mode",host.playbackSection().controller!=null&&host.playbackSection().controller.getRepeatMode()==Player.REPEAT_MODE_ONE?"one":host.playbackSection().controller!=null&&host.playbackSection().controller.getRepeatMode()==Player.REPEAT_MODE_ALL?"all":"off")
                    .put("queue_source",host.playbackSection().queueSource);
        } catch(Exception ignored) {}
        return body;
    }

    JSONObject connectTransferState(String targetDeviceId) {
        if (ConnectTransferPolicy.useRemoteSnapshot(targetDeviceId, connectManager.deviceId(), connectRemoteActive()) && connectState != null) {
            try { return new JSONObject(connectState.toString()); } catch (Exception ignored) {}
        }
        return connectPlaybackState();
    }

    void showConnectDevices() {
        final ConnectManager manager = connectManager;
        if (manager == null || !manager.enabled()) { toast("Family Music Connect выключен"); return; }
        final int generation = attachmentGeneration;
        final UiCallback owner = new UiCallback() {
            @Override void ok(JSONObject json) {}
            @Override void fail(String message) {}
        };
        manager.devices(new UiCallback() {
            @Override void ok(JSONObject json) {
                if (connectManager != manager || generation != attachmentGeneration) return;
                connectState = json.optJSONObject("state");
                JSONArray items = json.optJSONArray("items");
                if (items == null || items.length() == 0) { toast("Устройства не найдены"); return; }
                List<String> ids = new ArrayList<>(), names = new ArrayList<>();
                for (int index = 0; index < items.length(); index++) {
                    JSONObject device = items.optJSONObject(index);
                    if (device == null) continue;
                    JSONObject caps = device.optJSONObject("capabilities");
                    if (!device.optBoolean("online") || caps != null && !caps.optBoolean("playback_ready", true)) continue;
                    if (PlaybackService.waveActive() && (caps == null || !caps.optBoolean("wave_v1"))) continue;
                    String id = device.optString("id");
                    String suffix = id.equals(manager.deviceId()) ? " · это устройство"
                            : id.equals(connectState == null ? "" : connectState.optString("active_device_id")) ? " · играет" : "";
                    ids.add(id); names.add(device.optString("name") + suffix);
                }
                if (ids.isEmpty()) { toast("Нет доступных устройств"); return; }
                if (devicesDialog != null) devicesDialog.dismiss();
                final AlertDialog shown = new AlertDialog.Builder(activity).setTitle("Слушать на…")
                        .setItems(names.toArray(new String[0]), (dialog, which) -> {
                            if (!owner.acceptsResponse() || connectManager != manager || generation != attachmentGeneration) return;
                            String target = ids.get(which);
                            if (connectState != null && target.equals(connectState.optString("active_device_id"))) return;
                            manager.transfer(target, connectTransferState(target), new UiCallback() {
                                @Override void ok(JSONObject result) { toast("Передаём воспроизведение…"); }
                                @Override void fail(String message) { toast(message); }
                            });
                        }).setNegativeButton("Отмена", null).create();
                devicesDialog = shown;
                shown.setOnDismissListener(ignored -> { if (devicesDialog == shown) devicesDialog = null; });
                shown.show();
            }
            @Override void fail(String message) { toast(message); }
        });
    }
}
