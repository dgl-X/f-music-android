package org.familymusic.client;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.function.BiFunction;
import java.util.function.Function;

/** Playlist and track forms. The caller owns validation, requests and dialog lifecycle. */
final class EditorViews {
    private final Context context;
    private final BiFunction<String, Boolean, EditText> input;
    private final Function<String, Button> primaryButton, secondaryButton;

    EditorViews(Context context, BiFunction<String, Boolean, EditText> input,
            Function<String, Button> primaryButton, Function<String, Button> secondaryButton) {
        this.context = context;
        this.input = input;
        this.primaryButton = primaryButton;
        this.secondaryButton = secondaryButton;
    }

    static class Page {
        final LinearLayout screen;
        final Button close, save;

        Page(LinearLayout screen, Button close, Button save) {
            this.screen = screen;
            this.close = close;
            this.save = save;
        }
    }

    static final class Playlist extends Page {
        final EditText title;

        Playlist(Page page, EditText title) {
            super(page.screen, page.close, page.save);
            this.title = title;
        }
    }

    static final class Tags extends Page {
        final EditText title, artist, album, genre, year;

        Tags(Page page, EditText title, EditText artist, EditText album, EditText genre, EditText year) {
            super(page.screen, page.close, page.save);
            this.title = title;
            this.artist = artist;
            this.album = album;
            this.genre = genre;
            this.year = year;
        }
    }

    Playlist playlist(String heading, String initial) {
        Page page = page(heading, 20, 20);
        EditText title = input.apply("Название плейлиста", false);
        title.setText(initial);
        title.setSelectAllOnFocus(true);
        // Preserve the existing extra dp conversion of the top margin.
        page.screen.addView(title, margin(-1, dp(54), 0, dp(28), 0, 14));
        page.screen.addView(page.save, new LinearLayout.LayoutParams(-1, dp(52)));
        page.screen.addView(new View(context), new LinearLayout.LayoutParams(-1, 0, 1));
        return new Playlist(page, title);
    }

    Tags tags(Track track) {
        Page page = page("Метаданные", 18, 18);
        ScrollView scroll = new ScrollView(context);
        LinearLayout form = column();
        form.setPadding(0, dp(16), 0, dp(14));
        scroll.addView(form);
        EditText title = field("Название", track.title);
        EditText artist = field("Исполнитель", track.artist);
        EditText album = field("Альбом", track.album);
        EditText genre = field("Жанр", track.genre);
        EditText year = input.apply("Год", false);
        year.setInputType(InputType.TYPE_CLASS_NUMBER);
        year.setText(track.year == null ? "" : String.valueOf(track.year));
        form.addView(title, new LinearLayout.LayoutParams(-1, dp(50)));
        for (EditText field : new EditText[]{artist, album, genre, year}) {
            form.addView(field, margin(-1, dp(50), 0, 8, 0, 0));
        }
        page.screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        page.screen.addView(page.save, new LinearLayout.LayoutParams(-1, dp(52)));
        return new Tags(page, title, artist, album, genre, year);
    }

    private EditText field(String hint, String value) {
        EditText field = input.apply(hint, false);
        field.setText(value);
        return field;
    }

    private Page page(String title, int horizontalPadding, int bottomPadding) {
        LinearLayout screen = column();
        screen.setPadding(dp(horizontalPadding), dp(8), dp(horizontalPadding), dp(bottomPadding));
        LinearLayout top = new LinearLayout(context);
        top.setGravity(Gravity.CENTER_VERTICAL);
        Button close = secondaryButton.apply("‹");
        close.setTextSize(28);
        TextView heading = new TextView(context);
        heading.setText(title);
        heading.setTextSize(21);
        heading.setTextColor(Color.WHITE);
        heading.setTypeface(null, Typeface.BOLD);
        heading.setGravity(Gravity.CENTER);
        top.addView(close, new LinearLayout.LayoutParams(dp(52), dp(52)));
        top.addView(heading, new LinearLayout.LayoutParams(0, dp(52), 1));
        top.addView(new View(context), new LinearLayout.LayoutParams(dp(52), dp(52)));
        screen.addView(top);
        return new Page(screen, close, primaryButton.apply("Сохранить"));
    }

    private LinearLayout column() {
        LinearLayout view = new LinearLayout(context);
        view.setOrientation(LinearLayout.VERTICAL);
        view.setBackgroundColor(Color.rgb(14, 16, 20));
        return view;
    }

    private int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private LinearLayout.LayoutParams margin(int width, int height, int left, int top, int right, int bottom) {
        LinearLayout.LayoutParams value = new LinearLayout.LayoutParams(width, height);
        value.setMargins(dp(left), dp(top), dp(right), dp(bottom));
        return value;
    }
}
