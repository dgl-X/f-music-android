package org.familymusic.client;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class UploadTransportTest {
    private final UploadOwner owner=new UploadOwner("https://music.example.com","music_session=fixture");
    private static final class Connection extends HttpURLConnection {
        int code=200;String response="{\"offset\":4,\"complete\":false}";boolean disconnected;
        Runnable onResponse=()->{};
        final ByteArrayOutputStream output=new ByteArrayOutputStream();
        Connection(URL url){super(url);}
        public int getResponseCode(){onResponse.run();return code;}
        public InputStream getInputStream(){return new ByteArrayInputStream(response.getBytes(StandardCharsets.UTF_8));}
        public InputStream getErrorStream(){return getInputStream();}
        public OutputStream getOutputStream(){return output;}
        public void connect(){}public boolean usingProxy(){return false;}public void disconnect(){disconnected=true;}
    }
    @Test public void binaryRequestPinsUrlCookieOriginAndRangeAndDisablesRedirects()throws Exception {
        Connection[] seen={null};
        UploadTransport transport=new UploadTransport(owner,()->true,url->{seen[0]=new Connection(url);return seen[0];});
        JSONObject result=transport.request("PUT","/uploads/abc-def",new byte[]{1,2,3,4},"application/octet-stream","bytes 0-3/8");
        Connection connection=seen[0];
        assertEquals("https://music.example.com/api/v1/uploads/abc-def",connection.getURL().toString());
        assertEquals(owner.cookie,connection.getRequestProperty("Cookie"));
        assertEquals(owner.origin,connection.getRequestProperty("Origin"));
        assertEquals("bytes 0-3/8",connection.getRequestProperty("Content-Range"));
        assertFalse(connection.getInstanceFollowRedirects());assertTrue(connection.disconnected);
        assertArrayEquals(new byte[]{1,2,3,4},connection.output.toByteArray());assertEquals(4,result.getInt("offset"));
    }
    @Test public void obsoleteOwnerIsRejectedBeforeOpeningAnyConnection() {
        AtomicInteger opened=new AtomicInteger();
        UploadTransport transport=new UploadTransport(owner,()->false,url->{opened.incrementAndGet();return new Connection(url);});
        assertThrows(IOException.class,()->transport.request("POST","/uploads",new byte[]{1},"application/json",null));
        assertEquals(0,opened.get());
    }
    @Test public void changeDuringConnectionCreationCannotSendTheBody() {
        AtomicBoolean current=new AtomicBoolean(true);Connection[] seen={null};
        UploadTransport transport=new UploadTransport(owner,current::get,url->{current.set(false);seen[0]=new Connection(url);return seen[0];});
        assertThrows(IOException.class,()->transport.request("POST","/uploads",new byte[]{1},"application/json",null));
        assertEquals(0,seen[0].output.size());assertTrue(seen[0].disconnected);
    }
    @Test public void lateResponseFromPreviousSessionIsNotApplied() {
        AtomicBoolean current=new AtomicBoolean(true);Connection[] seen={null};
        UploadTransport transport=new UploadTransport(owner,current::get,url->{Connection connection=new Connection(url);connection.onResponse=()->current.set(false);seen[0]=connection;return connection;});
        assertThrows(IOException.class,()->transport.request("GET","/uploads/abc-def",null,null,null));
        assertTrue(seen[0].disconnected);
    }
    @Test public void redirectOrServerErrorIsNotRetriedAutomatically() {
        for(int code:new int[]{302,401,403,409,500}) {
            AtomicInteger opened=new AtomicInteger();
            UploadTransport transport=new UploadTransport(owner,()->true,url->{opened.incrementAndGet();Connection connection=new Connection(url);connection.code=code;connection.response="{}";return connection;});
            assertThrows(IOException.class,()->transport.request("PUT","/uploads/abc-def",new byte[]{1},"application/octet-stream",null));
            assertEquals(1,opened.get());
        }
    }
    @Test public void oversizedAndMalformedResponseAreBounded() {
        for(String response:new String[]{"x".repeat(256*1024+1),"not-json"}) {
            Connection[] seen={null};
            UploadTransport transport=new UploadTransport(owner,()->true,url->{seen[0]=new Connection(url);seen[0].response=response;return seen[0];});
            assertThrows(IOException.class,()->transport.request("GET","/uploads/abc-def",null,null,null));
            assertTrue(seen[0].disconnected);
        }
    }
    @Test public void uploadOffsetMustBeAnAuthoritativeIntegerWithinTheFile()throws Exception {
        assertEquals(4,UploadProgress.start(new JSONObject().put("size",8).put("offset",4),8));
        assertThrows(IOException.class,()->UploadProgress.start(new JSONObject().put("size",9).put("offset",4),8));
        assertThrows(IOException.class,()->UploadProgress.start(new JSONObject().put("size",8).put("offset",9),8));
        assertThrows(IOException.class,()->UploadProgress.start(new JSONObject().put("size",8),8));
        assertThrows(IOException.class,()->UploadProgress.start(new JSONObject().put("size",8).put("offset",1.5),8));
    }
    @Test public void acknowledgementCannotSkipRepeatOrPrematurelyCompleteAChunk()throws Exception {
        assertEquals(4,UploadProgress.acknowledged(new JSONObject().put("offset",4),4,8));
        for(long offset:new long[]{0,3,5,99})
            assertThrows(IOException.class,()->UploadProgress.acknowledged(new JSONObject().put("offset",offset),4,8));
        assertThrows(IOException.class,()->UploadProgress.acknowledged(new JSONObject().put("offset",4).put("processing",true),4,8));
        assertEquals(8,UploadProgress.acknowledged(new JSONObject().put("offset",8).put("processing",true),8,8));
    }
}
