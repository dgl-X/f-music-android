package org.familymusic.client;

import android.app.Activity;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import org.json.JSONArray;
import org.json.JSONObject;

/** Three native destinations. Data and playback are owned by LibrarySection and the service. */
final class NavigationHubViews extends MusicUi {
    final ScrollView screen;
    private final LinearLayout content;
    private final Consumer<String> route;
    private final Consumer<String> search;
    private final java.util.Map<String, LinearLayout> homeShelves = new java.util.HashMap<>();
    private final java.util.List<ImageView> homeCovers = new java.util.ArrayList<>();

    NavigationHubViews(Activity activity, Consumer<String> route, Consumer<String> search) {
        super(activity);
        this.route = route;
        this.search = search;
        screen = new ScrollView(activity);
        screen.setFillViewport(true);
        content = column();
        content.setPadding(dp(16), dp(12), dp(16), dp(24));
        screen.addView(content);
    }

    void show(String destination) {
        content.removeAllViews();
        screen.scrollTo(0, 0);
        switch (destination) {
            case "listen": listen(); break;
            case "search": search(); break;
            default: library();
        }
    }

    private void listen() {
        homeShelves.clear(); homeCovers.clear();
        LinearLayout hero = column();
        hero.setPadding(dp(20), dp(24), dp(20), dp(24));
        hero.setBackground(round(activity.getColor(R.color.signal_surface), 24));
        LinearLayout top = new LinearLayout(activity); top.setGravity(Gravity.CENTER_VERTICAL);
        top.setFocusable(true);
        top.setContentDescription("Открыть мою волну");
        top.setOnClickListener(v -> route.accept("wave"));
        LinearLayout copy = column(); copy.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        copy.addView(title("Моя волна", 34));
        TextView subtitle = label("Ваша музыка — в новом порядке и под ваше настроение.", 14, activity.getColor(R.color.signal_muted));
        subtitle.setPadding(0, dp(8), dp(12), 0); copy.addView(subtitle);
        top.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
        android.widget.FrameLayout collage = new android.widget.FrameLayout(activity);
        for (int i = 0; i < 2; i++) {
            ImageView image = new ImageView(activity);
            image.setImageResource(R.drawable.ic_music_note); image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setBackground(round(activity.getColor(R.color.signal_raised), 12)); image.setClipToOutline(true);
            image.setRotation(i == 0 ? -12 : 12);
            image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(dp(72), dp(72));
            lp.leftMargin = dp(i * 16); lp.topMargin = dp(i * 42);
            collage.addView(image, lp); homeCovers.add(image);
        }
        if (activity.getResources().getConfiguration().screenWidthDp < 360
                || activity.getResources().getConfiguration().fontScale > 1.25f) collage.setVisibility(View.GONE);
        top.addView(collage, new LinearLayout.LayoutParams(dp(96), dp(126))); hero.addView(top);
        Button start = button("▶  Слушать"); start.setMinHeight(dp(50)); start.setMinWidth(dp(145));
        start.setOnClickListener(v -> route.accept("wave-play"));
        hero.addView(start, margin(-2, -2, 0, 20, 0, 0));
        content.addView(hero, margin(-1, -2, 0, 0, 0, 24));
        for (String key : new String[]{"history", "library"}) {
            TextView heading = title(key.equals("history") ? "Недавно слушали" : "Из библиотеки", 23);
            content.addView(heading, margin(-1, -2, 0, 0, 0, 12));
            LinearLayout shelf = column(); homeShelves.put(key, shelf);
            shelf.addView(label("Загружаем музыку…", 14, activity.getColor(R.color.signal_muted)));
            content.addView(shelf, margin(-1, -2, 0, 0, 0, 24));
        }
        row("Открытия", "Новая музыка за пределами библиотеки", R.drawable.ic_nav_listen, "discoveries");
        row("Для вас", "Персональные подборки", R.drawable.ic_nav_tracks, "recommendations");
    }

    void homeShelf(String key, JSONObject data, BiConsumer<String, ImageView> images, RecommendationsViews.Play play) {
        LinearLayout shelf = homeShelves.get(key);
        if (shelf == null) return;
        shelf.removeAllViews();
        java.util.List<Track> tracks = new java.util.ArrayList<>();
        JSONArray items = data.optJSONArray("items");
        for (int i = 0; items != null && i < Math.min(12, items.length()); i++) {
            JSONObject item = items.optJSONObject(i); if (item != null) tracks.add(new Track(item));
        }
        if (tracks.isEmpty()) {
            shelf.addView(label(key.equals("history") ? "Здесь появится музыка, которую вы слушали."
                    : "Добавьте музыку — здесь появятся ваши треки.", 15, activity.getColor(R.color.signal_muted)));
            return;
        }
        if (key.equals("library")) {
            java.util.LinkedHashSet<String> covers = new java.util.LinkedHashSet<>();
            for (Track track : tracks) if (!track.coverUrl.isEmpty()) covers.add(track.coverUrl);
            int i = 0; for (String cover : covers) { if (i >= homeCovers.size()) break; images.accept(cover, homeCovers.get(i++)); }
        }
        android.widget.HorizontalScrollView scroll = new android.widget.HorizontalScrollView(activity);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(activity);
        for (int i = 0; i < tracks.size(); i++) {
            Track track = tracks.get(i); final int index = i;
            LinearLayout card = column(); card.setBackgroundColor(android.graphics.Color.TRANSPARENT);
            ImageView cover = new ImageView(activity); cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
            cover.setImageResource(R.drawable.ic_music_note);
            cover.setBackground(round(activity.getColor(R.color.signal_surface), 14)); cover.setClipToOutline(true);
            cover.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            if (!track.coverUrl.isEmpty()) images.accept(track.coverUrl, cover);
            card.addView(cover, new LinearLayout.LayoutParams(dp(140), dp(140)));
            TextView name = title(track.title, 14); name.setMaxLines(2); name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            card.addView(name, margin(-1, -2, 0, 10, 0, 4));
            TextView artist = label(track.artist, 12, activity.getColor(R.color.signal_muted));
            artist.setMaxLines(2); artist.setEllipsize(android.text.TextUtils.TruncateAt.END); card.addView(artist);
            card.setFocusable(true); card.setOnClickListener(v -> play.play(tracks, index, key.equals("history") ? "Недавно слушали" : "Из библиотеки"));
            row.addView(card, margin(dp(140), -2, 0, 0, 14, 0));
        }
        scroll.addView(row); shelf.addView(scroll);
    }

