package org.familymusic.client;

import android.app.Application;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class ServerSettingsActivityTest {
    @Test public void settingsActivityIsNotExportedAndRequiresAnExistingLogin() throws Exception {
        Application app=RuntimeEnvironment.getApplication();app.getSharedPreferences("session",Context.MODE_PRIVATE).edit().clear().commit();
        assertFalse(app.getPackageManager().getActivityInfo(new ComponentName(app,ServerSettingsActivity.class),0).exported);
        try(var activity=Robolectric.buildActivity(ServerSettingsActivity.class,new Intent(app,ServerSettingsActivity.class).putExtra("section","listening")).create()){
            assertTrue(activity.get().isFinishing());
        }
    }
    @Test public void malformedSectionCannotCreateAnArbitraryBrowserAndRoleParsingFailsClosed() throws Exception {
        Application app=RuntimeEnvironment.getApplication();
        app.getSharedPreferences("session",Context.MODE_PRIVATE).edit().putString("cookie","music_session=fixture").commit();
        try(var activity=Robolectric.buildActivity(ServerSettingsActivity.class,new Intent(app,ServerSettingsActivity.class).putExtra("section","https://other.example.com")).create()){
            assertTrue(activity.get().isFinishing());
        }
        assertFalse(ServerSettingsActivity.isAdmin(new JSONObject()));assertFalse(ServerSettingsActivity.isAdmin(new JSONObject().put("is_admin",0)));
        assertTrue(ServerSettingsActivity.isAdmin(new JSONObject().put("is_admin",1)));
    }
    @Test public void libraryScopeIsAClosedEnumWithTheExistingDefault() {
        AppSettings settings=new AppSettings(RuntimeEnvironment.getApplication());
        assertEquals("all",settings.libraryScope());settings.putString("library_scope","local");assertEquals("local",settings.libraryScope());
        settings.putString("library_scope","remote");assertEquals("remote",settings.libraryScope());
        settings.putString("library_scope","local&limit=99999");assertEquals("all",settings.libraryScope());
    }
    @Test public void scopeAppliesToLibraryAndQueueButNeverSplitsFavorites() throws Exception {
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).get();
        AppSettings settings=new AppSettings(RuntimeEnvironment.getApplication());settings.putString("library_scope","local");
        java.lang.reflect.Field prefs=MainActivity.class.getDeclaredField("settings");prefs.setAccessible(true);prefs.set(activity,settings);
        activity.librarySection().likedOnly = false;
        java.lang.reflect.Method query=MainActivity.class.getDeclaredMethod("libraryQuery",String.class,boolean.class,int.class,int.class,String.class);query.setAccessible(true);
        java.lang.reflect.Method source=MainActivity.class.getDeclaredMethod("currentQueueSource");source.setAccessible(true);
        String local=source.invoke(activity).toString();assertTrue(query.invoke(activity,"newest",true,0,50,"").toString().contains("scope=local"));
        assertEquals(local,source.invoke(activity));settings.putString("library_scope","remote");assertNotEquals(local,source.invoke(activity));
        activity.librarySection().likedOnly = true;assertFalse(query.invoke(activity,"newest",true,0,50,"").toString().contains("scope="));assertEquals("Мне нравится",source.invoke(activity));
    }
    private static final class Screen implements AutoCloseable {
        final org.robolectric.android.controller.ActivityController<ServerSettingsActivity> lifecycle;
        final ServerSettingsActivity activity;
        final java.util.ArrayList<String> paths=new java.util.ArrayList<>();
        final java.util.ArrayList<ApiClient.Callback> callbacks=new java.util.ArrayList<>();
        final android.content.SharedPreferences session;
        Screen(String section) throws Exception {
            Application app=RuntimeEnvironment.getApplication();session=app.getSharedPreferences("session",Context.MODE_PRIVATE);
            session.edit().putString("cookie","music_session=fixture").commit();
            lifecycle=Robolectric.buildActivity(ServerSettingsActivity.class,new Intent(app,ServerSettingsActivity.class).putExtra("section",section)).create();activity=lifecycle.get();
            java.lang.reflect.Field field=ServerSettingsActivity.class.getDeclaredField("requests");field.setAccessible(true);
            ((SettingsRequests)field.get(activity)).close();
            java.lang.reflect.Method valid=ServerSettingsActivity.class.getDeclaredMethod("valid");valid.setAccessible(true);
            SettingsRequests fake=new SettingsRequests((method,path,body,callback)->{paths.add(path);callbacks.add(callback);return new ApiRequest();},
                callback->new android.os.Handler(android.os.Looper.getMainLooper()).post(callback),()->{
                    try{return (boolean)valid.invoke(activity);}catch(Exception error){throw new AssertionError(error);}
                });
            field.set(activity,fake);
            java.lang.reflect.Method authorize=ServerSettingsActivity.class.getDeclaredMethod("authorizeAndShow");authorize.setAccessible(true);authorize.invoke(activity);
            lifecycle.start().resume();
        }
        void idle(){org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();}
        void authorize() throws Exception {callbacks.get(0).success(new JSONObject().put("id",1).put("is_admin",0));idle();}
        public void close(){lifecycle.pause().stop().destroy();}
    }
    @Test public void failedInitialAuthorizationRetryStillChecksMeBeforeAdminEndpoints() throws Exception {
        try(Screen screen=new Screen("statistics")){
            assertEquals(java.util.List.of("/me"),screen.paths);
            screen.callbacks.get(0).failure(0,"offline");screen.idle();
            java.util.ArrayList<android.view.View> buttons=new java.util.ArrayList<>();
            screen.activity.findViewById(android.R.id.content).findViewsWithText(buttons,"Обновить данные",android.view.View.FIND_VIEWS_WITH_TEXT);
            assertEquals(1,buttons.size());buttons.get(0).performClick();
            assertEquals(java.util.List.of("/me","/me"),screen.paths);
            screen.callbacks.get(1).success(new JSONObject().put("id",1).put("is_admin",0));screen.idle();
            assertEquals(2,screen.paths.size());
        }
    }
    @Test public void sharedHeaderSeparatesBackTitleAndContentAcrossSections() throws Exception {
        for (String section : java.util.List.of("listening", "password")) {
            try (Screen screen = new Screen(section)) {
                java.lang.reflect.Field field = ServerSettingsActivity.class.getDeclaredField("screen");
                field.setAccessible(true);
                android.widget.LinearLayout root = (android.widget.LinearLayout) field.get(screen.activity);
                android.view.ViewGroup header = (android.view.ViewGroup) root.getChildAt(0);
                assertTrue(((android.widget.LinearLayout.LayoutParams) header.getLayoutParams()).bottomMargin > 0);
                assertTrue(((android.widget.LinearLayout.LayoutParams) header.getChildAt(1).getLayoutParams()).getMarginStart() > 0);
            }
        }
    }
    @Test public void stoppedSettingsDeferResultUntilStartedWithoutResendingMutation() throws Exception {
        try(Screen screen=new Screen("password")){
            screen.authorize();java.util.concurrent.atomic.AtomicInteger applied=new java.util.concurrent.atomic.AtomicInteger();
            screen.activity.request("PUT","/me/password",new JSONObject(),value->applied.incrementAndGet());
            screen.lifecycle.pause().stop();screen.callbacks.get(1).success(new JSONObject());screen.idle();assertEquals(0,applied.get());
            screen.lifecycle.start().resume();screen.idle();assertEquals(1,applied.get());assertEquals(2,screen.paths.size());
        }
    }
    @Test public void oldUnauthorizedResponseNeverClearsTheNewAccount() throws Exception {
        try(Screen screen=new Screen("password")){
            screen.authorize();screen.activity.request("GET","/me",null,value->fail("Stale callback"));
            screen.lifecycle.pause().stop();screen.callbacks.get(1).failure(401,"expired");screen.idle();
            screen.session.edit().putString("cookie","music_session=another").commit();
            screen.lifecycle.start().resume();screen.idle();
            assertEquals("music_session=another",screen.session.getString("cookie",""));assertTrue(screen.activity.isFinishing());
        }
    }
    @Test public void destroyedScreenNeverAppliesLateSuccessOrSignsOut() throws Exception {
        Screen screen=new Screen("password");screen.authorize();
        java.util.concurrent.atomic.AtomicInteger applied=new java.util.concurrent.atomic.AtomicInteger();
        screen.activity.request("GET","/me",null,value->applied.incrementAndGet());screen.close();
        screen.callbacks.get(1).success(new JSONObject());screen.callbacks.get(1).failure(401,"late");screen.idle();
        assertEquals(0,applied.get());assertEquals("music_session=fixture",screen.session.getString("cookie",""));
    }
    @Test public void switchingServerRejectsOldReplyWithoutClearingTheNewLogin() throws Exception {
        try(Screen screen=new Screen("password")){
            screen.authorize();screen.activity.request("GET","/me",null,value->fail("Old server callback"));screen.lifecycle.pause().stop();
            ApiClient other=new ApiClient(RuntimeEnvironment.getApplication());String previous=other.origin();
            try{
                other.setOrigin("https://another.example");screen.session.edit().putString("cookie","music_session=newserver").commit();
                screen.callbacks.get(1).failure(401,"old server");screen.idle();screen.lifecycle.start().resume();screen.idle();
                assertEquals("music_session=newserver",screen.session.getString("cookie",""));assertTrue(screen.activity.isFinishing());
            }finally{other.setOrigin(previous);other.close();}
        }
    }
}
