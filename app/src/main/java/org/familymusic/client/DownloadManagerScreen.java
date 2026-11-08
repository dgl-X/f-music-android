package org.familymusic.client;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.SharedPreferences;
import android.net.Uri;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.LinearLayout;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import org.json.JSONArray;
import org.json.JSONObject;

/** Download UI lifecycle. Stores and long-lived service work remain outside this screen. */
final class DownloadManagerScreen implements AutoCloseable {
    interface Data {
        SharedPreferences uploadState();
        SharedPreferences likedState();
        JSONArray tasks();
        List<Track> saved();
    }
    interface Actions {
        void pauseDownload(Track track);
        void resumeDownload(Track track);
        void removeSaved(Track track);
        void pauseOrResumeUpload(boolean stopped);
        void cancelUpload(Uri uri);
        void downloadLiked();
    }
    interface HistoryReader { ApiRequest read(ApiClient.Callback callback); }
    private final Activity activity;
    private final DownloadManagerViews views;
    private final UploadBatchViews uploadViews;
    private final Data data;
    private final Actions actions;
    private final HistoryReader historyReader;
    private final BooleanSupplier owner;
    private final Consumer<View> insets;
    private final Consumer<String> notice;
    private final Runnable back;
    private final Set<Dialog> confirmations = new HashSet<>();
    private final int[] uploadPage = {0};
    private Dialog dialog;
    private DialogRefreshLoop refresh;
    private ApiRequest historyRequest;
    private JSONArray history = new JSONArray();
    private boolean closed;

    DownloadManagerScreen(Activity activity, Function<String, Button> buttons, Function<String, Button> menuRows,
            Data data, Actions actions, HistoryReader historyReader, BooleanSupplier owner,
            Consumer<View> insets, Consumer<String> notice, Runnable back) {
        this.activity = activity; this.views = new DownloadManagerViews(activity, buttons);
        this.uploadViews = new UploadBatchViews(activity, buttons, menuRows, views::note);
        this.data = data; this.actions = actions; this.historyReader = historyReader;
        this.owner = owner; this.insets = insets; this.notice = notice; this.back = back;
    }

    void show() {
        if (!active()) return;
        closeWindow(); history = new JSONArray(); uploadPage[0] = 0;
        Dialog shown = new Dialog(activity); dialog = shown;
        shown.requestWindowFeature(Window.FEATURE_NO_TITLE);
        DownloadManagerViews.Page page = views.shell();
        page.close.setOnClickListener(view -> returnBack());
        shown.setOnCancelListener(ignored -> returnBack());
        shown.setContentView(page.screen);
        shown.setOnDismissListener(ignored -> { if (dialog == shown) closeWindow(); });
        shown.show();
        if (shown.getWindow() != null) {
            shown.getWindow().setLayout(-1, -1); shown.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }
        insets.accept(page.screen);
        refresh = new DialogRefreshLoop(this::current);
        refresh.start(() -> render(page.content));
        historyRequest = historyReader.read(new ApiClient.Callback() {
            @Override public void success(JSONObject json) { activity.runOnUiThread(() -> {
                if (dialog != shown || !current()) return;
                JSONArray items = json.optJSONArray("items"); history = items == null ? new JSONArray() : items;
                refresh.runNow();
            }); }
            @Override public void failure(String message) { /* Live local progress remains available. */ }
        });
    }

    private void render(LinearLayout content) {
        if (!current()) return;
        content.removeAllViews();
        content.addView(views.sectionTitle("ЗАГРУЗКА НА СЕРВЕР"));
        uploadViews.append(content, data.uploadState(), uploadPage, () -> { if (current()) refresh.runNow(); }, new UploadBatchViews.Actions() {
            @Override public void pauseOrResume(boolean stopped) { if (current()) actions.pauseOrResumeUpload(stopped); }
            @Override public void remove(Uri uri) { if (current()) actions.cancelUpload(uri); }
            @Override public void cancelAll() { if (current()) confirmCancelUploads(); }
        });
        views.summaries(content, history, data.likedState());
        content.addView(views.sectionTitle("СКАЧИВАЕТСЯ НА УСТРОЙСТВО"));
        JSONArray tasks = data.tasks();
        if (tasks.length() == 0) content.addView(views.note("Нет активных или неудачных скачиваний"));
        views.tasks(content, tasks, (track, downloading) -> {
            if (!current()) return;
            if (downloading) actions.pauseDownload(track); else actions.resumeDownload(track);
            refresh.after(350);
        });
        content.addView(views.sectionTitle("ДОСТУПНО БЕЗ ИНТЕРНЕТА"));
        List<Track> saved = data.saved();
        if (saved.isEmpty()) content.addView(views.note("Сохранённых треков пока нет"));
        views.saved(content, saved, track -> {
            if (!current()) return;
            actions.removeSaved(track); refresh.runNow();
        });
    }

    private void confirmCancelUploads() {
        track(new AlertDialog.Builder(activity).setTitle("Отменить оставшиеся загрузки?")
                .setMessage("Готовые треки на сервере и исходные файлы останутся. Текущий запрос может успеть завершиться.")
                .setNegativeButton("Нет", null).setPositiveButton("Отменить очередь", (ignored, which) -> {
                    if (current()) actions.cancelUpload(null);
                }).create());
    }

    void confirmDownloadLiked() {
        if (!active()) return;
        track(new AlertDialog.Builder(activity).setTitle("Скачать всё из «Мне нравится»?")
                .setMessage("Уже сохранённые треки повторно скачиваться не будут. Будет использовано качество из настроек скачивания.")
                .setNegativeButton("Отмена", (ignored, which) -> returnBack())
                .setPositiveButton("Скачать", (ignored, which) -> {
                    if (!active()) return;
                    actions.downloadLiked(); notice.accept("Скачивание понравившихся началось"); returnBack();
                }).create());
    }

    static String likedSummary(SharedPreferences state) {
        if (state.getString("status", "").equals("active"))
            return state.getInt("progress", 0) + "% · " + state.getString("message", "Скачивание…");
        return state.getString("message", "Сохранить всю коллекцию одной кнопкой");
    }

    private void track(AlertDialog shown) {
        confirmations.add(shown); shown.setOnDismissListener(ignored -> confirmations.remove(shown)); shown.show();
    }
    private boolean active() { return !closed && owner.getAsBoolean() && !activity.isFinishing() && !activity.isDestroyed(); }
    private boolean current() { return active() && dialog != null && dialog.isShowing(); }
    private void returnBack() { if (!active()) return; close(); back.run(); }
    private void closeWindow() {
        Dialog previous = dialog; dialog = null;
        if (refresh != null) { refresh.close(); refresh = null; }
        if (historyRequest != null) { historyRequest.cancel(ApiRequest.Reason.OWNER_CLOSED); historyRequest = null; }
        for (Dialog confirmation : new ArrayList<>(confirmations)) confirmation.dismiss();
        if (previous != null) previous.dismiss();
    }
    @Override public void close() { closed = true; closeWindow(); }
}
