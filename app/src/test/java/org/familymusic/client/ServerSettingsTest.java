package org.familymusic.client;

import org.json.JSONObject;
import org.json.JSONArray;
import org.junit.Test;
import static org.junit.Assert.*;

public class ServerSettingsTest {
    private static final String ORIGIN="https://music.example.com";
    @Test public void catalogCoversWebSectionsAndEnforcesRoles() {
        for(String key:java.util.List.of("listening","connect","password"))assertTrue(ServerSettingsCatalog.allowed(key,false));
        for(String key:java.util.List.of("statistics","usage","registration","users","recognition","openvk","reports")){
            assertFalse(ServerSettingsCatalog.allowed(key,false));assertTrue(ServerSettingsCatalog.allowed(key,true));
        }
        assertFalse(ServerSettingsCatalog.allowed("unknown",true));
        for(String key:java.util.List.of("duplicates","federation","recognition-queue")){
            assertNull(ServerSettingsCatalog.find(key));assertFalse(ServerSettingsCatalog.allowed(key,true));
            assertFalse(SettingsWebPolicy.navigation(ORIGIN,ORIGIN+"/settings/"+key));
        }
        assertFalse(ServerSettingsCatalog.find("listening").web);
    }
    @Test public void onlyExactHttpsOriginAndSettingsNavigationAreAllowed() {
        assertTrue(SettingsWebPolicy.navigation(ORIGIN,ORIGIN+"/settings/statistics?android_settings=1"));
        assertTrue(SettingsWebPolicy.navigation(ORIGIN+":8443",ORIGIN+":8443/settings"));
        assertFalse(SettingsWebPolicy.navigation(ORIGIN+":8443",ORIGIN+"/settings"));
        for(String url:java.util.List.of("http://music.example.com/settings","https://music.example.com.evil/settings",
            "https://music.example.com:8443/settings","https://user@music.example.com/settings","file:///settings",
            "javascript:alert(1)",ORIGIN+"/tracks",ORIGIN+"/settings/../settings/users",ORIGIN+"/settings/%2e%2e/users"))
            assertFalse(url,SettingsWebPolicy.navigation(ORIGIN,url));
    }
    @Test public void portalCannotCreatePlaybackOrSeparateLoginButCanSaveSettings() {
        assertTrue(SettingsWebPolicy.resource(ORIGIN,ORIGIN+"/api/v1/admin/federation"));
        assertTrue(SettingsWebPolicy.resource(ORIGIN,ORIGIN+"/api/v1/connect/settings"));
        assertTrue(SettingsWebPolicy.resource(ORIGIN,ORIGIN+"/api/v1/setup/status"));
        for(String path:java.util.List.of("/api/v1/login","/api/logout","/api/v1/register","/api/v1/setup",
            "/api/v1/connect/events","/api/v1/connect/devices","/api/v1/statistics/events","/api/v1/playback-state","/api/v1/history"))assertFalse(SettingsWebPolicy.resource(ORIGIN,ORIGIN+path));
        assertFalse(SettingsWebPolicy.resource(ORIGIN,"https://other.example.com/api/v1/me"));
    }
    @Test public void measuredMinutesNeverComeFromHistoricalCounts() throws Exception {
        JSONObject legacy=new JSONObject().put("summary",new JSONObject().put("recorded_plays",100000));
        JSONObject measured=new JSONObject().put("listening_seconds",0).put("qualified_plays",0);
        java.util.List<SettingsStatistics.Group> groups=SettingsStatistics.listening(legacy,measured,false);
        assertTrue(groups.get(0).rows.contains("Проиграно\n0 сек."));
        assertTrue(groups.get(1).rows.contains("Отметок воспроизведения\n100000"));
    }
    @Test public void personalTopsAreBoundedAndAdministrativeOutputHasNoPersonalData() throws Exception {
        JSONArray rows=new JSONArray();for(int i=0;i<100;i++)rows.put(new JSONObject().put("title","Private title").put("artist","Private artist").put("elapsed_ms",60000));
        JSONObject measured=new JSONObject().put("top_tracks",rows);
        assertEquals(10,SettingsStatistics.listening(new JSONObject(),measured,false).get(2).rows.size());
        StringBuilder admin=new StringBuilder();for(SettingsStatistics.Group group:SettingsStatistics.listening(new JSONObject(),measured,true))admin.append(group.rows);
        assertFalse(admin.toString().contains("Private title"));assertFalse(admin.toString().contains("Private artist"));
    }
    @Test public void queueCountsKeepStatusesInsteadOfCallingCompletedJobsActive() throws Exception {
        JSONObject metrics=new JSONObject("{\"queues\":{\"uploads\":{\"queued\":{\"count\":2},\"done\":{\"count\":5}}}}");
        String text=SettingsStatistics.server(new JSONObject(),metrics).get(3).rows.toString();
        assertTrue(text.contains("queued: 2"));assertTrue(text.contains("done: 5"));
    }
    @Test public void invalidNumbersAndMissingOptionalFieldsDoNotCrashRendering() {
        assertEquals("0 сек.",SettingsStatistics.duration(Double.NaN));assertEquals("0.0 Б",SettingsStatistics.bytes(Double.POSITIVE_INFINITY));
        assertEquals("1 мин. 5 сек.",SettingsStatistics.duration(65));
        assertFalse(SettingsStatistics.server(new JSONObject(),new JSONObject()).isEmpty());
    }
}
