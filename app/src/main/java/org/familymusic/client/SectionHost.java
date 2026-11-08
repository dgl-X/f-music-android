package org.familymusic.client;

import android.app.Dialog;
import androidx.activity.result.ActivityResultLauncher;
import java.util.concurrent.ExecutorService;

/** Composition-root services and lifecycle ports shared by domain sections. UI-thread only. */
interface SectionHost {
    ApiClient api();
    ImageLoader images();
    OfflineStore offline();
    AppSettings settings();
    SmartCacheCatalog smartCacheCatalog();
    ExecutorService catalogExecutor();
    boolean uiAlive();
    boolean showingLogin();
    void showingLogin(boolean value);
    void authenticationFailed();
    void resetImages();
    TrackAdapter.Listener trackListener();
    ActivityResultLauncher<String[]> audioPicker();
    void registerReadDialog(Dialog dialog);
    void unregisterReadDialog(Dialog dialog);
    LibrarySection librarySection();
    PlaybackSection playbackSection();
    ConnectSection connectSection();
}
