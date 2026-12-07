package org.familymusic.client;

import android.content.Context;

import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;

import java.util.Map;
import java.util.function.Consumer;

/** Owns the short-lived player attached to the external search dialog. */
@UnstableApi
final class ExternalPreview {
    private final Context context;
    private final Consumer<String> status;
    private final Consumer<Boolean> active;
    private ExoPlayer player;
    private Player mainPlayer;
    private final Player.Listener mainListener = new Player.Listener() {
        @Override public void onPlayWhenReadyChanged(boolean playing, int reason) {
            if (playing) {
                close();
                status.accept("");
            }
        }
    };

    ExternalPreview(Context context, Consumer<String> status, Consumer<Boolean> active) {
        this.context = context;
        this.status = status;
        this.active = active;
    }

    void play(String url, String cookie, Player mainPlayer) {
        close();
        if (mainPlayer == null) {
            status.accept("Основной плеер ещё подключается");
            return;
        }
        this.mainPlayer = mainPlayer;
        if (mainPlayer.getPlayWhenReady()) mainPlayer.pause();
        mainPlayer.addListener(mainListener);

        try {
            DefaultHttpDataSource.Factory transport = new DefaultHttpDataSource.Factory()
                    .setDefaultRequestProperties(Map.of("Cookie", cookie));
            ExoPlayer pending = new ExoPlayer.Builder(context)
                    .setMediaSourceFactory(new DefaultMediaSourceFactory(transport))
                    .build();
            player = pending;
            MusicAudioPolicy.configure(pending);
            pending.addListener(new Player.Listener() {
                @Override public void onPlaybackStateChanged(int state) {
                    if (pending != player) return;
                    if (state == Player.STATE_READY) {
                        if (mainPlayer.getPlayWhenReady()) close();
                        else pending.play();
                        status.accept("");
                    } else if (state == Player.STATE_ENDED) {
                        close();
                    }
                }

                @Override public void onPlayerError(PlaybackException error) {
                    if (pending != player) return;
                    DiagnosticLog.add(context, "external preview failed code=" + error.errorCode);
                    close();
                    status.accept("Не удалось открыть трек");
                }
            });
            active.accept(true);
            status.accept("Открываем трек…");
            pending.setMediaItem(MediaItem.fromUri(url));
            pending.prepare();
        } catch (RuntimeException error) {
            close();
            status.accept("Не удалось открыть трек");
        }
    }

    void close() {
        if (mainPlayer != null) {
            mainPlayer.removeListener(mainListener);
            mainPlayer = null;
        }
        if (player != null) {
            ExoPlayer previous = player;
            player = null;
            previous.release();
        }
        active.accept(false);
    }
}
