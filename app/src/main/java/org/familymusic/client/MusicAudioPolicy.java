package org.familymusic.client;

import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.ExoPlayer;

/** All local music players yield to calls using Media3's system audio-focus handling. */
@UnstableApi
final class MusicAudioPolicy {
    private MusicAudioPolicy() {}

    static void configure(ExoPlayer player) {
        player.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(), true);
        player.setHandleAudioBecomingNoisy(true);
    }
}
