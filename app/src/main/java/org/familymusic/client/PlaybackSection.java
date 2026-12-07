package org.familymusic.client;

import static org.familymusic.client.MusicText.formatTime;

import android.app.Dialog;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ImageView;
import android.widget.ImageButton;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.session.MediaController;
import androidx.media3.session.SessionToken;

import com.google.common.util.concurrent.ListenableFuture;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** The single UI-side MediaController, local queue preparation, player windows and save/restore. */
@UnstableApi
final class PlaybackSection extends MusicUi {
    interface Host extends SectionHost {
        SessionUiCallback actionOwner();
        void applyConnectState(JSONObject state);
        JSONObject connectPlaybackState();
        boolean connectRemoteActive();
        long connectRemotePositionMs();
        String currentQueueSource();
        boolean isWifi();
        String libraryQuery(String sort, boolean queue, int offset, int limit, String seed);
        void recordHistory(String trackId);
        void saveListenedLikedTrack(String mediaId);
        void setTrackLiked(Track track, boolean liked, int adapterPosition);
        void setTrackLiked(Track track, boolean liked, int adapterPosition, Runnable completed);
        void showConnectDevices();
    }
    private final Host host;
    PlaybackSection(android.app.Activity activity, Host host) { super(activity); this.host = host; }
    abstract class UiCallback extends SessionUiCallback {
        UiCallback() { super(PlaybackSection.this.activity, PlaybackSection.this.host::api, PlaybackSection.this.host::uiAlive, PlaybackSection.this.host::authenticationFailed, false); }
    }
    boolean handlingConnectCommand;

    boolean connectPreparing;

    TextView nowPlaying;

    TextView nowPlayingArtist;

    ImageButton playPause;

    ProgressBar miniProgress;

    ImageView nowCover;

    Dialog playerDialog;

    Dialog queueDialog;

    ImageView fullCover;

    TextView fullTitle;

    TextView fullArtist;

    TextView fullQuality;

    TextView fullTime;

    ImageButton fullPlayPause;

    ImageButton fullShuffle;

    ImageButton fullRepeat;

    ImageButton fullLike;
    ImageButton fullDislike;

    SeekBar fullSeek;

    final PlayerSeekGuard fullSeekGuard = new PlayerSeekGuard();

    String queueSource = "Очередь";

    int queueBuildGeneration;

    final TrackPreparation queueTrackPreparation = new TrackPreparation(this::runOnUiThread);

    final Handler progressHandler = new Handler(Looper.getMainLooper());

    final Handler stateHandler = new Handler(Looper.getMainLooper());

    boolean stateRestored;

    final Runnable periodicStateSave = new Runnable() {
        @Override public void run() { savePlaybackState(); stateHandler.postDelayed(this, 10000); }
    };

    final Runnable progressUpdate = new Runnable() {
        @Override public void run() {
            if (miniProgress == null) return;
            updateMiniProgress();
            if (playerDialog != null && playerDialog.isShowing() && controller != null && fullSeek != null) {
                long rawDuration = effectiveDuration();
                long duration = rawDuration == androidx.media3.common.C.TIME_UNSET ? 0 : Math.max(0, rawDuration);
                if (duration <= 0) {
                    Track track = currentTrack();
                    if (track != null && track.durationSeconds > 0) duration = Math.round(track.durationSeconds * 1000);
                }
                boolean remote = host.connectRemoteActive();
                long position = remote ? host.connectRemotePositionMs() : Math.max(0, controller.getCurrentPosition());
                long buffered = remote ? position : Math.max(position, controller.getBufferedPosition());
                if (duration > 0) buffered = Math.min(duration, buffered);
                fullSeek.setSecondaryProgress((int) Math.min(Integer.MAX_VALUE, buffered));
                if (fullSeekGuard.allowsPeriodicUpdate()) {
                    fullSeek.setMax((int) Math.min(Integer.MAX_VALUE, duration));
                    fullSeek.setProgress((int) Math.min(Integer.MAX_VALUE, position));
                    fullSeek.setEnabled(duration > 0);
                    fullTime.setText(formatTime(position) + "   ·   " + (duration > 0 ? formatTime(duration) : "—:—"));
                }
            }
            progressHandler.postDelayed(this, 500);
        }
    };

    ListenableFuture<MediaController> controllerFuture;

    MediaController controller;

    String controllerOrigin = "", controllerCookie = "";

    int controllerConnectGeneration;

    final Map<String, Track> playbackTracks = new HashMap<>();

    String lastPlayingId = "";

    final Runnable stateSaveOnce = this::savePlaybackState;

    View playerBar() {
        MiniPlayerViews.Page page = new MiniPlayerViews(activity, this::iconButton).create(() -> {
            if (host.connectRemoteActive()) host.connectSection().connectManager.command("previous", new JSONObject());
            else if (controller != null) seekPrevious();
        }, this::togglePlayback, this::skipToNext, this::openFullPlayer);
        nowCover = page.cover;
        nowPlaying = page.title;
        nowPlayingArtist = page.artist;
        playPause = page.playPause;
        miniProgress = page.progress;
        progressHandler.removeCallbacks(progressUpdate);
        progressHandler.post(progressUpdate);
        return page.root;
    }

    private void updateMiniProgress() {
        if (miniProgress == null) return;
        long duration = effectiveDuration();
        long position = host.connectRemoteActive() ? host.connectRemotePositionMs() : controller == null ? 0 : Math.max(0, controller.getCurrentPosition());
        int progress = duration > 0 ? (int) Math.min(1000, Math.max(0, position * 1000 / duration)) : 0;
        miniProgress.setProgress(progress);
    }

    private void stopWaveForSelection() {
        if (!PlaybackService.waveActive()) return;
        MediaItem current = controller == null ? null : controller.getCurrentMediaItem();
        if (current != null && PlaybackService.waveTrack(current.mediaId) != null) stateRestored = false;
        PlaybackService.stopWave();
    }

    WaveViews wavePage() {
        WaveViews views = new WaveViews(activity, (path, image) -> host.images().load(path, image));
        return views;
    }

    private void startWave(WaveViews views) {
        WavePlayback target = PlaybackService.wave();
        final MediaController expected = controller;
        final int generation = queueBuildGeneration;
        if (target == null || controller == null) { toast("Плеер ещё подключается"); return; }
        if (target.busy()) return;
        if (host.connectRemoteActive()) { toast("Сначала передай воспроизведение на этот телефон"); return; }
        if (PlaybackService.wave() != target || controller != expected || generation != queueBuildGeneration) return;
        queueBuildGeneration++; queueTrackPreparation.cancel(); target.start();
    }

