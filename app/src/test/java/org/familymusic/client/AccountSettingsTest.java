package org.familymusic.client;

import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class AccountSettingsTest {
    @Test public void createOnlySendsAccountFieldsWithoutRoleOrConfirmation() {
        JSONObject body=AccountSettings.create(" example.user "," Имя "," test-password "," test-password ");
        assertEquals("example.user",body.optString("username"));assertEquals("Имя",body.optString("display_name"));
        assertEquals(" test-password ",body.optString("password"));assertEquals(3,body.length());
        assertFalse(body.has("is_admin"));
    }
    @Test public void emptyDisplayNameAndBoundaryLengthsAreAccepted() {
        assertEquals("",AccountSettings.create("abc","","x".repeat(10),"x".repeat(10)).optString("display_name"));
        assertEquals(256,AccountSettings.reset(1,2,"x".repeat(256),"x".repeat(256)).optString("new_password").length());
    }
    @Test public void rejectsInvalidLoginsNamesAndPasswordsWithoutEchoingSecrets() {
        for(String login:new String[]{"ab","a".repeat(33),"кириллица","has space","../bad"}){
            try{AccountSettings.create(login,"","example-password","example-password");fail();}catch(IllegalArgumentException expected){}
        }
        try{AccountSettings.create("example","x".repeat(81),"example-password","example-password");fail();}catch(IllegalArgumentException expected){}
        for(String password:new String[]{"x".repeat(9),"x".repeat(257)}){
            try{AccountSettings.reset(1,2,password,password);fail();}catch(IllegalArgumentException expected){assertFalse(expected.getMessage().contains(password));}
        }
        try{AccountSettings.reset(1,2,"example-password","different-password");fail();}catch(IllegalArgumentException expected){assertFalse(expected.getMessage().contains("example-password"));}
    }
    @Test public void resetRequiresDifferentValidUserAndOnlySendsNewPassword() {
        for(long[] ids:new long[][]{{1,1},{0,2},{1,0},{1,-2}}){
            try{AccountSettings.reset(ids[0],ids[1],"example-password","example-password");fail();}catch(IllegalArgumentException expected){}
        }
        JSONObject body=AccountSettings.reset(1,2,"example-password","example-password");
        assertEquals(1,body.length());assertEquals("example-password",body.optString("new_password"));
    }
    @Test public void usersScreenIsNativeAndAdminOnly() {
        assertFalse(ServerSettingsCatalog.find("users").web);assertFalse(ServerSettingsCatalog.allowed("users",false));assertTrue(ServerSettingsCatalog.allowed("users",true));
    }
}
