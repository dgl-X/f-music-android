package org.familymusic.client;

import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;
import java.util.HashSet;
import java.util.Set;

final class TrackAdapter extends RecyclerView.Adapter<TrackAdapter.Holder> {
    interface Listener {
        void play(Track track, int position);
        void toggleLike(Track track, int position);
        void toggleOffline(Track track, int position);
        void managePlaylists(Track track, int position);
        void selectionChanged(int count);
    }

    private final Listener listener;
    private final ImageLoader images;
    private final OfflineStore offline;
    private final List<Track> tracks = new ArrayList<>();
    private final Set<String> downloading = new HashSet<>();
    private final Set<String> selected = new HashSet<>();
    private boolean selectionMode;
    private String playingId = "";
    private boolean playing;

    TrackAdapter(Listener listener, ImageLoader images, OfflineStore offline) { this.listener = listener; this.images = images; this.offline = offline; }
    void setTracks(List<Track> value) {
        tracks.clear();
        Set<String> ids = new HashSet<>();
        for (Track track : value) if (ids.add(track.id)) tracks.add(track);
        notifyDataSetChanged();
    }
    void appendTracks(List<Track> value) {
        int start = tracks.size();
        Set<String> ids = new HashSet<>();
        for (Track track : tracks) ids.add(track.id);
        for (Track track : value) if (ids.add(track.id)) tracks.add(track);
        int inserted = tracks.size() - start;
        if (inserted > 0) notifyItemRangeInserted(start, inserted);
    }
    List<Track> tracks() { return tracks; }
    void updateTrack(Track target, java.util.function.Consumer<Track> update) {
        for (int index = 0; index < tracks.size(); index++) {
            Track visible = tracks.get(index);
            if (visible.remote != target.remote || !visible.id.equals(target.id)) continue;
            if (target.remote && !visible.remoteRef.equals(target.remoteRef)) continue;
            update.accept(visible);
            notifyItemChanged(index);
            return;
        }
    }
    void setDownloading(String id, boolean value) { if (value) downloading.add(id); else downloading.remove(id); notifyDataSetChanged(); }
    void setSelectionMode(boolean value) { selectionMode = value; if (!value) selected.clear(); notifyDataSetChanged(); listener.selectionChanged(selected.size()); }
    boolean selectionMode() { return selectionMode; }
    List<Track> selectedTracks() { List<Track> result = new ArrayList<>(); for (Track track : tracks) if (selected.contains(track.id)) result.add(track); return result; }
    void setPlaying(String id, boolean value) {
        String nextId = id == null ? "" : id;
        if (playingId.equals(nextId) && playing == value) return;
        String previousId = playingId;
        playingId = nextId;
        playing = value;
        for (int index = 0; index < tracks.size(); index++) {
            String trackId = tracks.get(index).id;
            if (trackId.equals(previousId) || trackId.equals(nextId)) notifyItemChanged(index);
        }
    }