    View createWavePage(WaveViews views) {
        return views.createEmbedded(PlaybackService::wave, () -> startWave(views), this::openFullPlayer, this::togglePlayback);
    }

    void playWaveFromHome() {
        WavePlayback wave = PlaybackService.wave();
        if (wave != null && wave.active() && wave.currentTrack() != null) {
            if (!wave.playWhenReady()) togglePlayback();
        } else startWave(null);
    }

    void showWave() {
        WaveViews views = wavePage();
        Dialog dialog = views.create(PlaybackService::wave, () -> startWave(views), this::openFullPlayer, this::togglePlayback,
                () -> host.unregisterReadDialog(views.dialog()));
        host.registerReadDialog(dialog); views.show();
    }

    void playCurrentCollection(boolean shuffle) {
        if (controller == null) { toast("Плеер ещё подключается"); return; }
        host.api().get(host.libraryQuery("newest", true, 0, 10000, ""), new UiCallback() {
            @Override void ok(JSONObject json) {
                List<Track> tracks = tracksFrom(json);
                if (tracks.isEmpty()) { toast("В коллекции пока нет треков"); return; }
                startQueue(tracks, 0, tracks.get(0), true, "Мне нравится", shuffle);
            }
            @Override void fail(String message) { toast(message); }
        });
    }

    void play(Track selected, int position) {
        if (!selected.streamAvailable) { toast("Сервер с этой песней временно недоступен"); return; }
        stopWaveForSelection();
        final String sourceName = host.currentQueueSource();
        if (host.connectRemoteActive()) {
            JSONArray remoteQueue = host.connectSection().connectState.optJSONArray("queue"); boolean found = false;
            if (remoteQueue != null) for (int index = 0; index < remoteQueue.length(); index++) if (selected.id.equals(remoteQueue.optString(index))) { found = true; break; }
            if (found && sourceName.equals(host.connectSection().connectState.optString("queue_source"))) {
                queueBuildGeneration++;
                queueTrackPreparation.cancel();
                try {
                    JSONObject snapshot = new JSONObject(host.connectSection().connectState.toString());
                    snapshot.put("track_id", selected.id).put("position_seconds", 0).put("duration_seconds", selected.durationSeconds)
                            .put("playing", true).put("queue_source", sourceName);
                    host.connectSection().connectManager.transfer(host.connectSection().connectState.optString("active_device_id"), snapshot, new UiCallback() {
                        @Override void ok(JSONObject json) { /* Playback remains on the selected Connect device; SSE updates the UI. */ }
                        @Override void fail(String message) { toast(message); }
                    });
                } catch (Exception error) { toast("Не удалось подготовить очередь"); }
                return;
            }
            rebuildCurrentQueue(selected, sourceName);
            return;
        }
        if (controller == null) { toast("Плеер ещё подключается"); return; }
        if (playFromCurrentQueue(selected, sourceName)) return;
        rebuildCurrentQueue(selected, sourceName);
    }

    boolean playFromCurrentQueue(Track selected, String sourceName) {
        if (controller == null) return false;
        List<String> queueIds = new ArrayList<>();
        for (int index = 0; index < controller.getMediaItemCount(); index++) queueIds.add(controller.getMediaItemAt(index).mediaId);
        if (PlaybackQueuePolicy.selectionAction(queueIds, selected.id, queueSource, sourceName) == PlaybackQueuePolicy.SelectionAction.REBUILD) return false;
        for (int index = 0; index < controller.getMediaItemCount(); index++) {
            if (!selected.id.equals(controller.getMediaItemAt(index).mediaId)) continue;
            queueBuildGeneration++;
            queueTrackPreparation.cancel();
            queueSource = sourceName;
            playbackTracks.put(selected.id, selected);
            lastPlayingId = selected.id;
            controller.seekToDefaultPosition(index);
            controller.play();
            host.recordHistory(selected.id);
            savePlaybackState();
            updatePlayer();
            return true;
        }
        return false;
    }

    void rebuildCurrentQueue(Track selected, String sourceName) {
        boolean keepShuffle = host.connectRemoteActive()
                ? host.connectSection().connectState.optBoolean("shuffle")
                : controller != null && controller.getShuffleModeEnabled();
        if (host.librarySection().downloadedOnly || host.librarySection().historyMode) {
            startQueue(new ArrayList<>(host.librarySection().adapter.tracks()), 0, selected, true, sourceName, keepShuffle);
            return;
        }
        final int generation = ++queueBuildGeneration;
        queueTrackPreparation.cancel();
        toast("Обновляем очередь…");
        QueuePreparationGuard guard = new QueuePreparationGuard(controller, host.api().origin(), host.api().cookie(), generation,
                host.connectRemoteActive() ? host.connectSection().connectState.optString("active_device_id") : "",
                host.connectRemoteActive() ? host.connectSection().connectState.optLong("playback_epoch") : 0);
        host.api().get(host.libraryQuery("newest", true, 0, 10000, ""), new UiCallback() {
            @Override void ok(JSONObject json) {
                if (!acceptsQueuePreparation(guard)) return;
                prepareQueueTracks(json, guard,
                        tracks -> startQueue(tracks, 0, selected, true, sourceName, keepShuffle),
                        message -> toast("Не удалось обновить очередь: " + message));
            }
            @Override void fail(String message) {
                if (acceptsQueuePreparation(guard)) toast("Не удалось обновить очередь: " + message);
            }
        });
    }

    List<Track> tracksFrom(JSONObject json) {
        List<Track> tracks = new ArrayList<>(); JSONArray items = json.optJSONArray("items");
        if (items != null) for (int i = 0; i < items.length(); i++) tracks.add(new Track(items.optJSONObject(i)));
        return tracks;
    }

    boolean acceptsQueuePreparation(QueuePreparationGuard guard) {
        return guard.accepts(controller, host.api().origin(), host.api().cookie(), queueBuildGeneration,
                !host.uiAlive() || host.showingLogin() || isFinishing() || isDestroyed() || PlaybackService.connectPreparing(),
                host.connectRemoteActive() ? host.connectSection().connectState.optString("active_device_id") : "",
                host.connectRemoteActive() ? host.connectSection().connectState.optLong("playback_epoch") : 0);
    }

    void prepareQueueTracks(JSONObject json, QueuePreparationGuard guard,
                                    java.util.function.Consumer<List<Track>> ready,
                                    java.util.function.Consumer<String> failed) {
        queueTrackPreparation.prepare(json, () -> acceptsQueuePreparation(guard), ready, failed);
    }

