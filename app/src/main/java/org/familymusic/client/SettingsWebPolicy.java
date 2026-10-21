package org.familymusic.client;

import java.net.URI;

final class SettingsWebPolicy {
    static boolean sameOrigin(String origin,String target){
        try {
            URI base=new URI(origin),url=new URI(target);
            return "https".equals(base.getScheme())&&base.getHost()!=null&&"https".equals(url.getScheme())&&url.getRawUserInfo()==null&&url.getHost()!=null
                &&url.getHost().equalsIgnoreCase(base.getHost())
                &&(url.getPort()==-1?443:url.getPort())==(base.getPort()==-1?443:base.getPort());
        }catch(Exception ignored){return false;}
    }
    static boolean navigation(String origin,String target){
        if(!sameOrigin(origin,target))return false;
        try {String path=new URI(target).getPath();
            if("/settings".equals(path))return true;
            for(ServerSettingsCatalog.Section section:ServerSettingsCatalog.SECTIONS)if(("/settings/"+section.path).equals(path))return true;
        }catch(Exception ignored){}return false;
    }
    static boolean resource(String origin,String target){
        if(!sameOrigin(origin,target))return false;
        try{
            String path=new URI(target).getPath();
            // Authentication stays native, not a second independent WEB login.
            if(path.matches("/api/(v1/)?(login|logout|register|setup)/?"))return false;
            if(path.matches("/api/(v1/)?connect/.*")&&!path.endsWith("/connect/settings"))return false;
            if(path.matches("/api/(v1/)?(playback-state|history)/?"))return false;
            return !path.matches("/api/(v1/)?statistics/events/?");
        }catch(Exception ignored){return false;}
    }
}
