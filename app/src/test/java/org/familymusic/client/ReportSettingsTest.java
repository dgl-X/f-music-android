package org.familymusic.client;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class ReportSettingsTest {
    @Test public void reportsAreNativeAdminOnlyAndMutationsUseClosedStatuses() {
        assertFalse(ServerSettingsCatalog.find("reports").web);assertFalse(ServerSettingsCatalog.allowed("reports",false));
        assertTrue(ServerSettingsCatalog.allowed("reports",true));assertEquals("/admin/reports/42",ReportSettings.route(42));
        for(String status:new String[]{"new","viewed","fixed"})assertEquals(status,ReportSettings.update(status).optString("status"));
        try{ReportSettings.update("deleted");fail();}catch(IllegalArgumentException expected){}
        try{ReportSettings.route(0);fail();}catch(IllegalArgumentException expected){}
    }
    @Test public void filtersIgnoreMalformedRowsAndBoundResponseToOneHundred() throws Exception {
        JSONArray rows=new JSONArray().put("bad").put(new JSONObject().put("id",-1));
        for(int i=1;i<=200;i++)rows.put(new JSONObject().put("id",i).put("status",i%2==0?"fixed":"new"));
        assertEquals(98,ReportSettings.filter(rows,"all").size());assertEquals(49,ReportSettings.filter(rows,"new").size());
        assertTrue(ReportSettings.filter(rows,"unknown").isEmpty());assertTrue(ReportSettings.filter(null,"all").isEmpty());
    }
    @Test public void factsShowExpandedDiagnosticsWithoutUnknownOrNestedPayloads() throws Exception {
        JSONObject details=new JSONObject().put("track",new JSONObject().put("title","<b>literal</b>").put("server_duration_seconds",100).put("token","private-value"))
            .put("media",new JSONObject().put("seekable",false).put("selected_variant","original").put("headers",new JSONObject().put("cookie","private-value")))
            .put("connect",new JSONObject().put("remote",true).put("last_command_latency_ms",12));
        String facts=ReportSettings.facts(details);assertTrue(facts.contains("<b>literal</b>"));assertTrue(facts.contains("server_duration_seconds: 100"));
        assertTrue(facts.contains("seekable: false"));assertTrue(facts.contains("last_command_latency_ms: 12"));assertFalse(facts.contains("private-value"));
        assertEquals("—",ReportSettings.text(new JSONObject(),100));assertEquals("abc…",ReportSettings.text("abcdef",3));
    }
    @Test public void eventsArePagedAndTruncatedWithoutRenderingStructuredObjects() {
        JSONArray events=new JSONArray();for(int i=0;i<700;i++)events.put("event-"+i);
        String first=ReportSettings.events(events,0),second=ReportSettings.events(events,1),last=ReportSettings.events(events,99);
        assertTrue(first.contains("1. event-0\n"));assertFalse(first.contains("51. event-50\n"));assertTrue(second.startsWith("51. event-50\n"));
        assertTrue(last.contains("600. event-599\n"));assertFalse(last.contains("601."));
        assertTrue(ReportSettings.events(new JSONArray().put("x".repeat(2000)),0).length()<1100);
        assertFalse(ReportSettings.events(new JSONArray().put(new JSONObject()),0).contains("{}"));
    }
}