    void homeShelfFailed(String key, String message, Runnable retry) {
        LinearLayout shelf = homeShelves.get(key); if (shelf == null) return;
        shelf.removeAllViews(); shelf.addView(label(message, 14, activity.getColor(R.color.signal_muted)));
        Button button = smallButton("Повторить"); button.setOnClickListener(v -> retry.run());
        shelf.addView(button, margin(-1, -2, 0, 8, 0, 0));
    }

    private void library() {
        TextView intro = label("Всё, что вы собрали", 15, activity.getColor(R.color.signal_muted));
        content.addView(intro, margin(-1, -2, 0, 0, 0, 16));
        row("Мне нравится", "Любимые треки", R.drawable.ic_player_heart_filled, "liked");
        row("Все треки", "Общая музыкальная библиотека", R.drawable.ic_nav_tracks, "all");
        content.addView(title("Коллекция", 22), margin(-1, -2, 0, 20, 0, 12));
        row("Альбомы", "Релизы и полные альбомы", R.drawable.ic_nav_album, "albums");
        row("Исполнители", "Музыка по артистам", R.drawable.ic_nav_listen, "artists");
        row("Плейлисты", "Ваши подборки", R.drawable.ic_nav_playlist, "playlists");
        content.addView(title("На устройстве и сервере", 22), margin(-1, -2, 0, 20, 0, 12));
        row("Офлайн", "Музыка без интернета", R.drawable.ic_nav_download, "downloaded");
        row("История", "Недавно прослушанное", R.drawable.ic_nav_history, "history");
        row("Загрузить музыку", "Добавить свои аудиофайлы", R.drawable.ic_nav_tracks, "upload");
        row("Мои загрузки", "Статус обработки файлов", R.drawable.ic_nav_download, "uploads");
    }

    private void search() {
        TextView intro = label("Что хочется послушать?", 23, activity.getColor(R.color.signal_text));
        intro.setTypeface(null, Typeface.BOLD);
        content.addView(intro, margin(-1, -2, 0, 4, 0, 16));
        EditText query = input("Трек, исполнитель или альбом", false);
        query.setSingleLine(true);
        query.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        query.setContentDescription("Поисковый запрос");
        query.setBackground(round(activity.getColor(R.color.signal_surface), 16));
        content.addView(query, new LinearLayout.LayoutParams(-1, dp(56)));
        Runnable submit = () -> {
            String value = query.getText().toString().trim();
            if (value.isEmpty()) { query.requestFocus(); return; }
            android.view.inputmethod.InputMethodManager keyboard = (android.view.inputmethod.InputMethodManager)
                    activity.getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
            if (keyboard != null) keyboard.hideSoftInputFromWindow(query.getWindowToken(), 0);
            search.accept(value);
        };
        query.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH) return false;
            submit.run(); return true;
        });
        Button find = button("Найти в библиотеке");
        find.setOnClickListener(v -> submit.run());
        content.addView(find, margin(-1, -2, 0, 12, 0, 24));
        row("Альбомы и исполнители", "Поиск по музыкальному каталогу", R.drawable.ic_nav_album, "albums");
        row("Внешние источники", "Поиск, прослушивание и добавление", R.drawable.ic_nav_search, "external");
        TextView hint = label("Музыка из внешнего источника станет локальной после добавления в библиотеку.",
                14, activity.getColor(R.color.signal_muted));
        content.addView(hint, margin(-1, -2, 4, 16, 4, 0));
    }

    private void row(String name, String detail, int drawable, String target) {
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(14), dp(12), dp(14));
        row.setMinimumHeight(dp(80));
        row.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(activity.getColor(R.color.signal_selected)),
                round(activity.getColor(R.color.signal_surface), 18), null));
        ImageView icon = new ImageView(activity);
        icon.setImageResource(drawable);
        icon.setColorFilter(activity.getColor(target.equals("liked") || target.equals("wave")
                ? R.color.signal_accent : R.color.signal_muted));
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(icon, margin(dp(28), dp(28), 0, 0, 14, 0));
        LinearLayout info = column();
        info.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        info.addView(title(name, 17));
        TextView subtitle = label(detail, 13, activity.getColor(R.color.signal_muted));
        subtitle.setPadding(0, dp(4), 0, 0);
        info.addView(subtitle);
        row.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
        TextView chevron = label("›", 24, activity.getColor(R.color.signal_muted));
        chevron.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 24);
        chevron.setGravity(Gravity.CENTER);
        chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(chevron, new LinearLayout.LayoutParams(dp(24), dp(32)));
        row.setFocusable(true);
        row.setOnClickListener(v -> route.accept(target));
        content.addView(row, margin(-1, -2, 0, 0, 0, 8));
    }

    private TextView title(String text, int size) {
        TextView view = label(text, size, activity.getColor(R.color.signal_text));
        view.setTypeface(null, Typeface.BOLD);
        return view;
    }
}
