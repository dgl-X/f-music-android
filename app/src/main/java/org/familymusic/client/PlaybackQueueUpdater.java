package org.familymusic.client;

import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import java.util.List;

/** Updates collection membership without replacing the active media source or seeking. */
final class PlaybackQueueUpdater {
    private PlaybackQueueUpdater() {}

    static boolean retainCurrent(Player player, List<MediaItem> desired) {
        MediaItem current = player.getCurrentMediaItem();
        if (current == null) return false;
        int selected = -1;
        for (int i = 0; i < desired.size(); i++) if (current.mediaId.equals(desired.get(i).mediaId)) { selected = i; break; }
        if (selected < 0) return false;
        boolean same = player.getMediaItemCount() == desired.size();
        for (int i = 0; same && i < desired.size(); i++) same = player.getMediaItemAt(i).mediaId.equals(desired.get(i).mediaId);
        if (same) return true;
        int index = player.getCurrentMediaItemIndex();
        if (index + 1 < player.getMediaItemCount()) player.removeMediaItems(index + 1, player.getMediaItemCount());
        if (index > 0) player.removeMediaItems(0, index);
        if (selected > 0) player.addMediaItems(0, desired.subList(0, selected));
        if (selected + 1 < desired.size()) player.addMediaItems(desired.subList(selected + 1, desired.size()));
        return true;
    }
}
