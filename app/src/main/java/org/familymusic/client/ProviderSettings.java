package org.familymusic.client;

import org.json.JSONObject;

/** Secret update semantics: omission preserves, empty value explicitly removes. */
final class ProviderSettings {
    static JSONObject update(boolean recognition, boolean enabled, String input, boolean remove) {
        String secret=input==null?"":input.trim();
        if(remove&&!secret.isEmpty())throw new IllegalArgumentException("Выбери замену или удаление ключа, не оба действия.");
        if(!secret.isEmpty()&&(recognition?!secret.matches("[A-Za-z0-9_-]{6,128}"):secret.length()>1024))
            throw new IllegalArgumentException(recognition?"Некорректный Client API key AcoustID.":"Токен не должен превышать 1024 символа.");
        JSONObject body=new JSONObject();
        try {
            body.put("enabled",enabled);
            if(remove||!secret.isEmpty())body.put(recognition?"client_key":"access_token",remove?"":secret);
        } catch(org.json.JSONException impossible) { throw new IllegalStateException(impossible); }
        return body;
    }
}
