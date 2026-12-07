package org.familymusic.client;

import android.content.Context;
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
        target.addView(heading(album ? "Треки" : hasPrimary ? "Популярные треки" : "С участием исполнителя"));
        boolean featuredSection = !hasPrimary;
        int previousDisc = 0;
        for (int i = 0; i < tracks.size(); i++) {
            Track track = tracks.get(i);
            if (!album && !featuredSection && "featured".equals(track.artistRole)) {
                target.addView(heading("С участием исполнителя")); featuredSection = true;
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
        row.setMinimumHeight(dp(72));
        row.setPadding(0, dp(8), 0, dp(8));
        row.setFocusable(true);
        row.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(context.getColor(R.color.signal_selected)), null, null));
        TextView index = label(number, 13, context.getColor(R.color.signal_muted)); index.setGravity(Gravity.CENTER);
        LinearLayout names = new LinearLayout(context); names.setOrientation(LinearLayout.VERTICAL);
        TextView title = label("", 15, context.getColor(R.color.signal_text));
        title.setText(TrackTitle.format(track.title, context.getColor(R.color.signal_muted)));
        title.setMaxLines(2); title.setTypeface(null, android.graphics.Typeface.BOLD); title.setEllipsize(TextUtils.TruncateAt.END);
        names.addView(title);
        TextView artist = label(track.artist + (track.year == null ? "" : " · " + track.year), 12, context.getColor(R.color.signal_muted));
        artist.setSingleLine(true);
        artist.setEllipsize(TextUtils.TruncateAt.END);
        artist.setPadding(0, dp(4), 0, 0);
        names.addView(artist);
        index.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(index, new LinearLayout.LayoutParams(dp(28), dp(54)));
        row.addView(names, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams likeSize = new LinearLayout.LayoutParams(dp(48), dp(48));
        likeSize.setMarginStart(dp(8));
        row.addView(like, likeSize);
        row.addView(download, new LinearLayout.LayoutParams(dp(48), dp(48)));
        row.setOnClickListener(view -> play.accept(track, position)); return row;
    }

    private TextView heading(String text) {
        TextView heading = label(text, 18, context.getColor(R.color.signal_text));
        heading.setTypeface(null, android.graphics.Typeface.BOLD);
        heading.setPadding(dp(4), dp(14), 0, dp(8)); return heading;
    }
    private TextView label(String text, int size, int color) {
        TextView view = new TextView(context); view.setText(text); view.setTextSize(size); view.setTextColor(color); return view;
    }
    private int dp(int value) { return Math.round(value * context.getResources().getDisplayMetrics().density); }
}
