package org.familymusic.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import org.json.JSONObject;

/** Main-thread owner of settings requests. Never retries a mutation automatically. */
final class SettingsRequests implements AutoCloseable {
    interface Transport { ApiRequest request(String method,String path,JSONObject body,ApiClient.Callback callback); }
    private final Transport transport;
    private final Consumer<Runnable> dispatch;
    private final BooleanSupplier sessionValid;
    private final ArrayDeque<Runnable> deferred=new ArrayDeque<>();
    private long revision;
    private boolean active,closed,writing,needsRefresh;
    private final Set<ApiRequest> reads=new HashSet<>();

    SettingsRequests(Transport transport,Consumer<Runnable> dispatch,BooleanSupplier sessionValid){
        this.transport=transport;this.dispatch=dispatch;this.sessionValid=sessionValid;
    }
    void resume(){
        if(closed)return;active=true;
        while(active&&!closed&&!deferred.isEmpty())deferred.removeFirst().run();
    }
    void pause(){active=false;}
    boolean active(){return active&&!closed;}
    void invalidate(){invalidate(ApiRequest.Reason.SUPERSEDED);}
    private void invalidate(ApiRequest.Reason reason){revision++;deferred.clear();for(ApiRequest request:new ArrayList<>(reads))request.cancel(reason);reads.clear();}
    private boolean valid(long token){return !closed&&revision==token&&sessionValid.getAsBoolean();}
    private void deliver(long token,Runnable callback){
        if(!valid(token))return;
        if(active)callback.run();else deferred.addLast(()->{if(valid(token))callback.run();});
    }
    void whenActive(Runnable callback){deliver(revision,callback);}
    boolean request(String method,String path,JSONObject body,ApiClient.Callback callback){
        if(closed||!sessionValid.getAsBoolean())return false;
        final long token=revision;
        final boolean mutation=!method.equals("GET")&&!method.equals("HEAD");
        if(mutation&&!active){deliver(token,()->callback.failure(0,"Экран неактивен. Действие не отправлено."));return false;}
        if(mutation&&writing){deliver(token,()->callback.failure(0,"Дождись завершения предыдущего действия."));return false;}
        if(mutation&&needsRefresh){deliver(token,()->callback.failure(0,"Сначала обнови данные: результат предыдущего действия не подтверждён."));return false;}
        if(mutation)writing=true;
        // A request created during onCreate starts only after the screen becomes visible.
        deliver(token,()->{
          ApiRequest[] handle=new ApiRequest[1];boolean[] finished={false};
          handle[0]=transport.request(method,path,body,new ApiClient.Callback(){
            private boolean completed;
            private void complete(Runnable result,boolean uncertain,boolean readSucceeded){dispatch.accept(()->{
                if(completed)return;completed=true;finished[0]=true;reads.remove(handle[0]);if(mutation)writing=false;
                if(uncertain)needsRefresh=true;
                if(readSucceeded&&valid(token)&&!path.equals("/me")&&!path.equals("/setup/status"))needsRefresh=false;
                deliver(token,result);
            });}
            public void success(JSONObject value){complete(()->callback.success(value),false,!mutation);}
            public void failure(String message){failure(0,message);}
            public void failure(int status,String message){boolean uncertain=mutation&&(status==0||status==408||status>=500);
                complete(()->callback.failure(status,uncertain?"Результат действия не подтверждён. Обнови данные перед повтором.":message),uncertain,false);}
          });
          if(!mutation&&!finished[0]){
              if(valid(token))reads.add(handle[0]);else handle[0].cancel(ApiRequest.Reason.OWNER_CLOSED);
          }
        });
        return true;
    }
    public void close(){closed=true;active=false;invalidate(ApiRequest.Reason.OWNER_CLOSED);}
}
