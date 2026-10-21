package org.familymusic.client;

import android.app.Application;
import android.content.Context;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

/** Real HTTP stack on loopback only. Test injection does not relax production HTTPS policy. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class ApiClientSocketTest {
    private static final class Response implements ApiClient.Callback {
        final CountDownLatch done=new CountDownLatch(1);volatile int status=-1,calls;
        public void success(JSONObject json){calls++;status=200;done.countDown();}
        public void failure(String message){failure(0,message);}
        public void failure(int code,String message){calls++;status=code;done.countDown();}
    }
    private static final class Server implements AutoCloseable {
        final ServerSocket socket;
        final ExecutorService worker=Executors.newSingleThreadExecutor();
        final ExecutorService network=Executors.newFixedThreadPool(2);
        final CountDownLatch headersSent=new CountDownLatch(1);
        final CountDownLatch releaseBody=new CountDownLatch(1);
        final List<String> headers=new ArrayList<>();
        final Future<?> served;
        final ApiClient api;
        Server(int code,boolean slow)throws Exception{
            socket=new ServerSocket(0,1,InetAddress.getByName("127.0.0.1"));socket.setSoTimeout(5000);
            Context context=RuntimeEnvironment.getApplication();
            context.getSharedPreferences("session",Context.MODE_PRIVATE).edit().clear()
                .putString("server_origin","https://music.example.com").putString("cookie","music_session=socket_fixture").commit();
            api=new ApiClient(context,network,original->{
                assertTrue(original.startsWith("https://music.example.com/api/v1/"));
                return (HttpURLConnection)new URL("http://127.0.0.1:"+socket.getLocalPort()+"/fixture").openConnection();
            },connection->{assertTrue(AsyncDisconnect.close(connection));});
            served=worker.submit(()->{
                try(Socket client=socket.accept()){
                    client.setSoTimeout(5000);
                    BufferedReader input=new BufferedReader(new InputStreamReader(client.getInputStream(),StandardCharsets.US_ASCII));
                    String line;while((line=input.readLine())!=null&&!line.isEmpty())headers.add(line);
                    String response="HTTP/1.1 "+code+" Fixture\r\nContent-Length: 2\r\nContent-Type: application/json\r\n"
                        +"Set-Cookie: music_session=untrusted_fixture; Path=/\r\nLocation: https://redirect.example.invalid/\r\nConnection: close\r\n\r\n";
                    client.getOutputStream().write(response.getBytes(StandardCharsets.US_ASCII));
                    client.getOutputStream().write('{');client.getOutputStream().flush();headersSent.countDown();
                    if(slow&&!releaseBody.await(5,TimeUnit.SECONDS))throw new AssertionError("Body release timed out");
                    client.getOutputStream().write('}');client.getOutputStream().flush();
                }catch(java.io.IOException error){if(!slow)throw new RuntimeException(error);}
                catch(InterruptedException error){Thread.currentThread().interrupt();}
            });
        }
        public void close()throws Exception{
            releaseBody.countDown();api.close();socket.close();worker.shutdownNow();network.shutdownNow();
            assertTrue(worker.awaitTermination(5,TimeUnit.SECONDS));assertTrue(network.awaitTermination(5,TimeUnit.SECONDS));
        }
    }
    @Test public void realUnauthorizedPreservesStatusAndDoesNotAcceptCookie()throws Exception{
        try(Server server=new Server(401,false)){
            Response response=new Response();server.api.get("/me",response);
            assertTrue(response.done.await(5,TimeUnit.SECONDS));server.served.get(5,TimeUnit.SECONDS);
            assertEquals(401,response.status);assertEquals(1,response.calls);
            assertEquals("music_session=socket_fixture",server.api.cookie());
            assertTrue(server.headers.stream().anyMatch(value->value.equalsIgnoreCase("Cookie: music_session=socket_fixture")));
        }
    }
    @Test public void realRedirectIsReturnedInsteadOfFollowed()throws Exception{
        try(Server server=new Server(307,false)){
            Response response=new Response();server.api.get("/library",response);
            assertTrue(response.done.await(5,TimeUnit.SECONDS));server.served.get(5,TimeUnit.SECONDS);
            assertEquals(307,response.status);assertEquals(1,response.calls);
        }
    }
    @Test public void realSlowBodyCancellationSuppressesDeliveryAndReleasesOwner()throws Exception{
        try(Server server=new Server(200,true)){
            Response response=new Response();ApiRequest request=server.api.sessionRequest("GET","/library",null,server.api.origin(),server.api.cookie(),response);
            assertTrue(server.headersSent.await(5,TimeUnit.SECONDS));
            request.cancel();assertTrue(request.isCancelled());assertEquals(1,server.releaseBody.getCount());
            server.releaseBody.countDown();server.served.get(5,TimeUnit.SECONDS);
            server.api.finish();assertTrue(server.network.awaitTermination(5,TimeUnit.SECONDS));
            assertEquals(0,response.calls);assertEquals(0,server.api.pendingRequests());assertEquals("music_session=socket_fixture",server.api.cookie());
        }
    }
}
