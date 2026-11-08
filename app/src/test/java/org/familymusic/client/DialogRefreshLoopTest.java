package org.familymusic.client;

import android.app.Application;
import android.os.Looper;
import java.time.Duration;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class DialogRefreshLoopTest {
    private void advance(long millis) {
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis));
    }

    @Test public void manualAndApiRefreshDoNotMultiplyPeriodicChains() {
        int[] renders = {0};
        DialogRefreshLoop loop = new DialogRefreshLoop(() -> true);
        loop.start(() -> renders[0]++);
        loop.runNow(); loop.runNow();
        assertEquals(3, renders[0]);
        advance(1000); assertEquals(4, renders[0]);
        advance(1000); assertEquals(5, renders[0]);
        loop.close();
    }

    @Test public void delayedButtonRefreshReplacesExistingTimer() {
        int[] renders = {0};
        DialogRefreshLoop loop = new DialogRefreshLoop(() -> true);
        loop.start(() -> renders[0]++);
        loop.after(350); loop.after(350);
        advance(350); assertEquals(2, renders[0]);
        advance(650); assertEquals(2, renders[0]);
        advance(350); assertEquals(3, renders[0]);
        loop.close();
    }

    @Test public void closeRejectsLateResponsesAndPendingTicks() {
        int[] renders = {0};
        DialogRefreshLoop loop = new DialogRefreshLoop(() -> true);
        loop.start(() -> renders[0]++);
        loop.close(); loop.runNow(); loop.after(1); loop.start(() -> fail());
        advance(2000); assertEquals(1, renders[0]);
    }

    @Test public void hiddenDialogStopsRenderingUntilExplicitRefresh() {
        boolean[] visible = {true}; int[] renders = {0};
        DialogRefreshLoop loop = new DialogRefreshLoop(() -> visible[0]);
        loop.start(() -> renders[0]++);
        visible[0] = false; advance(2000); assertEquals(1, renders[0]);
        visible[0] = true; loop.runNow(); assertEquals(2, renders[0]);
        loop.close();
    }

    @Test public void closingDuringRenderDoesNotRearmTimer() {
        int[] renders = {0};
        DialogRefreshLoop loop = new DialogRefreshLoop(() -> true);
        loop.start(() -> { renders[0]++; loop.close(); });
        advance(2000); assertEquals(1, renders[0]);
    }
}
