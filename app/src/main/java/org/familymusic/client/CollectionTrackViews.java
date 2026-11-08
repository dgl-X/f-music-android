package org.familymusic.client;

import android.content.Context;
import android.graphics.Color;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;

/** Collection track rows and headings, not a playback queue or network controller. */
final class CollectionTrackViews {
    private final Context context;
    CollectionTrackViews(Context context) { this.context = context; }

    static List<Track> order(List<Track> tracks, boolean groupArtistCredits) {
        List<Track> ordered = new ArrayList<>();
        if (!groupArtistCredits) { ordered.addAll(tracks); return ordered; }
        for (Track track : tracks) if (!"featured".equals(track.artistRole)) ordered.add(track);
        for (Track track : tracks) if ("featured".equals(track.artistRole)) ordered.add(track);
        return ordered;
    }

    void append(LinearLayout target, List<Track> tracks, boolean album,
                Function<Track, View> likeButton, Function<Track, View> downloadButton,
                BiConsumer<Track, Integer> play) {
        boolean hasPrimary = false, multiDisc = false;
        for (Track track : tracks) {
            if (!"featured".equals(track.artistRole)) hasPrimary = true;
            if (track.discNumber > 1) multiDisc = true;
        }
        target.addView(heading(album ? "ТРЕКИ" : hasPrimary ? "ПОПУЛЯРНЫЕ ТРЕКИ" : "С УЧАСТИЕМ ИСПОЛНИТЕЛЯ"));
        boolean featuredSection = !hasPrimary;
        int previousDisc = 0;
        for (int i = 0; i < tracks.size(); i++) {
            Track track = tracks.get(i);
            if (!album && !featuredSection && "featured".equals(track.artistRole)) {
                target.addView(heading("С УЧАСТИЕМ ИСПОЛНИТЕЛЯ")); featuredSection = true;
            }
            int disc = Math.max(1, track.discNumber);
            if (album && AlbumTrackPresentation.startsDisc(disc, previousDisc, multiDisc)) {
                target.addView(heading(AlbumTrackPresentation.discTitle(disc)));
            }
            previousDisc = disc;
            String number = album ? AlbumTrackPresentation.number(track.trackNumber, i + 1) : String.valueOf(i + 1);
            target.addView(row(track, i, number, likeButton.apply(track), downloadButton.apply(track), play));
        }
    }

    private View row(Track track, int position, String number, View like, View download, BiConsumer<Track, Integer> play) {
        LinearLayout row = new LinearLayout(context); row.setGravity(Gravity.CENTER_VERTICAL);
        TextView index = label(number, 13, Color.rgb(140, 144, 155)); index.setGravity(Gravity.CENTER);
        LinearLayout names = new LinearLayout(context); names.setOrientation(LinearLayout.VERTICAL);
        names.setBackgroundColor(Color.rgb(14, 16, 20));
        TextView title = label(track.title, 15, Color.WHITE);
        title.setSingleLine(true); title.setEllipsize(TextUtils.TruncateAt.END);
        names.addView(title);
        names.addView(label(track.artist + (track.year == null ? "" : " · " + track.year), 12, Color.rgb(167, 171, 182)));
        row.addView(index, new LinearLayout.LayoutParams(dp(34), dp(54)));
        row.addView(names, new LinearLayout.LayoutParams(0, dp(54), 1));
        row.addView(like, new LinearLayout.LayoutParams(dp(44), dp(44)));
        row.addView(download, new LinearLayout.LayoutParams(dp(44), dp(44)));
        row.setOnClickListener(view -> play.accept(track, position)); return row;
    }

    private TextView heading(String text) {
        TextView heading = label(text, 12, Color.rgb(145, 149, 160));
        heading.setPadding(dp(4), dp(14), 0, dp(8)); return heading;
    }
    private TextView label(String text, int size, int color) {
        TextView view = new TextView(context); view.setText(text); view.setTextSize(size); view.setTextColor(color); return view;
    }
    private int dp(int value) { return Math.round(value * context.getResources().getDisplayMetrics().density); }
}
