package org.familymusic.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class ListControllerTest {
    static final class Harness implements ListController.Listener {
        final ArrayList<String> paths=new ArrayList<>(),visible=new ArrayList<>();
        final ArrayList<ApiClient.Callback> callbacks=new ArrayList<>();
        final ArrayList<ApiRequest> handles=new ArrayList<>();
        final ArrayDeque<Runnable> main=new ArrayDeque<>();
        boolean retained;int errors,offset,total;
        final ListController list=new ListController(new ReadScope((path,callback)->{paths.add(path);callbacks.add(callback);ApiRequest h=new ApiRequest();handles.add(h);return h;},main::add,()->true),this);
        public void loading(boolean first,boolean keep){if(first&&!keep)visible.clear();retained=keep;}
        public void loaded(List<JSONObject> items,boolean first,int offset,int total,boolean more){if(first)visible.clear();for(JSONObject item:items)visible.add(item.optString("id"));this.offset=offset;this.total=total;}
        public void failed(int code,String message,boolean keep){errors++;retained=keep;}
        void load(String key){list.load(new ListController.Source(key,offset->"/"+key+"?offset="+offset+"&limit=100"));}
        void pump(){while(!main.isEmpty())main.removeFirst().run();}
        void page(int index,int total,String... ids)throws Exception{
            JSONArray items=new JSONArray();for(String id:ids)items.put(new JSONObject().put("id",id));
            callbacks.get(index).success(new JSONObject().put("items",items).put("total",total));pump();
        }
    }
    @Test public void reverseResponsesNeverMixSources()throws Exception{
        Harness h=new Harness();h.load("liked");h.load("all");h.page(1,1,"new");h.page(0,1,"old");
        assertEquals(List.of("new"),h.visible);assertTrue(h.handles.get(0).isCancelled());
    }
    @Test public void repeatedScrollStartsOnlyOnePageAndUsesRawOffset()throws Exception{
        Harness h=new Harness();h.load("all");h.list.next();h.page(0,4,"a","b");h.list.next();h.list.next();
        assertEquals(2,h.paths.size());assertTrue(h.paths.get(1).contains("offset=2"));
        h.page(1,4,"c","d");assertFalse(h.list.hasMore());assertEquals(List.of("a","b","c","d"),h.visible);
    }
    @Test public void duplicatesAcrossPagesAreNotInsertedTwice()throws Exception{
        Harness h=new Harness();h.load("all");h.page(0,4,"a","b");h.list.next();h.page(1,4,"b","c");
        assertEquals(List.of("a","b","c"),h.visible);assertEquals(4,h.offset);
    }
    @Test public void oldQueuedPageIsDroppedImmediatelyBeforeDebounceRuns()throws Exception{
        Harness h=new Harness();h.load("first");h.callbacks.get(0).success(new JSONObject().put("items",new JSONArray().put(new JSONObject().put("id","old"))));
        h.list.invalidate();h.list.next();h.pump();assertTrue(h.visible.isEmpty());assertEquals(1,h.paths.size());
    }
    @Test public void refreshFailurePreservesLastSuccessfulDataAndNeedsExplicitRetry()throws Exception{
        Harness h=new Harness();h.load("all");h.page(0,1,"a");h.load("all");
        h.callbacks.get(1).failure(503,"Unavailable");h.pump();assertEquals(List.of("a"),h.visible);assertTrue(h.retained);
        h.list.next();assertEquals(2,h.paths.size());h.list.retry();h.list.retry();assertEquals(3,h.paths.size());
        h.page(2,1,"b");assertEquals(List.of("b"),h.visible);
    }
    @Test public void failedNextPageRetriesSameOffsetWithoutClearingRows()throws Exception{
        Harness h=new Harness();h.load("all");h.page(0,3,"a");h.list.next();h.callbacks.get(1).failure(0,"offline");h.pump();
        assertEquals(List.of("a"),h.visible);h.list.retry();assertEquals(h.paths.get(1),h.paths.get(2));h.page(2,3,"b","c");
        assertEquals(List.of("a","b","c"),h.visible);
    }
    @Test public void historyFilterDoesNotBecomePagingAndUsesCapturedQuery()throws Exception{
        Harness h=new Harness();h.list.load(new ListController.Source("history:match",offset->"/history",false,item->item.optString("id").contains("match")));
        h.page(0,100,"no","match");h.list.next();assertEquals(List.of("match"),h.visible);assertEquals(1,h.paths.size());
    }
    @Test public void emptyPageStopsEvenWhenServerClaimsMore()throws Exception{
        Harness h=new Harness();h.load("all");h.callbacks.get(0).success(new JSONObject().put("items",new JSONArray()).put("has_more",true).put("total",100));h.pump();
        assertFalse(h.list.hasMore());h.list.next();assertEquals(1,h.paths.size());
    }
    @Test public void closeDiscardsLatePageAndRejectsFurtherLoads()throws Exception{
        Harness h=new Harness();h.load("all");h.list.close();h.page(0,1,"late");h.load("liked");h.list.retry();
        assertTrue(h.visible.isEmpty());assertEquals(1,h.paths.size());assertTrue(h.handles.get(0).isCancelled());
    }
    @Test public void failedDifferentSourceCannotPretendOldRowsBelongToNewSource()throws Exception{
        Harness h=new Harness();h.load("all");h.page(0,1,"a");h.load("liked");h.callbacks.get(1).failure(403,"denied");h.pump();
        assertFalse(h.retained);assertTrue(h.visible.isEmpty());assertEquals(1,h.errors);
    }
}
