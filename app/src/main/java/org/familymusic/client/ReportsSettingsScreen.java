package org.familymusic.client;

import android.app.AlertDialog;
import android.graphics.Color;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.List;

/** Admin-only native report list. Only the opened report's details are rendered. */
@androidx.media3.common.util.UnstableApi
final class ReportsSettingsScreen {
    private final ServerSettingsActivity host;
    private final LinearLayout content;
    private JSONArray items;
    private String filter="new";
    private int page;
    private boolean changing;
    ReportsSettingsScreen(ServerSettingsActivity host,LinearLayout content){this.host=host;this.content=content;}
    void show(){
        host.reset();host.note("Загрузка последних 100 отчётов…");
        host.request("GET","/admin/reports",null,result->{
            items=result.optJSONArray("items");if(items==null){host.settingsError("Некорректный список отчётов.");return;}list();
        });
    }
    private void list(){
        host.reset();host.action("Обновить",this::show);
        host.action("Фильтр: "+("all".equals(filter)?"Все":ReportSettings.status(filter)),()->new AlertDialog.Builder(host).setTitle("Статус отчётов")
            .setItems(new String[]{"Новые","Просмотренные","Исправленные","Все"},(dialog,which)->{filter=new String[]{"new","viewed","fixed","all"}[which];page=0;list();}).show());
        List<JSONObject> rows=ReportSettings.filter(items,filter);int pages=Math.max(1,(rows.size()+19)/20);page=Math.max(0,Math.min(page,pages-1));
        host.note("Последние 100 отчётов · найдено: "+rows.size()+" · страница "+(page+1)+"/"+pages);
        if(rows.isEmpty())host.note("В этом фильтре отчётов нет.");
        for(int i=page*20;i<Math.min(rows.size(),page*20+20);i++){
            JSONObject report=rows.get(i);
            host.action("№"+report.optLong("id")+" · "+ReportSettings.status(report.optString("status"))+"\n"+ReportSettings.text(report.opt("description"),240)+"\n"+ReportSettings.text(report.opt("display_name"),80)+" · "+ReportSettings.text(report.opt("created_at"),64),()->detail(report,0));
        }
        if(page>0)host.action("‹ Предыдущая страница",()->{page--;list();});
        if(page+1<pages)host.action("Следующая страница ›",()->{page++;list();});
    }
    private void detail(JSONObject report,int eventPage){
        host.reset();changing=false;long id=report.optLong("id");host.action("‹ К отчётам",this::list);
        host.note("№"+id+" · "+ReportSettings.status(report.optString("status")));
        label(ReportSettings.text(report.opt("description"),2000));
        host.note(ReportSettings.text(report.opt("display_name"),80)+" · "+ReportSettings.text(report.opt("created_at"),64)
            +"\nПриложение: "+ReportSettings.text(report.opt("app_version"),40)+" · Android: "+ReportSettings.text(report.opt("android_version"),80)
            +"\nУстройство: "+ReportSettings.text(report.opt("device"),160));
        LinearLayout actions=new LinearLayout(host);content.addView(actions);
        for(String status:new String[]{"new","viewed","fixed"}){
            Button button=new Button(host);button.setAllCaps(false);button.setText(ReportSettings.status(status));button.setEnabled(!status.equals(report.optString("status")));
            actions.addView(button,new LinearLayout.LayoutParams(0,-2,1));button.setOnClickListener(v->{
                if(changing)return;changing=true;
                for(int i=0;i<actions.getChildCount();i++)actions.getChildAt(i).setEnabled(false);
                host.request("PATCH",ReportSettings.route(id),ReportSettings.update(status),result->{try{report.put("status",status);}catch(Exception ignored){}detail(report,eventPage);});
            });
        }
        host.action("Удалить отчёт",()->new AlertDialog.Builder(host).setTitle("Удалить отчёт №"+id+"?")
            .setMessage("Описание и приложенный журнал будут удалены без возможности восстановления.").setNegativeButton("Отмена",null)
            .setPositiveButton("Удалить",(dialog,which)->{if(changing)return;changing=true;host.request("DELETE",ReportSettings.route(id),null,result->show());}).show());
        JSONObject details=report.optJSONObject("details");if(details==null)details=new JSONObject();
        label(ReportSettings.facts(details));JSONArray events=details.optJSONArray("events");int count=events==null?0:Math.min(600,events.length());
        host.note("Журнал · "+count+" событий · страница "+(eventPage+1));label(ReportSettings.events(events,eventPage));
        if(events!=null&&events.length()>600)host.note("Показаны первые 600 событий.");
        if(eventPage>0)host.action("‹ Предыдущие события",()->detail(report,eventPage-1));
        if((eventPage+1)*50<count)host.action("Следующие события ›",()->detail(report,eventPage+1));
    }
    private void label(String value){TextView text=new TextView(host);text.setTextColor(Color.WHITE);text.setTextSize(14);text.setText(value);text.setTextIsSelectable(true);text.setPadding(0,12,0,12);content.addView(text);}
}
