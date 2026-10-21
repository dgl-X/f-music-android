package org.familymusic.client;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/** Bounded presentation of untrusted diagnostic DTOs; never HTML or executable links. */
final class ReportSettings {
    static boolean validStatus(String status){return List.of("new","viewed","fixed").contains(status);}
    static String status(String value){return switch(value){case "new"->"Новый";case "viewed"->"Просмотрен";case "fixed"->"Исправлен";default->"Неизвестный статус";};}
    static String route(long id){if(id<=0)throw new IllegalArgumentException("Некорректный номер отчёта.");return "/admin/reports/"+id;}
    static JSONObject update(String status){
        if(!validStatus(status))throw new IllegalArgumentException("Некорректный статус отчёта.");
        JSONObject body=new JSONObject();try{body.put("status",status);}catch(org.json.JSONException e){throw new IllegalStateException(e);}return body;
    }
    static String text(Object value,int limit){
        if(!(value instanceof String||value instanceof Number||value instanceof Boolean))return "—";
        String text=String.valueOf(value);return text.length()>limit?text.substring(0,limit)+"…":text;
    }
    static List<JSONObject> filter(JSONArray items,String filter){
        List<JSONObject> result=new ArrayList<>();if(items==null)return result;
        for(int i=0;i<Math.min(100,items.length());i++){
            JSONObject row=items.optJSONObject(i);if(row!=null&&row.optLong("id")>0&&("all".equals(filter)||filter.equals(row.optString("status"))))result.add(row);
        }return result;
    }
    static String facts(JSONObject details){
        String[][] fields={
            {"track","id","title","artist","duration_seconds","server_duration_seconds"},
            {"player","playing","position_ms","duration_ms","state","playback_state","shuffle","repeat_mode","play_when_ready","buffered_ms"},
            {"queue","source","count","index","shuffle","repeat","has_next"},{"network","transport"},{"storage","cache_bytes","offline_bytes"},
            {"session","id","scope","started_at_ms","age_ms","event_count","log_bytes","dropped_events"},
            {"media","seekable","fully_cached","local_state","local_position_ms","local_duration_ms","cache_content_length","cache_cached_bytes","selected_variant","source_kind","audio_mime","container_mime","sample_rate","channels","pcm_encoding","bitrate"},
            {"smart_cache","enabled","wifi_only","current_fully_cached","depth","limit_bytes","used_bytes","complete_versions","catalog_available","meaningful_listens","cache_hits","offline_skips","offline_stops"},
            {"connect","enabled","remote","command_pending","playback_epoch","last_command_id","last_command_latency_ms","last_contact_age_ms","connection"}
        };
        StringBuilder result=new StringBuilder();
        for(String[] group:fields){JSONObject object=details.optJSONObject(group[0]);if(object==null)continue;
            result.append(group[0]).append('\n');for(int i=1;i<group.length;i++)if(object.has(group[i]))result.append(group[i]).append(": ").append(text(object.opt(group[i]),500)).append('\n');result.append('\n');
        }return result.length()==0?"Диагностических полей нет.":result.toString();
    }
    static String events(JSONArray events,int page){
        if(events==null||events.length()==0)return "Событий нет.";
        int count=Math.min(600,events.length()),start=Math.max(0,Math.min(page,Math.max(0,(count-1)/50)))*50;
        StringBuilder value=new StringBuilder();for(int i=start;i<Math.min(count,start+50);i++)value.append(i+1).append(". ").append(text(events.opt(i),1024)).append('\n');return value.toString();
    }
}
