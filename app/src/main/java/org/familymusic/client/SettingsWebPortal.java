package org.familymusic.client;

import android.app.Activity;
import android.graphics.Color;
import android.net.Uri;
import android.net.http.SslError;
import android.webkit.CookieManager;
import android.webkit.SslErrorHandler;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.TextView;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

/** Same-origin settings only. No JS bridge, file access or credential-bearing URL. */
@androidx.media3.common.util.UnstableApi
final class SettingsWebPortal implements AutoCloseable {
    private final ServerSettingsActivity activity;
    private final WebView web;
    private final String origin,cookie,path;
    private final TextView error;
    private boolean closed;
    SettingsWebPortal(ServerSettingsActivity activity,String origin,String cookie,String path,TextView error){
        this.activity=activity;this.origin=origin;this.cookie=cookie;this.path=path;this.error=error;
        web=new WebView(activity);web.setBackgroundColor(Color.rgb(14,16,20));
        web.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        WebSettings settings=web.getSettings();settings.setJavaScriptEnabled(true);settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);settings.setAllowContentAccess(false);settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);settings.setSupportMultipleWindows(false);settings.setGeolocationEnabled(false);
        web.setWebChromeClient(new android.webkit.WebChromeClient(){
            @Override public boolean onShowFileChooser(WebView view,android.webkit.ValueCallback<Uri[]> callback,FileChooserParams params){
                activity.chooseWebFiles(callback,params.getAcceptTypes(),params.getMode()==FileChooserParams.MODE_OPEN_MULTIPLE);return true;
            }
        });
        settings.setMediaPlaybackRequiresUserGesture(true);settings.setCacheMode(WebSettings.LOAD_NO_CACHE);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web,false);
        web.setDownloadListener((url,agent,disposition,type,size)->error.setText("Загрузка файлов из настроек недоступна. Используй обычный браузер."));
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request){
                String target=request.getUrl().toString();
                if("familymusic-settings:close".equals(target)){activity.finish();return true;}
                if("familymusic-settings:preview".equals(target)){PlaybackService.pauseForSettingsPreview();return true;}
                if(!SettingsWebPolicy.navigation(origin,target)){error.setText("В этом экране доступны только настройки текущего сервера.");return true;}
                if(!"1".equals(request.getUrl().getQueryParameter("android_settings"))){
                    view.loadUrl(request.getUrl().buildUpon().appendQueryParameter("android_settings","1").build().toString());return true;
                }return false;
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView view,WebResourceRequest request){
                if(!SettingsWebPolicy.resource(origin,request.getUrl().toString()))return blocked();return null;
            }
            @Override public void onReceivedSslError(WebView view,SslErrorHandler handler,SslError ssl){handler.cancel();error.setText("Ошибка HTTPS-сертификата. Соединение остановлено.");}
            @Override public void onReceivedError(WebView view,WebResourceRequest request,android.webkit.WebResourceError problem){
                if(request.isForMainFrame())error.setText("Не удалось открыть WEB-настройки. Проверь соединение и версию сервера.");
            }
            @Override public void onReceivedHttpError(WebView view,WebResourceRequest request,WebResourceResponse response){
                if(response.getStatusCode()==401&&SettingsWebPolicy.sameOrigin(origin,request.getUrl().toString())&&request.getUrl().getPath().startsWith("/api/"))activity.runOnUiThread(()->activity.sessionExpired());
            }
            @Override public void onPageStarted(WebView view,String url,android.graphics.Bitmap icon){
                if(!SettingsWebPolicy.navigation(origin,url)){view.stopLoading();error.setText("Переход за пределы настроек остановлен.");}
            }
        });
    }
    WebView view(){return web;}
    void open(){
        if(!cookie.matches("music_session=[A-Za-z0-9_-]+")){error.setText("Не удалось передать текущий вход. Войди в приложение заново.");return;}
        CookieManager manager=CookieManager.getInstance();manager.setAcceptCookie(true);
        manager.removeAllCookies(removed->{
            if(closed)return;WebStorage.getInstance().deleteAllData();
            manager.setCookie(origin,cookie+"; Path=/; Secure; HttpOnly; SameSite=Strict",saved->{
                if(closed)return;
                if(!saved){error.setText("WebView не принял cookie текущего входа.");return;}
                web.loadUrl(Uri.parse(origin+"/settings/"+path).buildUpon().appendQueryParameter("android_settings","1").build().toString());
            });
        });
    }
    private static WebResourceResponse blocked(){return new WebResourceResponse("application/json","UTF-8",403,"Forbidden",java.util.Map.of("Cache-Control","no-store"),
        new ByteArrayInputStream("{\"error\":\"Доступно только из приложения или на текущем сервере\"}".getBytes(StandardCharsets.UTF_8)));}
    public void close(){
        if(closed)return;closed=true;web.stopLoading();web.removeAllViews();web.destroy();
        CookieManager.getInstance().removeAllCookies(null);WebStorage.getInstance().deleteAllData();
    }
}
