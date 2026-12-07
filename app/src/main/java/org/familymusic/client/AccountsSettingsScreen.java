package org.familymusic.client;

import android.app.AlertDialog;
import android.text.InputType;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import org.json.JSONArray;
import org.json.JSONObject;

/** Native account administration over the existing session-pinned API. */
@androidx.media3.common.util.UnstableApi
final class AccountsSettingsScreen {
    private final ServerSettingsActivity host;
    private final LinearLayout content;
    private final long self;

    AccountsSettingsScreen(ServerSettingsActivity host,LinearLayout content,long self){this.host=host;this.content=content;this.self=self;}

    void show(){
        host.reset();host.action("Создать аккаунт",this::create);host.action("Обновить",this::show);host.note("Загрузка пользователей…");
        host.request("GET","/users",null,result->{
            while(content.getChildCount()>2)content.removeViewAt(2);
            JSONArray users=result.optJSONArray("items");
            if(users==null){host.settingsError("Сервер вернул некорректный список пользователей.");return;}
            host.note("Аккаунтов: "+users.length()+". Новые аккаунты создаются без прав администратора.");
            for(int i=0;i<users.length();i++){
                JSONObject user=users.optJSONObject(i);if(user==null)continue;
                long id=user.optLong("id");String name=user.optString("display_name"),login=user.optString("username");
                host.note(name+"\n@"+login+" · "+(ServerSettingsActivity.isAdmin(user)?"Администратор":"Пользователь")+(id==self?" · Это ты":""));
                if(self>0&&id>0&&id!=self)host.action("Сбросить пароль · @"+login,()->resetPassword(id,name,login));
            }
        });
    }

    private EditText input(String hint){
        EditText value=new EditText(host);value.setHint(hint);value.setTextColor(host.getColor(R.color.signal_text));value.setHintTextColor(host.getColor(R.color.signal_muted));
        value.setInputType(InputType.TYPE_CLASS_TEXT);value.setSingleLine(true);value.setSaveEnabled(false);
        value.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);content.addView(value);return value;
    }
    private EditText secret(String hint){
        EditText value=host.passwordInput(hint);value.setSingleLine(true);
        value.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);return value;
    }
    private void form(){host.reset();host.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);host.action("‹ К аккаунтам",this::show);}
    private void create(){
        form();host.note("Новый обычный пользователь. Права администратора не выдаются.");
        EditText login=input("Логин"),name=input("Имя · необязательно"),password=secret("Пароль · минимум 10 символов"),confirmation=secret("Повтори пароль");
        Button save=host.action("Создать",()->{});
        save.setOnClickListener(v->{
            JSONObject body;
            try{body=AccountSettings.create(login.getText().toString(),name.getText().toString(),password.getText().toString(),confirmation.getText().toString());}
            catch(IllegalArgumentException invalid){host.settingsError(invalid.getMessage());return;}
            save.setEnabled(false);
            host.request("POST","/users",body,result->{password.setText("");confirmation.setText("");show();host.note("Аккаунт создан.");});
        });
    }
    private void resetPassword(long id,String name,String login){
        form();host.note("Новый пароль для "+name+" (@"+login+"). Все его активные сессии будут завершены.");
        EditText password=secret("Новый пароль · минимум 10 символов"),confirmation=secret("Повтори пароль");
        Button save=host.action("Сбросить пароль",()->{});
        save.setOnClickListener(v->{
            JSONObject body;
            try{body=AccountSettings.reset(self,id,password.getText().toString(),confirmation.getText().toString());}
            catch(IllegalArgumentException invalid){host.settingsError(invalid.getMessage());return;}
            new AlertDialog.Builder(host).setTitle("Сбросить пароль @"+login+"?").setMessage("Все сессии этого пользователя будут завершены.")
                .setNegativeButton("Отмена",null).setPositiveButton("Сбросить",(dialog,which)->{
                    save.setEnabled(false);host.request("PUT","/users/"+id+"/password",body,result->{password.setText("");confirmation.setText("");show();host.note("Пароль изменён. Сессии пользователя завершены.");});
                }).show();
        });
    }
}
