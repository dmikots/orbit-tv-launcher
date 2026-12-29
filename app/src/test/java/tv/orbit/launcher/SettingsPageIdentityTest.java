package tv.orbit.launcher;

import tv.orbit.launcher.MainActivity.Page;

public final class SettingsPageIdentityTest {
    public static void main(String[] args) {
        Page settings=new Page("Настройки","",p->{},Page.Kind.SETTINGS_ROOT);
        settings.add("Главный экран",()->{});
        settings.add("Пульт и запуск",()->{});
        assert settings.showsHomeLayout();
        settings.position=1;
        assert !settings.showsHomeLayout();

        Page modes=new Page("Главный экран","",p->{},Page.Kind.HOME_LAYOUT);
        assert modes.showsHomeLayout();
        for(String rowName:new String[]{"Настройки","Главный экран"}) {
            Page row=new Page(rowName,"Настройки ряда",p->{});
            row.previewKey="group:example";
            row.add("Главный экран",()->{});
            assert row.kind==Page.Kind.DEFAULT;
            assert !row.showsHomeLayout();
        }
        System.out.println("SettingsPageIdentityTest passed");
    }
}
