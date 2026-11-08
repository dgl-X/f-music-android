package org.familymusic.client;

import android.graphics.Color;
import android.widget.ImageView;

/** One shape and accessibility label for every track-like control. */
final class LikeIcon {
    static final int ACCENT = Color.rgb(255, 77, 115);

    static void bind(ImageView view, boolean liked, int emptyColor) {
        view.setImageResource(liked ? R.drawable.ic_player_heart_filled : R.drawable.ic_player_heart);
        view.setColorFilter(liked ? ACCENT : emptyColor);
        view.setContentDescription(liked ? "Убрать из Мне нравится" : "Добавить в Мне нравится");
    }

    private LikeIcon() {}
}
