package tv.orbit.launcher;

import java.util.*;

public final class LayoutModelTest {
    static void check(boolean b,String msg) {if(!b) throw new AssertionError(msg);}
    public static void main(String[] args) {
        Layout l=new Layout();
        check(l.here().rows.equals(Arrays.asList("apps","inputs","mix")),"default order");
        check(l.motion && !l.strongMotion,"motion defaults");
        l.photo="photo-12345678-1234-1234-1234-123456789abc.jpg";
        l.here().names.put("group:1","~ ␞ ␟ : 9 🎬");
        l.here().groups.put("group:1",new ArrayList<>(Arrays.asList("a","b")));
        l.here().sizes.put("group:1",2);
        l.here().hiddenRows.put("mix",3);
        l.here().rows.add("group:1");
        l.nav.add(1,"saved");l.nav.add("settings");
        Layout copy=l.copy();
        check(copy.photo.equals(l.photo) && copy.here().names.equals(l.here().names),"arbitrary labels");
        check(copy.here().groups.equals(l.here().groups) && copy.here().sizes.equals(l.here().sizes),"groups");
        check(copy.here().hiddenRows.equals(l.here().hiddenRows),"hidden rows");
        check(Collections.frequency(copy.nav,"settings")==1 && copy.nav.get(copy.nav.size()-1).equals("settings"),"settings last");
        Layout old=new Layout();old.here().rows.clear();old.here().rows.add("mix");
        Layout migrated=Layout.decode(old.encodeLegacy());
        check(migrated.migrated && migrated.here().rows.equals(Arrays.asList("apps","inputs","mix")),"v1 default");
        old.here().rows.add("START");old.here().defaultPins=false;old.here().pins.add("missing");
        migrated=Layout.decode(old.encodeLegacy());
        check(!migrated.migrated && migrated.here().rows.equals(Arrays.asList("mix","START","apps")),"v1 custom");
        check(migrated.here().groups.get("apps").contains("missing"),"v1 pins");
        Layout fresh=new Layout();fresh.mode=2;
        check(fresh.here().rows.equals(Arrays.asList("mix","apps","inputs")),"cinema default order");
        fresh.wallpaper=4;fresh.photo="../../secret.jpg";fresh.dim=99;fresh.redAction=-1;
        Layout safe=fresh.copy();
        check(safe.photo.isEmpty() && safe.wallpaper==0 && safe.dim==1 && safe.redAction==0,"invalid values");
        Home h=new Home();h.update(l);
        check(h.row().key.equals("apps"),"empty applications fallback");
        l.here().groups.put("group:1",Arrays.asList("missing"));
        check(h.items(l.here(),"group:1").equals(Arrays.asList("missing")),"missing target preserved");
        l.wrap=true;h.update(l);
        h.select(h.rows.get(0),0);
        check(h.move(-1,0) && h.id().equals("settings"),"top wrap");
        emptyHomeNavigation();
        System.out.println("Layout model OK");
    }

    private static void emptyHomeNavigation() {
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
    }
}
