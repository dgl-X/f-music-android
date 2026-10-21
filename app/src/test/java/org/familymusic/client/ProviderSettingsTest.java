package org.familymusic.client;

import org.junit.Test;
import org.json.JSONObject;
import static org.junit.Assert.*;

public class ProviderSettingsTest {
    @Test public void emptyInputPreservesExistingSecret() {
        for(boolean recognition:new boolean[]{false,true}){
            JSONObject body=ProviderSettings.update(recognition,false,"   ",false);
            assertFalse(body.optBoolean("enabled"));assertEquals(1,body.length());
        }
    }
    @Test public void replacementAndExplicitRemovalUseProviderField() {
        assertEquals("example-key",ProviderSettings.update(true,true," example-key ",false).optString("client_key"));
        assertEquals("example-token",ProviderSettings.update(false,true,"example-token",false).optString("access_token"));
        assertEquals("",ProviderSettings.update(true,false,"",true).optString("client_key","missing"));
        assertEquals("",ProviderSettings.update(false,false,"",true).optString("access_token","missing"));
    }
    @Test public void ambiguousOrInvalidInputIsRejectedWithoutEchoingSecret() {
        for(String secret:new String[]{"tiny","invalid secret","x".repeat(129)}){
            try{ProviderSettings.update(true,true,secret,false);fail();}catch(IllegalArgumentException expected){assertFalse(expected.getMessage().contains(secret));}
        }
        try{ProviderSettings.update(false,true,"x".repeat(1025),false);fail();}catch(IllegalArgumentException expected){}
        try{ProviderSettings.update(true,true,"example-key",true);fail();}catch(IllegalArgumentException expected){}
    }
    @Test public void providerSettingsAreNativeAndAdminOnly() {
        for(String key:new String[]{"recognition","openvk"}){
            assertFalse(ServerSettingsCatalog.find(key).web);assertFalse(ServerSettingsCatalog.allowed(key,false));assertTrue(ServerSettingsCatalog.allowed(key,true));
        }
    }
}
