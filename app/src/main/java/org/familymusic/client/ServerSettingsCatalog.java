package org.familymusic.client;

import java.util.List;

/** One role-aware inventory for Android and the reused WEB administration screens. */
final class ServerSettingsCatalog {
    static final class Section {
        final String key,title,path;
        final boolean admin,web;
        Section(String key,String title,boolean admin,boolean web,String path) {
            this.key=key;this.title=title;this.admin=admin;this.web=web;this.path=path;
        }
    }
    static final List<Section> SECTIONS=List.of(
        new Section("listening","Моя статистика",false,false,"listening"),
        new Section("connect","Family Music Connect",false,false,"connect"),
        new Section("password","Изменить пароль",false,false,"password"),
        new Section("statistics","Состояние сервера",true,false,"statistics"),
        new Section("usage","Использование сервера",true,false,"usage"),
        new Section("registration","Регистрация",true,false,"registration"),
        new Section("users","Аккаунты",true,false,"users"),
        new Section("recognition","Автораспознавание",true,false,"recognition"),
        new Section("openvk","OpenVK",true,false,"openvk"),
        new Section("reports","Отчёты об ошибках",true,false,"reports"),
        new Section("web-statistics","Полная WEB-диагностика",true,true,"statistics")
    );
    static Section find(String key) { for(Section value:SECTIONS)if(value.key.equals(key))return value;return null; }
    static boolean allowed(String key,boolean admin) { Section value=find(key);return value!=null&&(!value.admin||admin); }
}
