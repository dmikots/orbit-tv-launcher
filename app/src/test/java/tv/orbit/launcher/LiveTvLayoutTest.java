package tv.orbit.launcher;

import java.util.Arrays;
import java.util.Collections;

public final class LiveTvLayoutTest {
    public static void main(String[] args) {
        Layout fresh = new Layout();
        assert fresh.nav.equals(Arrays.asList("home", "search", "all", "livetv", "timer", "settings"));

        String oldNav = "1:74:home5:saved6:search3:all6:livetv5:timer8:settings";
        String legacyNav = "1:64:home5:saved6:search3:all5:timer8:settings";
        fresh.nav.add(1, "saved");
        fresh.navNames.put("saved", "Избранное");
        String saved = fresh.encode();
        assert saved.contains(oldNav);
        Layout migrated = Layout.decode(saved.replace(oldNav, legacyNav));
        assert migrated.nav.equals(fresh.nav);
        assert "Избранное".equals(migrated.navNames.get("saved"));

        migrated.nav.remove("livetv");
        migrated = migrated.copy();
        assert !migrated.nav.contains("livetv");
        assert migrated.nav.get(migrated.nav.size() - 2).equals("timer");
        assert migrated.nav.get(migrated.nav.size() - 1).equals("settings");
        WidgetOrder.insert(migrated, "livetv");
        assert Collections.frequency(migrated.copy().nav, "livetv") == 1;

        Home home = new Home();
        Layout noContent = new Layout();
        noContent.content = false;
        noContent.here().showApps = false;
        home.update(noContent);
        assert home.row().key.equals("apps");
        assert home.row().ids.equals(Collections.singletonList("all"));
        assert !home.move(0, 1);
        for (int mode = 0; mode < Layout.NAMES.length; mode++) {
            noContent.mode = mode;
            home.update(noContent);
            assert home.rows.stream().noneMatch(r -> r.key.equals("footer") || r.ids.contains("edit"));
        }
        System.out.println("Live TV layout migration and home navigation OK");
    }
}
