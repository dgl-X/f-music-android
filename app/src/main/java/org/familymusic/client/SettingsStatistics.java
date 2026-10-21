package org.familymusic.client;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** DTO presentation only: never derive measured minutes from legacy play counts. */
final class SettingsStatistics {
    static final class Group {
        final String title;
        final List<String> rows=new ArrayList<>();
        Group(String title){this.title=title;}
        Group add(String title,String value){rows.add(title+"\n"+value);return this;}
        Group number(String title,JSONObject data,String key){return add(title,Long.toString(data.optLong(key)));}
    }
    static JSONObject object(JSONObject data,String key){JSONObject value=data.optJSONObject(key);return value==null?new JSONObject():value;}
    static String duration(double value){long seconds=Double.isFinite(value)?(long)Math.max(0,Math.min(1e12,value)):0;
        return seconds<60?seconds+" сек.":seconds<3600?seconds/60+" мин. "+seconds%60+" сек.":seconds/3600+" ч. "+seconds%3600/60+" мин.";}
    static String bytes(double value){double n=Double.isFinite(value)?Math.max(0,value):0;String[] units={"Б","КиБ","МиБ","ГиБ","ТиБ"};int unit=0;
        while(n>=1024&&unit<units.length-1){n/=1024;unit++;}return String.format(Locale.ROOT,"%.1f %s",n,units[unit]);}
    static List<Group> listening(JSONObject legacy,JSONObject measured,boolean admin){
        List<Group> groups=new ArrayList<>();
        groups.add(new Group("Измеренное прослушивание")
            .add("Проиграно",duration(measured.optDouble("listening_seconds",0)))
            .number("Засчитано прослушиваний",measured,"qualified_plays")
            .number(admin?"Слушателей":"Активных дней",measured,admin?"listeners":"active_days"));
        if(admin){
            JSONObject activity=object(legacy,"activity"),collections=object(legacy,"collections"),library=object(legacy,"library"),sessions=object(legacy,"sessions");
            groups.add(new Group("Сервер · за всё время").number("Отметок старой истории",activity,"recorded_plays")
                .number("Слушателей за 7 дней",activity,"listeners_7d").number("Слушателей за 30 дней",activity,"listeners_30d")
                .number("Аккаунтов",collections,"accounts").number("Плейлистов",collections,"playlists")
                .add("Лайков",Long.toString(collections.optLong("local_likes")+collections.optLong("remote_likes"))));
            groups.add(new Group("Библиотека и входы").number("Треков",library,"tracks")
                .add("Оригиналы",bytes(library.optDouble("original_bytes"))).number("Сохранённых новых треков за 7 дней",library,"added_tracks_7d")
                .number("Сохранённых новых треков за 30 дней",library,"added_tracks_30d").number("Активных сессий (не устройств)",sessions,"active_sessions")
                .number("Сессий с активностью за сутки",sessions,"sessions_seen_24h"));
            Group clients=new Group("Клиенты");JSONArray sources=measured.optJSONArray("sources");
            if(sources!=null)for(int i=0;i<Math.min(10,sources.length());i++){JSONObject row=sources.optJSONObject(i);if(row!=null)clients.add(row.optString("client_type"),duration(row.optDouble("elapsed_ms")/1000));}
            groups.add(clients);
        }else{
            JSONObject summary=object(legacy,"summary");
            groups.add(new Group("Старая история · за всё время").number("Отметок воспроизведения",summary,"recorded_plays")
                .number("Уникальных треков",summary,"unique_tracks").number("Мне нравится",summary,"likes").number("Плейлистов",summary,"playlists"));
            tops(groups,measured,"top_tracks","Любимые треки","title","artist",10);
            tops(groups,measured,"top_artists","Любимые исполнители","name",null,10);
            tops(groups,measured,"top_albums","Любимые альбомы","name","artist",10);
            tops(groups,measured,"daily","Дни · UTC, до 30","day",null,30);
        }
        return groups;
    }
    private static void tops(List<Group> groups,JSONObject data,String key,String heading,String title,String subtitle,int limit){
        Group group=new Group(heading);JSONArray items=data.optJSONArray(key);
        if(items!=null)for(int i=0;i<Math.min(limit,items.length());i++){
            JSONObject row=items.optJSONObject(i);if(row!=null)group.add(row.optString(title)+(subtitle==null?"":" — "+row.optString(subtitle)),duration(row.optDouble("elapsed_ms")/1000));
        }groups.add(group);
    }
    static List<Group> server(JSONObject stats,JSONObject metrics){
        List<Group> groups=new ArrayList<>();JSONObject library=object(stats,"library"),users=object(stats,"users"),disk=object(stats,"disk"),api=object(metrics,"api"),worker=object(metrics,"worker");
        groups.add(new Group("Библиотека").number("Треков",library,"tracks").number("Исполнителей",library,"artists")
            .number("Альбомов",library,"albums").add("Длительность библиотеки (не прослушивания)",duration(library.optDouble("duration_seconds")))
            .number("Аккаунтов",users,"users").number("Активных сессий",users,"active_sessions"));
        groups.add(new Group("Состояние").add("API работает",duration(api.optDouble("uptime_seconds")))
            .number("Запросов",api,"requests").number("Ошибок 5xx",api,"errors_5xx")
            .add("Память API",bytes(api.optDouble("memory_rss_bytes"))).add("Worker","ok".equals(worker.optString("status"))?"Работает":"Нет свежего heartbeat"));
        Group storage=new Group("Хранилище").add("Свободно",bytes(disk.optDouble("free_bytes"))).add("Диск",bytes(disk.optDouble("total_bytes")));
        JSONObject folders=object(stats,"storage");for(String key:List.of("originals","covers","derived","uploads"))storage.add(
            switch(key){case "originals"->"Оригиналы";case "covers"->"Обложки";case "derived"->"AAC";default->"Временные";},bytes(object(folders,key).optDouble("bytes")));
        groups.add(storage);
        Group queues=new Group("Очереди");JSONObject values=object(metrics,"queues");
        for(String key:List.of("uploads","transcodes","recognition","loudness","federation_replicas")){
            JSONObject queue=object(values,key);StringBuilder summary=new StringBuilder();java.util.Iterator<String> keys=queue.keys();
            while(keys.hasNext()){String status=keys.next();if(summary.length()>0)summary.append(" · ");summary.append(status).append(": ").append(object(queue,status).optLong("count"));}
            queues.add(switch(key){case "uploads"->"Загрузки";case "transcodes"->"Транскодирование";case "recognition"->"Распознавание";case "loudness"->"Громкость";default->"Реплики федерации";},summary.length()==0?"Пусто":summary.toString());
        }groups.add(queues);
        JSONObject federation=object(metrics,"federation");groups.add(new Group("Федерация").number("Активных нод",federation,"peers_active")
            .number("Недоступных нод",federation,"peers_offline").number("Удалённых треков",federation,"remote_tracks"));
        Group errors=new Group("Последние ошибки");JSONArray recent=stats.optJSONArray("recent_errors");
        if(recent!=null)for(int i=0;i<Math.min(10,recent.length());i++){JSONObject row=recent.optJSONObject(i);if(row!=null)errors.add(row.optString("kind")+" · "+row.optString("item"),row.optString("error"));}
        groups.add(errors);return groups;
    }
}