    List<String> trackIdsFrom(JSONArray items) {
        List<String> ids = new ArrayList<>();
        if (items == null) return ids;
        for (int i = 0; i < items.length(); i++) {
            String id = items.optString(i, "");
            if (!id.isEmpty()) ids.add(id);
        }
        return ids;
    }

    int mediaItemIndex(String trackId) {
        if (controller == null) return -1;
        for (int i = 0; i < controller.getMediaItemCount(); i++) {
            if (trackId.equals(controller.getMediaItemAt(i).mediaId)) return i;
        }
        return -1;
    }

    void startQueue(List<Track> tracks, int position, Track selected, boolean playNow, String sourceName) {
        startQueue(tracks, position, selected, playNow, sourceName, false);
    }

    void startQueue(List<Track> tracks, int position, Track selected, boolean playNow, String sourceName, boolean shuffle) {
        if(PlaybackService.connectPreparing()){toast("Дождитесь передачи плеера");return;}
        if (host.connectRemoteActive() && !handlingConnectCommand) {
            queueBuildGeneration++;
            queueTrackPreparation.cancel();
            JSONObject snapshot = new JSONObject(); JSONArray ids = new JSONArray(); java.util.HashSet<String> addedIds = new java.util.HashSet<>();
            for (Track track : tracks) if ((track.streamAvailable || host.offline().contains(track.id)) && addedIds.add(track.id)) ids.put(track.id);
            if (!addedIds.contains(selected.id)) { toast("Трек сейчас недоступен"); return; }
            try {
                if (shuffle) snapshot.put("shuffle_order", new JSONArray(ConnectQueueOrder.shuffled(
                        trackIdsFrom(ids), selected.id, new java.util.Random())));
                snapshot.put("playback_history", new JSONArray());
                snapshot.put("track_id", selected.id).put("position_seconds", 0).put("duration_seconds", selected.durationSeconds)
                        .put("queue", ids).put("playing", playNow).put("shuffle", shuffle)
                        .put("queue_source", sourceName)
                        .put("repeat_mode", host.connectSection().connectState == null ? "off" : host.connectSection().connectState.optString("repeat_mode", "off"));
            } catch (Exception ignored) {}
            host.connectSection().connectManager.transfer(host.connectSection().connectState.optString("active_device_id"), snapshot, new UiCallback() {
                @Override void ok(JSONObject json) { /* Playback remains on the selected Connect device; SSE updates the UI. */ }
                @Override void fail(String message) { toast(message); }
            });
            return;
        }
        stopWaveForSelection();
        queueBuildGeneration++;
        queueTrackPreparation.cancel();
        queueSource = sourceName;
        PlaybackService.setQueueSource(sourceName);
        host.smartCacheCatalog().rememberAll(tracks, streamQuality());
        List<MediaItem> items = new ArrayList<>();
        playbackTracks.clear();
        int playablePosition = 0;
        java.util.HashSet<String> added = new java.util.HashSet<>();
        for (Track track : tracks) {
            if (!track.streamAvailable && !host.offline().contains(track.id)) continue;
            if (!added.add(track.id)) continue;
            if (track.id.equals(selected.id)) playablePosition = items.size();
            playbackTracks.put(track.id, track);
            items.add(mediaItemFor(track));
        }
        if (items.isEmpty() || !playbackTracks.containsKey(selected.id)) { toast("Трек сейчас недоступен"); return; }
        lastPlayingId = selected.id;
        controller.setShuffleModeEnabled(false);
        controller.setMediaItems(items, playablePosition, 0);
        controller.setShuffleModeEnabled(shuffle);
        stateRestored = true; controller.prepare(); if (playNow) controller.play(); host.recordHistory(selected.id); savePlaybackState(); updatePlayer();
    }

    Track currentTrack() {
        if (host.connectRemoteActive()) return host.connectSection().connectRemoteTrack;
        if (controller == null || controller.getCurrentMediaItem() == null) return null;
        String mediaId = controller.getCurrentMediaItem().mediaId;
        Track current = playbackTracks.get(mediaId);
        if(current==null)current=PlaybackService.waveTrack(mediaId);
        if(current==null && PlaybackService.discovery()!=null)current=PlaybackService.discovery().track(mediaId);
        if(current==null)current=PlaybackService.connectTrack(mediaId);
        if (current == null && host.librarySection().adapter != null) for (Track track : host.librarySection().adapter.tracks()) if (track.id.equals(mediaId)) { current = track; break; }
        return current;
    }

    long effectiveDuration(){
        if(host.connectRemoteActive())return Math.round(Math.max(0,host.connectSection().connectState.optDouble("duration_seconds"))*1000);
        if(controller==null)return 0;long value=controller.getDuration();if(value!=androidx.media3.common.C.TIME_UNSET&&value>0)return value;
        MediaItem item=controller.getCurrentMediaItem();Bundle extras=item==null?null:item.mediaMetadata.extras;if(extras!=null&&extras.getLong("server_duration_ms",0)>0)return extras.getLong("server_duration_ms");
        Track track=currentTrack();return track!=null&&track.durationSeconds>0?Math.round(track.durationSeconds*1000):0;
    }

    MediaItem mediaItemFor(Track track) {
        playbackTracks.put(track.id, track);
        return TrackMediaItems.create(track, host.offline(), ApiClient.ORIGIN, streamQuality());
    }

    String streamQuality() {
        return host.isWifi() ? host.settings().wifiQuality() : host.settings().mobileQuality();
    }

    String playbackQuality(Track track, String requested) {
        return QualitySelector.playback(track.aac192Ready,track.aac96Ready,requested);
    }

    void playNext(Track track, int position) {
        if(PlaybackService.waveActive()){toast("Заверши волну, чтобы изменить очередь");return;}
        if (controller == null || controller.getCurrentMediaItem() == null) { play(track, position); return; }
        host.smartCacheCatalog().remember(track, track.cachedQuality.isEmpty() ? playbackQuality(track, streamQuality()) : track.cachedQuality);
        controller.addMediaItem(controller.getCurrentMediaItemIndex() + 1, mediaItemFor(track));
        toast("Будет играть следующим");
    }

