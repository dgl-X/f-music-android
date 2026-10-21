package org.familymusic.client;

import android.app.Application;
import android.content.Context;
import android.os.Looper;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class ListeningJournalTest {
    private JSONObject load(ListeningJournal journal,String owner) throws Exception {
        AtomicBoolean done=new AtomicBoolean(); AtomicReference<JSONObject> result=new AtomicReference<>();
        journal.load(owner,value->{result.set(value);done.set(true);});
        long deadline=System.nanoTime()+3000000000L;
        while(!done.get()&&System.nanoTime()<deadline){Shadows.shadowOf(Looper.getMainLooper()).idle();Thread.sleep(5);}
        assertTrue("journal I/O completed",done.get());return result.get();
    }
    @Test public void restartKeepsPrivateDataButDifferentSessionClearsIt() throws Exception {
        Context context=RuntimeEnvironment.getApplication();
        context.getSharedPreferences("listening_journal",Context.MODE_PRIVATE).edit().clear().commit();
        String owner=ListeningJournal.owner("https://music.example.com","session-token");
        ListeningJournal first=new ListeningJournal(context);
        first.save(owner,new JSONObject().put("enabled",true).put("generation",3));
        assertEquals(3,load(first,owner).getInt("generation"));first.close();
        String stored=context.getSharedPreferences("listening_journal",Context.MODE_PRIVATE).getString("journal","");
        assertFalse(stored.contains("session-token")); assertFalse(stored.contains("music.example.com"));
        ListeningJournal second=new ListeningJournal(context);
        assertEquals(3,load(second,owner).getInt("generation"));
        assertNull(load(second,ListeningJournal.owner("https://music.example.com","other-token")));
        assertNull(load(second,owner));second.close();
    }
    @Test public void lastWriteWinsAndDisabledConsentRemovesData() throws Exception {
        Context context=RuntimeEnvironment.getApplication(); ListeningJournal journal=new ListeningJournal(context);
        for(int i=0;i<100;i++)journal.save("owner",new JSONObject().put("enabled",true).put("counter",i));
        assertEquals(99,load(journal,"owner").getInt("counter"));
        journal.save("owner",new JSONObject().put("enabled",false));
        assertNull(load(journal,"owner"));journal.close();journal.close();
    }
    @Test public void corruptedJournalIsDiscarded() throws Exception {
        Context context=RuntimeEnvironment.getApplication();
        context.getSharedPreferences("listening_journal",Context.MODE_PRIVATE).edit().putString("journal","{broken").commit();
        ListeningJournal journal=new ListeningJournal(context);assertNull(load(journal,"owner"));journal.close();
        assertNotEquals(ListeningJournal.owner("https://one.example.com","token"),ListeningJournal.owner("https://two.example.com","token"));
    }
    @Test public void serviceRestartOrdersFinalFlushBeforeNextLoad() throws Exception {
        Context context=RuntimeEnvironment.getApplication();
        for(int i=0;i<10;i++) {
            ListeningJournal first=new ListeningJournal(context);
            first.save("restart-owner",new JSONObject().put("enabled",true).put("counter",i));
            first.close();
            ListeningJournal second=new ListeningJournal(context);
            assertEquals(i,load(second,"restart-owner").getInt("counter"));second.close();
        }
    }
}