    @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LinearLayout row = new LinearLayout(parent.getContext());
        row.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        boolean compact = parent.getResources().getConfiguration().screenWidthDp < 360
                || parent.getResources().getConfiguration().fontScale > 1.25f;
        row.setOrientation(compact ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        LinearLayout main = compact ? new LinearLayout(parent.getContext()) : row;
        main.setGravity(Gravity.CENTER_VERTICAL);
        if (compact) row.addView(main, new LinearLayout.LayoutParams(-1, -2));
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(parent, 12), dp(parent, 7), dp(parent, 4), dp(parent, 7));
        ImageView cover = new ImageView(parent.getContext());
        cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable coverBackground = new GradientDrawable();
        coverBackground.setColor(parent.getContext().getColor(R.color.signal_raised)); coverBackground.setCornerRadius(dp(parent, 12));
        cover.setBackground(coverBackground); cover.setClipToOutline(true);
        main.addView(cover, new LinearLayout.LayoutParams(dp(parent, 48), dp(parent, 48)));
        LinearLayout labels = new LinearLayout(parent.getContext());
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.setPadding(dp(parent, 12), 0, dp(parent, 4), 0);
        TextView title = text(parent, "", 16, parent.getContext().getColor(R.color.signal_text));
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        TextView artist = text(parent, "", 12, parent.getContext().getColor(R.color.signal_muted));
        artist.setSingleLine(true);
        artist.setEllipsize(TextUtils.TruncateAt.END);
        labels.addView(title);
        labels.addView(artist);
        main.addView(labels, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        LinearLayout actions = new LinearLayout(parent.getContext());
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL | Gravity.RIGHT);
        TextView download = text(parent, "↓", 20, parent.getContext().getColor(R.color.signal_muted));
        download.setGravity(Gravity.CENTER);
        download.setContentDescription("Скачать трек");
        actions.addView(download, new LinearLayout.LayoutParams(dp(parent, 48), dp(parent, 54)));
        ImageView like = new ImageView(parent.getContext());
        LikeIcon.bind(like, false, like.getContext().getColor(R.color.signal_muted));
        like.setScaleType(ImageView.ScaleType.FIT_CENTER);
        like.setPadding(dp(parent, 8), dp(parent, 13), dp(parent, 8), dp(parent, 13));
        like.setContentDescription("Добавить в Мне нравится");
        LinearLayout.LayoutParams likeLayout = new LinearLayout.LayoutParams(dp(parent, 48), dp(parent, 54));
        actions.addView(like, likeLayout);
        TextView more = text(parent, "⋮", 23, parent.getContext().getColor(R.color.signal_muted)); more.setGravity(Gravity.CENTER); more.setContentDescription("Действия с треком"); actions.addView(more, new LinearLayout.LayoutParams(dp(parent, 48), dp(parent, 54)));
        row.addView(actions, new LinearLayout.LayoutParams(compact ? -1 : dp(parent, 144), dp(parent, 54)));
        return new Holder(row, cover, coverBackground, title, artist, download, like, more);
    }

    @Override public void onBindViewHolder(@NonNull Holder holder, int position) {
        Track track = tracks.get(position);
        holder.title.setText(TrackTitle.format(track.title, holder.title.getContext().getColor(R.color.signal_muted)));
        String details = track.album.isEmpty() ? track.artist : track.artist + " · " + track.album;
        if (track.playCount > 0) details += " · " + track.playCount + " просл.";
        if (track.remote && !track.sourceLabel.isEmpty()) details += " · " + track.sourceLabel;
        if (!track.streamAvailable) details += " · недоступна";
        holder.artist.setText(details);
        boolean current = !playingId.isEmpty() && playingId.equals(track.id);
        holder.title.setTextColor(holder.title.getContext().getColor(current && playing ? R.color.signal_accent : R.color.signal_text));
        holder.coverBackground.setColor(placeholderColor(holder, track));
        LikeIcon.bind(holder.like, track.liked, holder.like.getContext().getColor(R.color.signal_muted));
        boolean saved = offline.contains(track.id);
        boolean isDownloading = downloading.contains(track.id);
        holder.download.setText(isDownloading ? "…" : saved ? "✓" : "↓");
        holder.download.setContentDescription(isDownloading ? "Загрузка: " + track.title : saved ? "Удалить офлайн-копию: " + track.title : "Скачать: " + track.title);
        holder.like.setContentDescription((track.liked ? "Убрать из Мне нравится: " : "Добавить в Мне нравится: ") + track.title);
        holder.more.setContentDescription("Действия с треком: " + track.title);
        holder.itemView.setActivated(current);
        String localCover = offline.cover(track.id);
        images.load(localCover.isEmpty() ? track.coverUrl : localCover, holder.cover);
        if (selected.contains(track.id) || current) {
            GradientDrawable background = new GradientDrawable();
            background.setColor(holder.itemView.getContext().getColor(R.color.signal_selected));
            background.setCornerRadius(dp(holder.itemView, 12));
            holder.itemView.setBackground(background);
        } else holder.itemView.setBackgroundColor(Color.TRANSPARENT);
        holder.itemView.setAlpha(track.streamAvailable ? 1f : .55f);
        holder.actions.setVisibility(selectionMode ? View.INVISIBLE : View.VISIBLE);
        holder.itemView.setOnClickListener(view -> { if (selectionMode) toggleSelected(track.id); else listener.play(track, holder.getBindingAdapterPosition()); });
        holder.itemView.setOnLongClickListener(view -> { if (!selectionMode) { selectionMode = true; toggleSelected(track.id); } else toggleSelected(track.id); return true; });
        holder.download.setEnabled(track.streamAvailable);
        holder.download.setOnClickListener(view -> { if(track.streamAvailable)listener.toggleOffline(track, holder.getBindingAdapterPosition()); });
        holder.like.setOnClickListener(view -> listener.toggleLike(track, holder.getBindingAdapterPosition()));
        holder.more.setOnClickListener(view -> listener.managePlaylists(track, holder.getBindingAdapterPosition()));
    }

    @Override public int getItemCount() { return tracks.size(); }

    private void toggleSelected(String id) { if (!selected.add(id)) selected.remove(id); notifyDataSetChanged(); listener.selectionChanged(selected.size()); }

    static final class Holder extends RecyclerView.ViewHolder {
        final ImageView cover;
        final GradientDrawable coverBackground;
        final TextView title, artist, download, more;
        final ImageView like;
        final View actions;
        Holder(View item, ImageView cover, GradientDrawable coverBackground, TextView title, TextView artist, TextView download, ImageView like, TextView more) {
            super(item); this.cover = cover; this.coverBackground = coverBackground; this.title = title; this.artist = artist; this.download = download; this.like = like; this.more = more; this.actions = (View) like.getParent();
        }
    }

    private static int placeholderColor(Holder holder, Track track) {
        int[] colors = {R.color.signal_cover_1, R.color.signal_cover_2, R.color.signal_cover_3, R.color.signal_cover_4, R.color.signal_cover_5};
        String key = track.album.isEmpty() ? track.artist : track.album;
        return holder.itemView.getContext().getColor(colors[(key.hashCode() & Integer.MAX_VALUE) % colors.length]);
    }

    private static TextView text(ViewGroup parent, String value, int sp, int color) {
        TextView view = new TextView(parent.getContext());
        view.setText(value); view.setTextSize(sp); view.setTextColor(color);
        return view;
    }
    private static int dp(View parent, int value) { return Math.round(value * parent.getResources().getDisplayMetrics().density); }
}
