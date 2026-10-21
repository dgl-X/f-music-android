package org.familymusic.client;

import org.json.JSONObject;

/** Account API payloads; no roles, session data or password normalization. */
final class AccountSettings {
    static JSONObject create(String username,String name,String password,String confirmation) {
        String login=username.trim(),display=name.trim();
        if(!login.matches("[a-zA-Z0-9_.-]{3,32}"))throw new IllegalArgumentException("Логин: 3–32 символа, латиница, цифры, ., _ и -.");
        if(display.length()>80)throw new IllegalArgumentException("Имя не должно превышать 80 символов.");
        JSONObject body=password(password,confirmation,"password");
        try{body.put("username",login);body.put("display_name",display);}catch(org.json.JSONException e){throw new IllegalStateException(e);}
        return body;
    }
    static JSONObject reset(long self,long target,String password,String confirmation) {
        if(self<=0||target<=0||self==target)throw new IllegalArgumentException("Свой пароль меняется в разделе «Изменить пароль».");
        return password(password,confirmation,"new_password");
    }
    private static JSONObject password(String password,String confirmation,String key) {
        if(!password.equals(confirmation))throw new IllegalArgumentException("Пароли не совпадают.");
        if(password.length()<10||password.length()>256)throw new IllegalArgumentException("Пароль должен содержать от 10 до 256 символов.");
        JSONObject body=new JSONObject();try{body.put(key,password);}catch(org.json.JSONException e){throw new IllegalStateException(e);}return body;
    }
}
