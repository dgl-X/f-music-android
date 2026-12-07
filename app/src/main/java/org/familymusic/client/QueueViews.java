package org.familymusic.client;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.media3.common.MediaItem;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;

/** Queue presentation; controller commands, remote model and dialog ownership remain with the caller. */
final class QueueViews {
    private final Context context;
    private final Function<String, Button> buttons, menuRows;
    QueueViews(Context context, Function<String, Button> buttons, Function<String, Button> menuRows) {
        this.context = context; this.buttons = buttons; this.menuRows = menuRows;
    }

    static final class Local {
        final LinearLayout screen;
        final Button close, shuffleAll, keep;
        Local(LinearLayout screen, Button close, Button shuffleAll, Button keep) {
            this.screen = screen; this.close = close; this.shuffleAll = shuffleAll; this.keep = keep;
        }
    }

    static final class Remote {
        final LinearLayout screen, content;
        final ScrollView scroll;
        final TextView stateLabel;
        final Button close, previous, next, current, refresh;
        Remote(LinearLayout screen, LinearLayout content, ScrollView scroll, TextView stateLabel,
                Button close, Button previous, Button next, Button current, Button refresh) {
            this.screen = screen; this.content = content; this.scroll = scroll; this.stateLabel = stateLabel;
            this.close = close; this.previous = previous; this.next = next; this.current = current; this.refresh = refresh;
        }
    }

    Local local(String source, int count, int currentIndex, IntFunction<MediaItem> items, IntConsumer select) {
        LinearLayout screen = column(); screen.setPadding(dp(16), dp(8), dp(16), dp(18));
        LinearLayout top = new LinearLayout(context); top.setGravity(Gravity.CENTER_VERTICAL);
        Button close = buttons.apply("‹"); close.setTextSize(28);
        TextView heading = label(source + " · " + count, 20, context.getColor(R.color.signal_text)); heading.setTypeface(null, android.graphics.Typeface.BOLD); heading.setGravity(Gravity.CENTER);
        ScreenHeader.bind(top, close, heading, null); screen.addView(top);
        ScrollView scroll = new ScrollView(context); LinearLayout content = new LinearLayout(context); content.setOrientation(LinearLayout.VERTICAL); content.setPadding(0, dp(10), 0, dp(10)); scroll.addView(content);
        for (int i = 0; i < count; i++) {
            MediaItem item = items.apply(i); CharSequence title = item.mediaMetadata.title, artist = item.mediaMetadata.artist;
            String text = (i == currentIndex ? "▶   " : "") + (title == null ? "Без названия" : title) + (artist == null ? "" : "\n" + artist);
            Button row = menuRows.apply(text); row.setGravity(Gravity.START | Gravity.CENTER_VERTICAL); row.setMaxLines(4); row.setTextSize(14);
            row.setMinHeight(dp(58));
            if (i == currentIndex) row.setBackground(round(context.getColor(R.color.signal_selected), 14));
            int index = i; row.setOnClickListener(view -> select.accept(index)); content.addView(row, margin(-1, -2, 0, 0, 0, 7));
        }
        if (count == 0) {
            TextView empty = label("Очередь пока пуста. Выберите трек в библиотеке — здесь появится продолжение.",
                    16, context.getColor(R.color.signal_muted));
            empty.setPadding(dp(12), dp(28), dp(12), dp(28));
            content.addView(empty);
        }
        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        Button shuffleAll = buttons.apply("Перемешать все треки"); shuffleAll.setMinHeight(dp(48)); screen.addView(shuffleAll, margin(-1, -2, 0, 0, 0, 8));
        Button keep = buttons.apply("Оставить только текущий трек"); keep.setMinHeight(dp(48)); screen.addView(keep, new LinearLayout.LayoutParams(-1, -2));
        return new Local(screen, close, shuffleAll, keep);
    }

