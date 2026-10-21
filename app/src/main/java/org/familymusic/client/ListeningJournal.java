package org.familymusic.client;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import org.json.JSONObject;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** Private app storage; preference I/O runs on one worker, pending writes coalesce. */
final class ListeningJournal implements AutoCloseable {
    private final Context context;
    // One process-wide worker also orders flush/reopen across service instances.
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final AtomicReference<String> pending=new AtomicReference<>();
    private final AtomicBoolean writing=new AtomicBoolean();
    private volatile boolean closed;

    ListeningJournal(Context context) { this.context=context.getApplicationContext(); }
    static String owner(String origin,String cookie) {
        try {
            byte[] digest=MessageDigest.getInstance("SHA-256").digest((origin+"\u0000"+cookie).getBytes(StandardCharsets.UTF_8));
            StringBuilder value=new StringBuilder(); for(byte part:digest)value.append(String.format(java.util.Locale.ROOT,"%02x",part&255));
            return value.toString();
        }catch(Exception error){throw new IllegalStateException(error);}
    }
    private SharedPreferences preferences() { return context.getSharedPreferences("listening_journal",Context.MODE_PRIVATE); }
    void load(String owner,Consumer<JSONObject> callback) {
        if(closed)return;
        IO.execute(()->{
            JSONObject result=null;
            try {
                String text=preferences().getString("journal","");
                if(text.length()<=131072&&!text.isEmpty()) {
                    JSONObject root=new JSONObject(text);
                    if(owner.equals(root.optString("owner")))result=root.optJSONObject("data");
                    else preferences().edit().clear().commit();
                }else if(!text.isEmpty())preferences().edit().clear().commit();
            }catch(Exception ignored){preferences().edit().clear().commit();}
            final JSONObject value=result; handler.post(()->{if(!closed)callback.accept(value);});
        });
    }
    void save(String owner,JSONObject value) {
        if(closed)return;
        try {
            String text=value.optBoolean("enabled")?new JSONObject().put("owner",owner).put("data",value).toString():"";
            pending.set(text.length()<=131072?text:""); scheduleWrite();
        }catch(Exception ignored){}
    }
    private synchronized void scheduleWrite() {
        if(closed)return;
        if(!writing.compareAndSet(false,true))return;
        IO.execute(()->{
            try {
                String text;
                while((text=pending.getAndSet(null))!=null) {
                    if(text.isEmpty())preferences().edit().clear().commit();
                    else preferences().edit().putString("journal",text).commit();
                }
            }finally {
                writing.set(false);
                // A save may race the last getAndSet. Drain on this same executor.
                if(pending.get()!=null&&!closed)scheduleWrite();
            }
        });
    }
    public synchronized void close() {
        if(closed)return;
        closed=true; handler.removeCallbacksAndMessages(null);
        // Fence the last save before a successor service opens the same journal.
        IO.execute(()->{String text=pending.getAndSet(null);if(text!=null){
            if(text.isEmpty())preferences().edit().clear().commit();else preferences().edit().putString("journal",text).commit();
        }});
    }
}
