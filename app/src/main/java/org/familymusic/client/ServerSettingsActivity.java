package org.familymusic.client;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.media3.common.util.UnstableApi;
import org.json.JSONObject;
import java.util.List;
import java.util.function.Consumer;

/** Native server settings. Network work is session-pinned and never owns playback. */
@UnstableApi
public final class ServerSettingsActivity extends AppCompatActivity {
    static final String EXTRA_SECTION="section";
    private final Handler handler=new Handler(Looper.getMainLooper());
    private ApiClient api;
    private String origin,cookie,period="7";
    private ServerSettingsCatalog.Section section;
    private LinearLayout screen,content;
    private TextView error;
    private SettingsRequests requests;
    private long currentUserId;
    private boolean closed;
    private SettingsWebPortal portal;
    private androidx.activity.result.ActivityResultLauncher<String[]> filePicker;
    private android.webkit.ValueCallback<android.net.Uri[]> fileResult;
    private boolean multipleFiles;

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);api=new ApiClient(this);origin=api.origin();cookie=api.cookie();
        requests=new SettingsRequests((method,path,body,callback)->api.sessionRequest(method,path,body,origin,cookie,callback),
            callback->handler.post(callback),this::valid);
        filePicker=getActivityResultRegistry().register("web-settings-files",this,new androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments(),uris->{
            android.webkit.ValueCallback<android.net.Uri[]> result=fileResult;fileResult=null;if(result==null)return;
            if(!valid()){result.onReceiveValue(null);return;}
            java.util.List<android.net.Uri> selected=new java.util.ArrayList<>();
            for(android.net.Uri uri:uris)if("content".equals(uri.getScheme())&&(multipleFiles||selected.isEmpty()))selected.add(uri);
            result.onReceiveValue(selected.isEmpty()?null:selected.toArray(new android.net.Uri[0]));
        });
        section=ServerSettingsCatalog.find(getIntent().getStringExtra(EXTRA_SECTION));
        if(section==null||cookie.isEmpty()){finish();return;}
        if(state!=null&&List.of("7","30","all").contains(state.getString("period")))period=state.getString("period");
        screen=new LinearLayout(this);screen.setOrientation(LinearLayout.VERTICAL);screen.setBackgroundColor(this.getColor(R.color.signal_background));
        screen.setPadding(dp(16),dp(8),dp(16),dp(12));
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);
        Button back=button("‹");back.setTextSize(28);back.setOnClickListener(v->finish());
        TextView title=text(section.web?"Настройки · WEB":section.title,21,this.getColor(R.color.signal_text));title.setTypeface(null,Typeface.BOLD);
        ScreenHeader.bind(header, back, title, null);
        LinearLayout.LayoutParams headerParams=new LinearLayout.LayoutParams(-1,-2);
        headerParams.bottomMargin=dp(12);screen.addView(header,headerParams);
        ScrollView scroll=new ScrollView(this);content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(0,dp(4),0,dp(24));scroll.addView(content);
        screen.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));error=text("",14,this.getColor(R.color.signal_danger));error.setPadding(dp(4),0,dp(4),0);error.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);screen.addView(error);
        setContentView(screen);ViewCompat.setOnApplyWindowInsetsListener(screen,(view,insets)->{
            androidx.core.graphics.Insets bars=insets.getInsets(WindowInsetsCompat.Type.systemBars());
            view.setPadding(dp(16)+bars.left,dp(8)+bars.top,dp(16)+bars.right,dp(12)+bars.bottom);return insets;});
        ViewCompat.requestApplyInsets(screen);authorizeAndShow();
    }
    private void authorizeAndShow(){
        reset();note("Проверяем текущий вход…");
        request("GET","/me",null,user->{
            if(!ServerSettingsCatalog.allowed(section.key,isAdmin(user))){content.removeAllViews();note("Этот раздел доступен только администратору.");return;}
            currentUserId=user.optLong("id");
            showSection();
        });
    }
    static boolean isAdmin(JSONObject user){return user.optInt("is_admin")==1||user.optBoolean("is_admin");}
    private boolean valid(){return !closed&&!isFinishing()&&origin.equals(api.origin())&&cookie.equals(api.cookie());}
    void request(String method,String path,JSONObject body,Consumer<JSONObject> success){
        requests.request(method,path,body,new ApiClient.Callback(){
            public void success(JSONObject result){success.accept(result);}
            public void failure(String message){failure(0,message);}
            public void failure(int status,String message){
                error.setText(status==403?"Недостаточно прав для этого раздела.":status==404?"Этот сервер пока не поддерживает раздел. Обнови сервер.":message);
                action("Обновить данные",()->authorizeAndShow());
                if(status==401)sessionExpired();
            }
        });
    }
    void reset(){requests.invalidate();content.removeAllViews();if(content.getParent() instanceof ScrollView scroll)scroll.scrollTo(0,0);error.setText("");}
    void settingsError(String message){error.setText(message);}
    private void showSection(){
        reset();
        if(section.web){
            note("Проверяем поддержку WEB-настроек…");
            request("GET","/setup/status",null,status->{
                if(SettingsStatistics.object(status,"features").optInt("android_settings_portal")!=1){note("Для встроенных WEB-настроек требуется обновить сервер.");return;}
                // Construct only after /me, role/capability checks, under the captured session.
                portal=new SettingsWebPortal(this,origin,cookie,section.path,error);screen.addView(portal.view(),new LinearLayout.LayoutParams(-1,0,1));
                ((View)content.getParent()).setVisibility(View.GONE);portal.open();
            });return;
        }
        switch(section.key){
            case "listening","usage"->loadListening();
            case "statistics"->loadServer();
            case "connect"->loadSwitch("/connect/settings","Управлять музыкой между устройствами","user_enabled");
            case "registration"->loadSwitch("/admin/registration-settings","Разрешить самостоятельную регистрацию","enabled");
            case "password"->password();
            case "recognition","openvk"->providerSettings();
            case "users"->new AccountsSettingsScreen(this,content,currentUserId).show();
            case "reports"->new ReportsSettingsScreen(this,content).show();
        }
    }
    private void providerSettings(){
        boolean recognition=section.key.equals("recognition");
        String path=recognition?"/admin/recognition-settings":"/admin/openvk-settings";
        note("Загрузка настроек…");request("GET",path,null,state->{
            content.removeAllViews();
            SwitchCompat enabled=new SwitchCompat(this);enabled.setText(recognition?"Включить автораспознавание":"Включить поиск OpenVK в WEB");
            enabled.setTextColor(this.getColor(R.color.signal_text));enabled.setChecked(state.optBoolean("enabled"));content.addView(enabled);
            note(recognition?"Неизвестные треки будут добавляться в очередь распознавания.":"Это настройка сервера. Поиск и импорт OpenVK остаются только в WEB; сбой сервиса не влияет на локальную музыку.");
            boolean configured=state.optBoolean(recognition?"key_configured":"token_configured");
            note(configured?"Ключ сохранён на сервере. Пустое поле оставит его без изменений.":"Ключ пока не настроен.");
            EditText secret=passwordInput(recognition?"Новый Client API key AcoustID":"Новый Access token OpenVK");
            secret.setSingleLine(true);
            secret.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
            getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
            SwitchCompat remove=new SwitchCompat(this);remove.setText("Удалить сохранённый ключ");remove.setTextColor(this.getColor(R.color.signal_text));remove.setEnabled(configured);content.addView(remove);
            note("Сохранённый секрет не возвращается в приложение. Удаление остановит сервис до добавления нового ключа.");
            Button save=action("Сохранить",()->{});
            save.setOnClickListener(v->{
                JSONObject body;
                try{body=ProviderSettings.update(recognition,enabled.isChecked(),secret.getText().toString(),remove.isChecked());}
                catch(IllegalArgumentException invalid){error.setText(invalid.getMessage());return;}
                Runnable submit=()->{save.setEnabled(false);secret.setText("");request("PUT",path,body,result->{showSection();note("Настройки сохранены.");});};
                if(remove.isChecked())new AlertDialog.Builder(this).setTitle("Удалить ключ?").setMessage("Сервис не сможет работать без нового ключа.")
                    .setNegativeButton("Отмена",null).setPositiveButton("Удалить",(dialog,which)->submit.run()).show();
                else submit.run();
            });
        });
    }
    private void loadListening(){
        boolean admin=section.key.equals("usage");
        String[] values={"7","30","all"},labels={"7 дней","30 дней","Всё время"};
        LinearLayout periods=SettingsPeriodViews.create(this,labels,values,period,this::button,value->{period=value;showSection();});
        content.addView(periods);action("Обновить",this::showSection);note("Загрузка статистики…");
        request("GET",admin?"/admin/usage":"/statistics/me",null,legacy->request("GET",(admin?"/admin/listening":"/statistics/listening")+"?period="+period,null,measured->{
            // Leave period controls available while replacing the loading row.
            while(content.getChildCount()>2)content.removeViewAt(2);
            if(!admin){
                JSONObject prefs=SettingsStatistics.object(measured,"settings");
                SwitchCompat toggle=new SwitchCompat(this);toggle.setText("Учитывать моё время прослушивания");toggle.setTextColor(this.getColor(R.color.signal_text));toggle.setChecked(prefs.optBoolean("enabled"));
                toggle.setPadding(dp(8),dp(12),dp(8),dp(12));content.addView(toggle);
                toggle.setOnCheckedChangeListener((view,checked)->{
                    if(!checked)PlaybackService.pauseListeningStatistics(prefs.optInt("generation"));toggle.setEnabled(false);
                    request("PUT","/statistics/settings",body("enabled",checked),result->{PlaybackService.refreshListeningStatistics();showSection();});
                });
                action("Очистить измеренную статистику",()->new AlertDialog.Builder(this).setTitle("Очистить статистику?")
                    .setMessage("Будут удалены измеренное время и новые счётчики. Старая история, лайки и плейлисты останутся.")
                    .setNegativeButton("Отмена",null).setPositiveButton("Очистить",(dialog,which)->{
                        PlaybackService.pauseListeningStatistics(prefs.optInt("generation"));request("DELETE","/statistics/listening",null,result->{PlaybackService.refreshListeningStatistics();showSection();});
                    }).show());
            }
            groups(SettingsStatistics.listening(legacy,measured,admin));
            note("Паузы, перемотка и удалённое управление не добавляют время. Прослушивание — 30 секунд или половина короткого трека. Старую историю нельзя пересчитать в часы. Дни — UTC по приёму данных.");
            if(admin)note("Только агрегаты: чужие личные топы, устройства и IP здесь не отображаются.");
        }));
    }
    private void loadServer(){
        action("Обновить",this::showSection);note("Загрузка состояния…");
        request("GET","/admin/stats",null,stats->request("GET","/admin/metrics",null,metrics->{
            while(content.getChildCount()>1)content.removeViewAt(1);groups(SettingsStatistics.server(stats,metrics));
            action("Анализ громкости библиотеки",()->new AlertDialog.Builder(this).setTitle("Поставить анализ в очередь?")
                .setMessage("Оригиналы не меняются. Сервер обработает ещё не проанализированные треки.").setNegativeButton("Отмена",null)
                .setPositiveButton("Поставить",(d,w)->request("POST","/admin/loudness/scan",new JSONObject(),result->note("Добавлено в очередь: "+result.optLong("queued")))).show());
            action("Очистить список последних ошибок",()->new AlertDialog.Builder(this).setTitle("Очистить список?")
                .setMessage("Сами задания и причины ошибок сохранятся.").setNegativeButton("Отмена",null)
                .setPositiveButton("Очистить",(d,w)->request("DELETE","/admin/stats/recent-errors",null,result->showSection())).show());
            action("Полная диагностика · WEB",()->startActivity(new Intent(this,ServerSettingsActivity.class).putExtra(EXTRA_SECTION,"web-statistics")));
        }));
    }
    private void loadSwitch(String path,String title,String property){
        note("Загрузка настройки…");request("GET",path,null,data->{
            content.removeAllViews();SwitchCompat toggle=new SwitchCompat(this);toggle.setText(title);toggle.setTextColor(this.getColor(R.color.signal_text));toggle.setChecked(data.optBoolean(property));
            toggle.setPadding(dp(8),dp(16),dp(8),dp(16));content.addView(toggle);
            note(section.key.equals("connect")?"Настройка действует на все твои устройства, не затрагивая другие аккаунты. Музыка не запускается автоматически.":"Новые пользователи получают обычный аккаунт, не права администратора.");
            if(section.key.equals("connect")&&!data.optBoolean("server_enabled"))note("Connect отключён на сервере. Выбор сохранится для дальнейшего включения.");
            Button save=action("Сохранить",()->{});save.setOnClickListener(v->{save.setEnabled(false);request("PUT",path,body("enabled",toggle.isChecked()),result->{
                if(section.key.equals("connect")){ConnectManager manager=PlaybackService.connectManager();if(manager!=null)manager.start();}
                showSection();note("Настройка сохранена.");
            });});
        });
    }
    private void password(){
        note("После смены пароля остальные сессии будут завершены. Текущий вход сохранится.");
        EditText current=passwordInput("Текущий пароль"),next=passwordInput("Новый пароль · минимум 10 символов"),confirmation=passwordInput("Повтори новый пароль");
        Button save=action("Изменить пароль",()->{});save.setOnClickListener(v->{
            if(!next.getText().toString().equals(confirmation.getText().toString())){error.setText("Пароли не совпадают.");return;}
            if(next.length()<10){error.setText("Пароль должен содержать не менее 10 символов.");return;}
            save.setEnabled(false);JSONObject data=body("current_password",current.getText().toString());
            try{data.put("new_password",next.getText().toString());}catch(Exception ignored){}
            request("PUT","/me/password",data,result->{current.setText("");next.setText("");confirmation.setText("");save.setEnabled(true);note("Пароль изменён.");});
        });
    }
    EditText passwordInput(String hint){
        TextView label=text(hint,13,this.getColor(R.color.signal_muted));
        label.setPadding(dp(4),dp(16),dp(4),dp(6));content.addView(label);
        EditText input=new EditText(this);input.setId(View.generateViewId());label.setLabelFor(input.getId());
        input.setHint(hint);input.setHintTextColor(this.getColor(R.color.signal_muted));input.setTextColor(this.getColor(R.color.signal_text));
        input.setContentDescription(hint);input.setSingleLine(true);input.setPadding(dp(16),dp(14),dp(16),dp(14));
        input.setMinHeight(dp(56));input.setBackground(round(this.getColor(R.color.signal_surface)));
        input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);input.setSaveEnabled(false);
        content.addView(input,new LinearLayout.LayoutParams(-1,-2));return input;
    }
    private void groups(List<SettingsStatistics.Group> groups){for(SettingsStatistics.Group group:groups){
        TextView heading=text(group.title,18,this.getColor(R.color.signal_text));heading.setTypeface(null,Typeface.BOLD);
        heading.setPadding(dp(4),dp(26),dp(4),dp(12));androidx.core.view.ViewCompat.setAccessibilityHeading(heading,true);content.addView(heading);
        if(group.rows.isEmpty())note(group.title.startsWith("Любимые")?"Здесь появится музыка после прослушивания.":"Пока нет данных");
        for(String line:group.rows){
            TextView row=text(line,17,this.getColor(R.color.signal_text));
            int split=line.indexOf('\n');
            if(split>=0){
                android.text.SpannableString styled=new android.text.SpannableString(line);
                styled.setSpan(new android.text.style.ForegroundColorSpan(this.getColor(R.color.signal_muted)),0,split,0);
                styled.setSpan(new android.text.style.RelativeSizeSpan(.78f),0,split,0);
                styled.setSpan(new android.text.style.StyleSpan(Typeface.BOLD),split+1,line.length(),0);
                if(line.length()-split<50)styled.setSpan(new android.text.style.RelativeSizeSpan(1.15f),split+1,line.length(),0);
                row.setText(styled);
            }
            row.setBackground(round(this.getColor(R.color.signal_surface)));row.setPadding(dp(18),dp(16),dp(18),dp(16));
            row.setLineSpacing(dp(4),1f);row.setMinimumHeight(dp(78));
            LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);params.setMargins(0,0,0,dp(8));content.addView(row,params);
        }
    }}
    private TextView text(String value,int size,int color){
        TextView view=new TextView(this);view.setText(value);view.setTextSize(size);view.setTextColor(color);
        view.setLineSpacing(dp(3),1f);view.setPadding(dp(4),dp(10),dp(4),dp(10));return view;
    }
    void note(String value){content.addView(text(value,13,this.getColor(R.color.signal_muted)));}
    private Button button(String title){
        Button value=new Button(this);value.setText(title);value.setAllCaps(false);value.setSingleLine(false);
        value.setTextSize(15);value.setMinHeight(dp(52));value.setMinWidth(0);value.setMinimumWidth(0);
        value.setPadding(dp(16),dp(12),dp(16),dp(12));value.setTextColor(this.getColor(R.color.signal_text));
        value.setBackground(round(this.getColor(R.color.signal_raised)));return value;
    }
    Button action(String title,Runnable action){
        Button value=button(title);value.setOnClickListener(v->action.run());
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);params.setMargins(0,dp(6),0,dp(6));content.addView(value,params);return value;
    }
    private GradientDrawable round(int color){GradientDrawable value=new GradientDrawable();value.setColor(color);value.setCornerRadius(dp(14));return value;}
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private static JSONObject body(String key,Object value){JSONObject result=new JSONObject();try{result.put(key,value);}catch(Exception ignored){}return result;}
    void chooseWebFiles(android.webkit.ValueCallback<android.net.Uri[]> callback,String[] types,boolean multiple){
        if(!valid()){callback.onReceiveValue(null);return;}
        if(fileResult!=null)fileResult.onReceiveValue(null);fileResult=callback;multipleFiles=multiple;
        java.util.List<String> accepted=new java.util.ArrayList<>();
        if(types!=null)for(String type:types)if(type!=null)for(String part:type.split(","))if(part.trim().matches("[A-Za-z0-9.+_-]+/(\\*|[A-Za-z0-9.+_-]+)")&&accepted.size()<8)accepted.add(part.trim());
        try{filePicker.launch(accepted.isEmpty()?new String[]{"*/*"}:accepted.toArray(new String[0]));}
        catch(Exception unavailable){fileResult=null;callback.onReceiveValue(null);error.setText("Системный выбор файлов недоступен.");}
    }
    void sessionExpired(){
        if(requests!=null&&!requests.active()){requests.whenActive(this::sessionExpired);return;}
        if(!valid())return;api.clearSession();stopService(new Intent(this,PlaybackService.class));
        startActivity(new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));finish();
    }
    @Override protected void onSaveInstanceState(Bundle state){state.putString("period",period);super.onSaveInstanceState(state);}
    @Override protected void onStart(){super.onStart();if(requests!=null)requests.resume();}
    @Override protected void onStop(){if(requests!=null)requests.pause();super.onStop();}
    @Override protected void onResume(){super.onResume();if(api!=null&&(!origin.equals(api.origin())||!cookie.equals(api.cookie())))finish();}
    @Override protected void onDestroy(){closed=true;if(requests!=null)requests.close();handler.removeCallbacksAndMessages(null);if(fileResult!=null){fileResult.onReceiveValue(null);fileResult=null;}if(portal!=null)portal.close();if(api!=null)api.finish();super.onDestroy();}
}