    void connectController() {
        stateRestored = false;
        final String expectedOrigin = host.api().origin(), expectedCookie = host.api().cookie();
        SessionToken token = new SessionToken(activity, new ComponentName(activity, PlaybackService.class));
        ListenableFuture<MediaController> future = new MediaController.Builder(activity, token).buildAsync();
        controllerFuture = future;
        long started = android.os.SystemClock.elapsedRealtime();
        future.addListener(() -> {
            try {
                if (controllerFuture != future) { MediaController.releaseFuture(future); return; }
                if (!host.uiAlive() || host.showingLogin() || !expectedOrigin.equals(host.api().origin()) || !expectedCookie.equals(host.api().cookie())) {
                    MediaController.releaseFuture(future); controllerFuture = null; return;
                }
                controller = future.get();
                if (!PlaybackService.ownsSession(expectedOrigin, expectedCookie)) {
                    controller = null; controllerFuture = null; MediaController.releaseFuture(future); return;
                }
                controllerOrigin = expectedOrigin; controllerCookie = expectedCookie;
                DiagnosticLog.add(activity, "startup media controller ready in " + (android.os.SystemClock.elapsedRealtime() - started) + " ms");
                final MediaController attachedController = controller;
                controller.addListener(new Player.Listener() {
                    @Override public void onIsPlayingChanged(boolean playing) { if (controller == attachedController && host.uiAlive()) updatePlayer(); }
                    @Override public void onMediaItemTransition(@Nullable MediaItem mediaItem, int reason) {
                        if (controller != attachedController || !host.uiAlive()) return;
                        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && !lastPlayingId.isEmpty()) host.saveListenedLikedTrack(lastPlayingId);
                        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && mediaItem != null && PlaybackService.waveTrack(mediaItem.mediaId) == null) host.recordHistory(mediaItem.mediaId);
                        lastPlayingId = mediaItem == null ? "" : mediaItem.mediaId;
                        if (mediaItem != null && PlaybackService.waveTrack(mediaItem.mediaId) != null) {
                            playbackTracks.clear();
                            stateRestored = false;
                            queueSource = "Моя волна";
                            PlaybackService.setQueueSource(queueSource);
                        }
                        updatePlayer();
                    }
                    @Override public void onPlaybackStateChanged(int state) {
                        if (controller != attachedController || !host.uiAlive()) return;
                        if (state == Player.STATE_ENDED && !lastPlayingId.isEmpty()) host.saveListenedLikedTrack(lastPlayingId);
                    }
                    @Override public void onPlayerError(@NonNull PlaybackException error) {
                        // PlaybackService retries, skips to cached media or pauses when no
                        // continuation exists. A transient source error is therefore not a
                        // user-facing failure and must not produce a recurring bottom toast.
                    }
                    @Override public void onEvents(Player player, Player.Events events) {
                        if (controller != attachedController || !host.uiAlive()) return;
                        if (!stateRestored && player.getMediaItemCount() > 0) stateRestored = true;
                        if (stateRestored) scheduleStateSave();
                    }
                });
                host.connectSection().attach(PlaybackService.connectManager());
                if(controller.getMediaItemCount()>0){stateRestored=true;MediaItem current=controller.getCurrentMediaItem();lastPlayingId=current==null?"":current.mediaId;String source=PlaybackService.queueSource();if(!source.isEmpty())queueSource=source;}else restorePlaybackState();
                if(host.connectSection().connectManager!=null&&!host.connectSection().connectManager.enabled())host.connectSection().connectManager.start();updatePlayer();
                stateHandler.removeCallbacks(periodicStateSave); stateHandler.postDelayed(periodicStateSave, 10000);
            } catch (Exception error) { toast("Не удалось подключить плеер"); }
        }, ContextCompat.getMainExecutor(activity));
    }

    void updatePlayer() {
        runOnUiThread(() -> {
            if (controller == null || nowPlaying == null) return;
            if (host.connectRemoteActive()) {
                Track remote = host.connectSection().connectRemoteTrack;
                nowPlaying.setText(TrackTitle.format(remote == null ? "Воспроизведение на другом устройстве" : remote.title, activity.getColor(R.color.signal_muted)));
                if (nowPlayingArtist != null) nowPlayingArtist.setText(remote == null ? "Family Music Connect" : remote.artist);
                boolean playing = host.connectSection().connectState.optBoolean("playing");
                playPause.setImageResource(playing ? R.drawable.ic_player_pause : R.drawable.ic_player_play);
                playPause.setContentDescription(playing ? "Пауза на активном устройстве" : "Воспроизвести на активном устройстве");
                if (remote == null || coverFor(remote).isEmpty()) showDefaultCover(nowCover); else host.images().load(coverFor(remote), nowCover);
                if (host.librarySection().adapter != null) host.librarySection().adapter.setPlaying(remote == null ? "" : remote.id, playing);
                updateMiniProgress();
                updateFullPlayer();
                return;
            }
            MediaMetadata metadata = controller.getMediaMetadata();
            CharSequence title = metadata.title;
            boolean emptyTitle = title == null || title.length() == 0;
            nowPlaying.setText(TrackTitle.format(emptyTitle ? "Выберите трек" : title, activity.getColor(R.color.signal_muted)));
            if (nowPlayingArtist != null) nowPlayingArtist.setText(emptyTitle || metadata.artist == null ? "" : metadata.artist);
            playPause.setImageResource(controller.isPlaying() ? R.drawable.ic_player_pause : R.drawable.ic_player_play);
            playPause.setContentDescription(controller.isPlaying() ? "Пауза" : "Воспроизвести");
            String mediaId = controller.getCurrentMediaItem() == null ? "" : controller.getCurrentMediaItem().mediaId;
            Track current = host.librarySection().adapter == null ? null : host.librarySection().adapter.tracks().stream().filter(track -> track.id.equals(mediaId)).findFirst().orElse(null);
            if (host.librarySection().adapter != null) host.librarySection().adapter.setPlaying(mediaId, controller.isPlaying());
            if (current == null) showDefaultCover(nowCover); else host.images().load(coverFor(current), nowCover);
            updateMiniProgress();
            updateFullPlayer();
        });
    }

    void restorePlaybackState() {
        if (controller == null || PlaybackService.waveActive()) return;
        if (controller.getMediaItemCount() > 0) {
            stateRestored = true;
            MediaItem current = controller.getCurrentMediaItem(); lastPlayingId = current == null ? "" : current.mediaId;
            return;
        }
        PlaybackRestoreGuard guard = new PlaybackRestoreGuard(controller, host.api().origin(), host.api().cookie(), queueBuildGeneration);
        java.util.function.BooleanSupplier current = () -> host.uiAlive() && !host.showingLogin() && controller != null
                && PlaybackService.ownsSession(host.api().origin(), host.api().cookie())
                && guard.accepts(controller, host.api().origin(), host.api().cookie(), queueBuildGeneration,
                        controller.getMediaItemCount(), stateRestored || host.connectRemoteActive() || connectPreparing);
        host.api().get("/playback-state", new UiCallback() {
            @Override void ok(JSONObject saved) {
                if (!current.getAsBoolean()) return;
                JSONArray queue = saved.optJSONArray("queue");
                if (queue == null || queue.length() == 0) { stateRestored = true; return; }
                JSONObject resolveBody = new JSONObject(); try { resolveBody.put("ids", queue); } catch (Exception ignored) {}
                host.api().post("/tracks/resolve", resolveBody, new UiCallback() {
                    @Override void ok(JSONObject library) {
                        if (!current.getAsBoolean()) return;
                        PlaybackRestorePlan plan = new PlaybackRestorePlan(saved, tracksFrom(library));
                        List<MediaItem> restored = new ArrayList<>();
                        playbackTracks.clear();
                        for (Track track : plan.tracks) restored.add(mediaItemFor(track));
                        host.smartCacheCatalog().rememberAll(plan.tracks, streamQuality());
                        if (!restored.isEmpty()) {
                            queueSource = plan.source; PlaybackService.setQueueSource(queueSource);
                            String repeat = saved.optString("repeat_mode", "off");
                            controller.pause();
                            controller.setShuffleModeEnabled(false);
                            controller.setRepeatMode(repeat.equals("one") ? Player.REPEAT_MODE_ONE : repeat.equals("all") ? Player.REPEAT_MODE_ALL : Player.REPEAT_MODE_OFF);
                            controller.setMediaItems(restored, plan.index, plan.positionMs);
                            controller.setShuffleModeEnabled(saved.optBoolean("shuffle"));
                            controller.prepare(); lastPlayingId = plan.tracks.get(plan.index).id;
                        }
                        stateRestored = true; updatePlayer();
                    }
                    @Override void fail(String message) { /* Keep saving disabled: an unresolved snapshot is not an empty queue. */ }
                });
            }
            @Override void fail(String message) { /* User playback can establish a fresh state; never overwrite a failed read with an empty queue. */ }
        });
    }

    void scheduleStateSave() {
        stateHandler.removeCallbacks(stateSaveOnce);
        stateHandler.postDelayed(stateSaveOnce, 1200);
    }

    void savePlaybackState() {
        if (PlaybackService.discovery()!=null && PlaybackService.discovery().active()) return;
        if(PlaybackService.waveActive())return;
        if(connectPreparing||PlaybackService.connectPreparing())return;
        if(host.connectRemoteActive())return;
        if (!stateRestored || controller == null) return;
        if (!controllerOrigin.equals(host.api().origin()) || !controllerCookie.equals(host.api().cookie())
                || !PlaybackService.ownsSession(controllerOrigin, controllerCookie)) return;
        JSONObject body = new JSONObject(); JSONArray queue = new JSONArray();
        try {
            for (int i = 0; i < controller.getMediaItemCount(); i++) queue.put(controller.getMediaItemAt(i).mediaId);
            MediaItem current = controller.getCurrentMediaItem();
            body.put("track_id", current == null ? JSONObject.NULL : current.mediaId);
            body.put("position_seconds", Math.max(0, controller.getCurrentPosition()) / 1000.0);
            body.put("queue", queue); body.put("shuffle", controller.getShuffleModeEnabled());
            body.put("repeat_mode", controller.getRepeatMode() == Player.REPEAT_MODE_ONE ? "one" : controller.getRepeatMode() == Player.REPEAT_MODE_ALL ? "all" : "off");
            body.put("queue_source", queueSource);
        } catch (Exception ignored) { return; }
        host.api().put("/playback-state", body, new ApiClient.Callback() {
            @Override public void success(JSONObject json) {}
            @Override public void failure(String message) {}
        });
        if (host.connectSection().connectManager != null && host.connectSection().connectManager.enabled() && !host.connectRemoteActive() && !connectPreparing) host.connectSection().connectManager.updateState(host.connectPlaybackState());
    }

    void openFullPlayer() {
        if (controller == null || controller.getCurrentMediaItem() == null && !host.connectRemoteActive()) { toast("Сначала выберите трек"); return; }
        playerDialog = new Dialog(activity);
        playerDialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        FullPlayerViews.Page page = new FullPlayerViews(activity, this::headerButton, this::iconButton)
                .create(host.connectSection().connectManager != null && host.connectSection().connectManager.enabled());
        LinearLayout screen = page.screen, gestureCard = page.gestureCard;
        Button close = page.close, queueButton = page.queue;
        ImageButton previous = page.previous, next = page.next;
        fullCover = page.fullCover;
        fullTitle = page.fullTitle;
        fullArtist = page.fullArtist;
        fullQuality = page.fullQuality;
        fullLike = page.fullLike;
        fullDislike = page.fullDislike;
        fullSeek = page.fullSeek;
        fullTime = page.fullTime;
        fullShuffle = page.fullShuffle;
        fullPlayPause = page.fullPlayPause;
        fullRepeat = page.fullRepeat;
        page.connect.setOnClickListener(view -> host.showConnectDevices());
        close.setOnClickListener(view -> playerDialog.dismiss());
        fullLike.setOnClickListener(view -> {
            Track current = currentTrack();
            if (current == null) toast("Не удалось определить текущий трек");
            else host.setTrackLiked(current, !current.liked, -1);
        });
        fullDislike.setOnClickListener(view -> {
            Track selected = currentTrack(); DiscoveryPlayback discovery = PlaybackService.discovery();
            if (selected == null || host.connectRemoteActive()) return;
            if (!selected.external && PlaybackService.waveActive()) {
                boolean blocked = !selected.disliked;
                fullDislike.setEnabled(false);
                host.api().sessionRequest(blocked ? "POST" : "DELETE", "/tracks/" + selected.id + "/dislike",new JSONObject(),host.api().origin(),host.api().cookie(),new UiCallback(){
                    @Override void ok(JSONObject result) {
                        fullDislike.setEnabled(true);
                        selected.disliked = blocked;
                        if (blocked && currentTrack() != null && currentTrack().id.equals(selected.id) && PlaybackService.waveActive()) skipToNext();
                        page.undoFeedback.setVisibility(blocked ? View.VISIBLE : View.GONE);
                        page.undoFeedback.setText("Песня в конце волны · Отменить");
                        page.undoFeedback.setOnClickListener(v -> host.api().sessionRequest("DELETE","/tracks/"+selected.id+"/dislike",new JSONObject(),host.api().origin(),host.api().cookie(),new UiCallback(){
                            @Override void ok(JSONObject value) { selected.disliked=false;page.undoFeedback.setVisibility(View.GONE);updateFullPlayer(); }
                            @Override void fail(String error) { toast(error); }
                        }));
                        updateFullPlayer();
                    }
                    @Override void fail(String message) { fullDislike.setEnabled(true); toast(message); }
                });
                return;
            }
            if (!selected.external || discovery == null) return;
            fullDislike.setEnabled(false);
            discovery.feedback(selected,true,message -> {
                if (!page.screen.isAttachedToWindow()) return;
                fullDislike.setEnabled(true);
                if (!message.isEmpty()) { toast(message); return; }
                page.undoFeedback.setVisibility(View.VISIBLE);
                page.undoFeedback.setOnClickListener(v -> discovery.feedback(selected,false,error -> {
                    if (!page.screen.isAttachedToWindow()) return;
                    if (error.isEmpty()) page.undoFeedback.setVisibility(View.GONE); else toast(error);
                }));
                updateFullPlayer();
            });
        });
        Runnable playPrevious = () -> { if(host.connectRemoteActive())host.connectSection().connectManager.command("previous",new JSONObject());else seekPrevious(); };
        Runnable playNext = this::skipToNext;
        previous.setOnClickListener(view -> playPrevious.run());
        fullPlayPause.setOnClickListener(view -> togglePlayback());
        next.setOnClickListener(view -> playNext.run());
        new PlayerGestures(getResources().getDisplayMetrics().density)
                .attach(gestureCard, screen, () -> playerDialog.dismiss(), playPrevious, playNext);
        fullShuffle.setOnClickListener(view -> {
            if(host.connectRemoteActive()){JSONObject payload=new JSONObject();try{payload.put("enabled",!host.connectSection().connectState.optBoolean("shuffle"));}catch(Exception ignored){}host.connectSection().connectManager.command("set_shuffle",payload);return;}
            if (controller.getShuffleModeEnabled()) { queueBuildGeneration++; queueTrackPreparation.cancel(); controller.setShuffleModeEnabled(false); updateFullPlayer(); savePlaybackState(); }
            else enableGlobalShuffle();
        });
        fullRepeat.setOnClickListener(view -> {
            if(host.connectRemoteActive()){String current=host.connectSection().connectState.optString("repeat_mode","off"),nextMode=current.equals("off")?"all":current.equals("all")?"one":"off";JSONObject payload=new JSONObject();try{payload.put("mode",nextMode);}catch(Exception ignored){}host.connectSection().connectManager.command("set_repeat",payload);return;}
            int mode = controller.getRepeatMode();
            controller.setRepeatMode(mode == Player.REPEAT_MODE_OFF ? Player.REPEAT_MODE_ALL : mode == Player.REPEAT_MODE_ALL ? Player.REPEAT_MODE_ONE : Player.REPEAT_MODE_OFF);
            updateFullPlayer();
        });
        queueButton.setOnClickListener(view -> showQueue());
        fullSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int value, boolean fromUser) { if (fromUser) fullTime.setText(formatTime(value) + "   ·   " + formatTime(effectiveDuration())); }
            @Override public void onStartTrackingTouch(SeekBar seekBar) { fullSeekGuard.start(host.connectRemoteActive() ? host.connectRemotePositionMs() : controller == null ? seekBar.getProgress() : controller.getCurrentPosition()); }
            @Override public void onStopTrackingTouch(SeekBar seekBar) {
                PlayerSeekGuard.Result result = fullSeekGuard.finish(seekBar.getProgress());
                DiagnosticLog.add(activity, "user seek from=" + result.fromMs + " to=" + result.toMs + " track=" + (controller == null || controller.getCurrentMediaItem() == null ? "none" : controller.getCurrentMediaItem().mediaId));
                if(host.connectRemoteActive()){host.connectSection().remoteSeekGuard.start(result.toMs,host.connectSection().connectState.optString("track_id",""),host.connectSection().connectState.optLong("playback_epoch"),android.os.SystemClock.elapsedRealtime());JSONObject payload=new JSONObject();try{payload.put("position_seconds",result.toMs/1000.0);}catch(Exception ignored){}host.connectSection().connectManager.command("seek",payload);}else if (!PlaybackService.requestLocalSeek(result.toMs)&&controller != null) controller.seekTo(result.toMs);
            }
        });
        playerDialog.setContentView(screen);
        playerDialog.setOnDismissListener(dialog -> { fullSeekGuard.cancel(); progressHandler.removeCallbacks(progressUpdate); playerDialog = null; });
        playerDialog.show();
        if (playerDialog.getWindow() != null) {
            playerDialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            playerDialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }
        applySystemInsets(screen);
        updateFullPlayer();
        progressHandler.removeCallbacks(progressUpdate);
        progressHandler.post(progressUpdate);
    }

    void updateFullPlayer() {
        if (playerDialog == null || !playerDialog.isShowing() || controller == null || fullTitle == null) return;
        boolean remotePlayback = host.connectRemoteActive();
        Track current = currentTrack();
        MediaMetadata metadata = controller.getMediaMetadata();
        fullTitle.setText(TrackTitle.format(remotePlayback ? current == null ? "Воспроизведение на другом устройстве" : current.title : metadata.title == null ? "Без названия" : metadata.title, activity.getColor(R.color.signal_muted)));
        fullArtist.setText(remotePlayback ? current == null ? "Family Music Connect" : current.artist : metadata.artist == null ? "Неизвестный исполнитель" : metadata.artist);
        boolean playing = remotePlayback ? host.connectSection().connectState.optBoolean("playing") : controller.isPlaying();
        fullPlayPause.setImageResource(playing ? R.drawable.ic_player_pause : R.drawable.ic_player_play);
        fullPlayPause.setContentDescription(playing ? "Пауза" : "Воспроизвести");
        if (fullShuffle != null) {
            fullShuffle.setEnabled(!PlaybackService.waveActive());
            boolean enabled = remotePlayback ? host.connectSection().connectState.optBoolean("shuffle") : controller.getShuffleModeEnabled();
            fullShuffle.setColorFilter(enabled ? activity.getColor(R.color.signal_accent) : activity.getColor(R.color.signal_muted));
            fullShuffle.setContentDescription(enabled ? "Перемешивание включено" : "Перемешивание выключено");
        }
        if (fullRepeat != null) {
            fullRepeat.setEnabled(!PlaybackService.waveActive());
            int repeatMode = remotePlayback ? host.connectSection().connectState.optString("repeat_mode","off").equals("one") ? Player.REPEAT_MODE_ONE : host.connectSection().connectState.optString("repeat_mode","off").equals("all") ? Player.REPEAT_MODE_ALL : Player.REPEAT_MODE_OFF : controller.getRepeatMode();
            fullRepeat.setImageResource(repeatMode == Player.REPEAT_MODE_ONE ? R.drawable.ic_player_repeat_one : R.drawable.ic_player_repeat);
            fullRepeat.setColorFilter(repeatMode == Player.REPEAT_MODE_OFF ? activity.getColor(R.color.signal_muted) : activity.getColor(R.color.signal_accent));
            fullRepeat.setContentDescription(repeatMode == Player.REPEAT_MODE_ONE ? "Повтор одного трека" : repeatMode == Player.REPEAT_MODE_ALL ? "Повтор очереди" : "Повтор выключен");
        }
        if (fullQuality != null) {
            if (remotePlayback) fullQuality.setText(host.connectSection().connectManager.connection().equals("reconnecting")?"Connect · восстанавливаем связь":host.connectSection().connectState.optBoolean("buffering")?"Другое устройство · буферизация":host.connectSection().connectState.optBoolean("playing")?"Играет на другом устройстве":"Другое устройство · пауза");
            else {
                MediaItem item = controller.getCurrentMediaItem(); String quality = streamQuality(), playbackQuality = current == null ? quality : playbackQuality(current,quality), actual = item == null ? "" : PlaybackQualityTracker.variant(PlaybackCache.key(item.mediaId,playbackQuality));
                if (item != null && item.localConfiguration != null && "file".equals(item.localConfiguration.uri.getScheme())) fullQuality.setText("Офлайн-копия");
                else if (actual.equals("aac_192")) fullQuality.setText("AAC 192 кбит/с"); else if (actual.equals("aac_96")) fullQuality.setText("AAC 96 кбит/с"); else if (actual.equals("original")) fullQuality.setText("Оригинал"); else fullQuality.setText("Профиль: " + qualityName(quality));
            }
        }
        if (fullDislike != null) {
            fullDislike.setVisibility(current != null && (current.external || PlaybackService.waveActive()) && !remotePlayback ? View.VISIBLE : View.GONE);
            fullDislike.setContentDescription(current != null && current.disliked ? "Отменить дизлайк" : "Не рекомендовать эту песню");
            fullDislike.setColorFilter(activity.getColor(current != null && current.disliked ? R.color.signal_danger : R.color.signal_muted));
        }
        if (fullLike != null) {
            boolean liked = current != null && current.liked;
            LikeIcon.bind(fullLike, liked, activity.getColor(R.color.signal_text));
        }
        if (current != null) host.images().load(coverFor(current), fullCover);
        else if (!remotePlayback && metadata.artworkUri != null) {
            String artwork = metadata.artworkUri.toString();
            host.images().load(artwork.startsWith(ApiClient.ORIGIN) ? artwork.replace(ApiClient.ORIGIN, "") : artwork, fullCover);
        }
        else showDefaultCover(fullCover);
    }

    void showDefaultCover(ImageView target) {
        // Invalidate a pending ImageLoader request before installing the
        // placeholder, otherwise its late callback can flash an obsolete cover.
        target.setTag("");
        target.setImageResource(R.drawable.ic_music_note);
    }

    void enableGlobalShuffle() {
        if(PlaybackService.waveActive())return;
        if(host.connectRemoteActive()){toast("Управляй shuffle кнопкой плеера");return;}
        if (controller == null || controller.getCurrentMediaItem() == null) return;
        if (host.librarySection().downloadedOnly || host.librarySection().historyMode) { controller.setShuffleModeEnabled(true); updateFullPlayer(); savePlaybackState(); return; }
        final int generation = ++queueBuildGeneration;
        queueTrackPreparation.cancel();
        controller.setShuffleModeEnabled(true);
        updateFullPlayer(); savePlaybackState();
        QueuePreparationGuard guard = new QueuePreparationGuard(controller, host.api().origin(), host.api().cookie(), generation);
        // Media3 owns the single shuffle order. Asking the server for an already
        // randomized queue here used to shuffle it twice and broke intuitive Back.
        host.api().get("/tracks?sort=newest&queue=1&offset=0&limit=10000", new UiCallback() {
            @Override void ok(JSONObject json) {
                if (!acceptsQueuePreparation(guard) || controller.getCurrentMediaItem() == null) return;
                prepareQueueTracks(json, guard, tracks -> applyGlobalShuffle(tracks),
                        message -> { controller.setShuffleModeEnabled(true); updateFullPlayer(); savePlaybackState(); toast(message); });
            }
            @Override void fail(String message) { if (!acceptsQueuePreparation(guard)) return; controller.setShuffleModeEnabled(true); updateFullPlayer(); savePlaybackState(); toast("Перемешана текущая очередь"); }
        });
    }

    void applyGlobalShuffle(List<Track> tracks) {
        if (controller == null || controller.getCurrentMediaItem() == null) return;
        // Read live playback after the background conversion, not at the original tap.
        String currentId = controller.getCurrentMediaItem().mediaId;
        List<String> ids = new ArrayList<>();
        for (Track track : tracks) ids.add(track.id);
        int currentIndex = PlaybackQueuePolicy.shuffleCurrentIndex(ids, currentId);
        if (currentIndex < 0) {
            controller.setShuffleModeEnabled(true); updateFullPlayer(); savePlaybackState(); return;
        }
        host.smartCacheCatalog().rememberAll(tracks, streamQuality());
        List<MediaItem> items = new ArrayList<>(); playbackTracks.clear();
        for (Track track : tracks) { playbackTracks.put(track.id, track); items.add(mediaItemFor(track)); }
        if (items.isEmpty()) return;
        if (!PlaybackQueueUpdater.retainCurrent(controller, items)) return;
        // Rebuild only navigation after expanding the catalog, keeping the current source alive.
        controller.setShuffleModeEnabled(false); controller.setShuffleModeEnabled(true);
        queueSource = "Все треки"; PlaybackService.setQueueSource(queueSource);
        updateFullPlayer(); savePlaybackState(); toast("В shuffle-очереди: " + tracks.size() + " треков");
    }

    String coverFor(Track track) {
        String local = host.offline().cover(track.id);
        return local.isEmpty() ? track.coverUrl : local;
    }

    void showRemoteQueue() {
        if(queueDialog!=null)queueDialog.dismiss();
        final Dialog opened=new Dialog(activity);opened.requestWindowFeature(Window.FEATURE_NO_TITLE);
        queueDialog=opened;
        final String owner=host.connectSection().connectState.optString("active_device_id","");
        QueueViews views = new QueueViews(activity, this::smallButton, this::menuRow);
        QueueViews.Remote queuePage = views.remote();
        LinearLayout screen = queuePage.screen;
        ScrollView scroll = queuePage.scroll;
        Button close = queuePage.close, previous = queuePage.previous, next = queuePage.next;
        Button current = queuePage.current, refresh = queuePage.refresh;
        final int[] offset={0};final ConnectRemoteQueue[] model={null};
        model[0]=new ConnectRemoteQueue(host.api(),host.connectSection().connectState,this::runOnUiThread,page->{
            if(queueDialog!=opened)return;
            if(!host.connectRemoteActive()||!owner.equals(host.connectSection().connectState.optString("active_device_id",""))){opened.dismiss();return;}
            offset[0] = page.offset;
            views.bindRemote(queuePage, page);
        });
        previous.setOnClickListener(view->{scroll.scrollTo(0,0);model[0].load(offset[0]-ConnectRemoteQueue.PAGE_SIZE);});
        next.setOnClickListener(view->{scroll.scrollTo(0,0);model[0].load(offset[0]+ConnectRemoteQueue.PAGE_SIZE);});
        current.setOnClickListener(view->{scroll.scrollTo(0,0);model[0].load(model[0].currentOffset());});
        refresh.setOnClickListener(view->showRemoteQueue());close.setOnClickListener(view->opened.dismiss());
        opened.setContentView(screen);opened.setOnDismissListener(dialog->{model[0].close();if(queueDialog==opened)queueDialog=null;});opened.show();
        if(opened.getWindow()!=null){opened.getWindow().setLayout(-1,-1);opened.getWindow().setBackgroundDrawableResource(android.R.color.transparent);}
        applySystemInsets(screen);model[0].load(model[0].currentOffset());
    }

    void showQueue() {
        if(PlaybackService.waveActive()){showWave();return;}
        if(host.connectRemoteActive()){showRemoteQueue();return;}
        if (controller == null || controller.getMediaItemCount() == 0) { toast("Очередь пуста"); return; }
        if (queueDialog != null) queueDialog.dismiss();
        int count = controller.getMediaItemCount();
        queueDialog = new Dialog(activity); queueDialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        QueueViews.Local page = new QueueViews(activity, this::smallButton, this::menuRow)
                .local(queueSource, count, controller.getCurrentMediaItemIndex(),
                        controller::getMediaItemAt, this::showQueueItemActions);
        LinearLayout screen = page.screen;
        Button close = page.close, shuffleAll = page.shuffleAll, keep = page.keep;
        close.setOnClickListener(view -> queueDialog.dismiss()); shuffleAll.setOnClickListener(view -> { queueDialog.dismiss(); enableGlobalShuffle(); }); keep.setOnClickListener(view -> { keepOnlyCurrent(); showQueue(); });
        queueDialog.setContentView(screen); queueDialog.setOnDismissListener(d -> queueDialog = null); queueDialog.show();
        if (queueDialog.getWindow() != null) { queueDialog.getWindow().setLayout(-1, -1); queueDialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent); }
        applySystemInsets(screen);
    }

    void showQueueItemActions(int index) {
        if (host.connectRemoteActive()) { toast("Это очередь другого устройства"); return; }
        final MediaController target = controller;
        if (target == null || index < 0 || index >= target.getMediaItemCount()) return;
        final SessionUiCallback owner = host.actionOwner();
        QueueItemMenu menu = new QueueItemMenu(index, target.getMediaItemCount(), target.getMediaItemAt(index).mediaId);
        new AlertDialog.Builder(activity).setTitle("Трек в очереди").setItems(menu.labels(), (dialog, which) -> {
            if (!owner.acceptsResponse() || controller != target || host.connectRemoteActive()) return;
            if (index >= target.getMediaItemCount()
                    || !menu.accepts(target.getMediaItemCount(), target.getMediaItemAt(index).mediaId)) {
                toast("Очередь изменилась. Откройте меню заново");
                return;
            }
            switch (menu.get(which)) {
                case PLAY -> { target.seekToDefaultPosition(index); target.play(); }
                case REMOVE -> { if (target.getMediaItemCount() == 1) target.clearMediaItems(); else target.removeMediaItem(index); }
                case UP -> target.moveMediaItem(index, index - 1);
                case DOWN -> target.moveMediaItem(index, index + 1);
            }
            updatePlayer(); showQueue();
        }).setNegativeButton("Отмена", null).show();
    }

    void keepOnlyCurrent() {
        if(PlaybackService.waveActive())return;
        if(host.connectRemoteActive())return;
        if (controller == null || controller.getMediaItemCount() == 0) return;
        int current = controller.getCurrentMediaItemIndex();
        if (current + 1 < controller.getMediaItemCount()) controller.removeMediaItems(current + 1, controller.getMediaItemCount());
        if (current > 0) controller.removeMediaItems(0, current);
        queueSource = "Текущий трек";
        toast("В очереди оставлен текущий трек");
    }

    void togglePlayback() {
        if(PlaybackService.connectPreparing())return;
        if(host.connectRemoteActive()){host.connectSection().connectManager.command(host.connectSection().connectState.optBoolean("playing")?"pause":"play",new JSONObject());return;}
        if (controller == null) return;
        DiagnosticLog.add(activity, "user play/pause track=" + (controller.getCurrentMediaItem() == null ? "none" : controller.getCurrentMediaItem().mediaId) + " state=" + controller.getPlaybackState());
        if (controller.getPlayWhenReady()) controller.pause();
        else controller.play();
        updatePlayer();
    }

    void seekPrevious(){if(!PlaybackService.requestPrevious()&&controller!=null)controller.seekToPreviousMediaItem();}

    void skipToNext() {
        if(PlaybackService.waveActive()){PlaybackService.wave().next();return;}
        if(PlaybackService.connectPreparing())return;
        if(host.connectRemoteActive()){host.connectSection().connectManager.command("next",new JSONObject());return;}
        if (controller == null) return;
        DiagnosticLog.add(activity, "user next index=" + controller.getCurrentMediaItemIndex() + " count=" + controller.getMediaItemCount() + " hasNext=" + controller.hasNextMediaItem());
        boolean resume = controller.getPlayWhenReady();
        if (controller.hasNextMediaItem()) {
            controller.seekToNextMediaItem();
            controller.prepare();
            if (resume) controller.play();
        } else controller.stop();
        updatePlayer();
    }

    void disconnectController() {
        controllerConnectGeneration++;
        queueTrackPreparation.cancel();
        host.connectSection().stopObserving();
        savePlaybackState();
        host.connectSection().reset();
        stateHandler.removeCallbacksAndMessages(null);
        progressHandler.removeCallbacks(progressUpdate);
        controller = null;
        if (controllerFuture != null) { MediaController.releaseFuture(controllerFuture); controllerFuture = null; }
    }

    void close() {
        queueTrackPreparation.close();
        if (playerDialog != null) playerDialog.dismiss();
        if (queueDialog != null) queueDialog.dismiss();
        progressHandler.removeCallbacksAndMessages(null);
        disconnectController();
    }
}
