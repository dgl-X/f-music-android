package org.familymusic.client;

import android.net.Uri;
import android.os.Bundle;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;

/** Shared source selection and metadata for ordinary queues and the service-owned Wave. */
final class TrackMediaItems {
    private TrackMediaItems() {}

    static MediaItem create(Track track, OfflineStore offline, String origin, String requestedQuality) {
        Bundle extras = new Bundle();
        if (track.replayGainDb != null) extras.putDouble("replay_gain_db", track.replayGainDb);
        if (track.durationSeconds > 0) extras.putLong("server_duration_ms", Math.round(track.durationSeconds * 1000));
        MediaMetadata.Builder metadata = new MediaMetadata.Builder().setTitle(track.title)
                .setArtist(track.artist).setAlbumTitle(track.album).setExtras(extras);
        String localCover = offline.cover(track.id);
        if (!localCover.isEmpty()) metadata.setArtworkUri(Uri.parse(localCover));
        else if (!track.coverUrl.isEmpty()) metadata.setArtworkUri(Uri.parse(origin + track.coverUrl));
        boolean local = offline.contains(track.id);
        String quality = track.cachedQuality.isEmpty()
                ? QualitySelector.playback(track.aac192Ready, track.aac96Ready, requestedQuality) : track.cachedQuality;
        String prepare = quality.equals("original") && !requestedQuality.equals("original")
                ? "&prepare=" + Uri.encode(requestedQuality.equals("compact") ? "aac_96" : "aac_192") : "";
        String streamPath = track.streamPath(quality);
        if (!track.remote && !track.external) streamPath += prepare;
        Uri source = local ? offline.uri(track.id) : Uri.parse(origin + streamPath);
        MediaItem.Builder item = new MediaItem.Builder().setMediaId(track.id).setUri(source).setMediaMetadata(metadata.build());
        if (!local) item.setCustomCacheKey(PlaybackCache.key(track.id, quality));
        return item.build();
    }
}