    Remote remote() {
        LinearLayout screen=column();screen.setPadding(dp(16),dp(8),dp(16),dp(18));
        Button close=buttons.apply("‹");
        TextView title=label("Очередь",24,context.getColor(R.color.signal_text));
        LinearLayout header = new LinearLayout(context);
        ScreenHeader.bind(header, close, title, null);
        screen.addView(header);
        TextView hint=label("С другого устройства. Управляйте музыкой в плеере.",13,context.getColor(R.color.signal_muted));screen.addView(hint,margin(-1,-2,0,8,0,8));
        ScrollView scroll=new ScrollView(context);LinearLayout content=column();scroll.addView(content);
        screen.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        TextView stateLabel=label("",13,context.getColor(R.color.signal_muted));screen.addView(stateLabel);
        LinearLayout navigation=new LinearLayout(context);
        Button previous=buttons.apply("Назад"),next=buttons.apply("Далее");
        previous.setContentDescription("Предыдущие треки очереди");
        next.setContentDescription("Следующие треки очереди");
        navigation.setGravity(Gravity.CENTER_VERTICAL);
        previous.setMinHeight(dp(48)); next.setMinHeight(dp(48));
        navigation.addView(previous,new LinearLayout.LayoutParams(0,-2,1));
        navigation.addView(next,margin(0,-2,8,0,0,0,1));screen.addView(navigation);
        LinearLayout tools=new LinearLayout(context);
        Button current=buttons.apply("К текущему"),refresh=buttons.apply("Обновить");
        current.setMinHeight(dp(48)); refresh.setMinHeight(dp(48));
        tools.addView(current,new LinearLayout.LayoutParams(0,-2,1));
        tools.addView(refresh,margin(0,-2,8,0,0,0,1));screen.addView(tools,margin(-1,-2,0,8,0,0));
        return new Remote(screen, content, scroll, stateLabel, close, previous, next, current, refresh);
    }

    void bindRemote(Remote ui, ConnectRemoteQueue.Page page) {
        ui.content.removeAllViews();
        for (int index = 0; index < page.rows.size(); index++) {
            ConnectRemoteQueue.Row item = page.rows.get(index);
            String text = (item.current ? "▶   " : "") + (page.offset + index + 1) + ". " + item.title
                    + (item.artist.isEmpty() ? "" : "\n" + item.artist);
            TextView row = label(text, 14, context.getColor(R.color.signal_text));
            row.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            row.setMaxLines(4);
            row.setEllipsize(android.text.TextUtils.TruncateAt.END);
            row.setMinHeight(dp(58));
            row.setPadding(dp(12), dp(8), dp(12), dp(8));
            row.setBackground(round(context.getColor(item.current ? R.color.signal_selected : R.color.signal_surface), 14));
            ui.content.addView(row, margin(-1, -2, 0, 0, 0, 7));
        }
        String status = !page.error.isEmpty() ? page.error : page.total == 0 ? "Очередь пуста"
                : (page.offset + 1) + "–" + (page.offset + page.rows.size()) + " из " + page.total
                        + (page.loading ? " · загружаем…" : "");
        ui.stateLabel.setText(status);
        ui.previous.setEnabled(page.offset > 0);
        ui.next.setEnabled(page.offset + page.rows.size() < page.total);
    }

    private LinearLayout column() { LinearLayout view = new LinearLayout(context); view.setOrientation(LinearLayout.VERTICAL); view.setBackgroundColor(context.getColor(R.color.signal_background)); return view; }
    private TextView label(String text, int sp, int color) { TextView view = new TextView(context); view.setText(text); view.setTextSize(sp); view.setTextColor(color); view.setGravity(Gravity.CENTER_VERTICAL); return view; }
    private GradientDrawable round(int color, int radiusDp) { GradientDrawable value = new GradientDrawable(); value.setColor(color); value.setCornerRadius(dp(radiusDp)); return value; }
    private int dp(int value) { return Math.round(value * context.getResources().getDisplayMetrics().density); }
    private LinearLayout.LayoutParams margin(int width, int height, int left, int top, int right, int bottom) { return margin(width, height, left, top, right, bottom, 0); }
    private LinearLayout.LayoutParams margin(int width, int height, int left, int top, int right, int bottom, float weight) { LinearLayout.LayoutParams value = new LinearLayout.LayoutParams(width, height, weight); value.setMargins(dp(left), dp(top), dp(right), dp(bottom)); return value; }
}
