package tv.orbit.launcher;

import java.util.*;
import tv.orbit.launcher.domain.FilmFixtures;

public final class HomeLoadingTest {
    static void check(boolean b,String msg) {if(!b) throw new AssertionError(msg);}
    public static void main(String[] args) {
        Layout l=new Layout();l.mode=2;l.wrap=true;
        Home h=new Home();h.films=FilmFixtures.all();h.update(l);
        check(h.rows.get(1).key.equals("hero") && h.rows.get(2).key.equals("mix"),"hero first");
        check(h.rows.get(3).key.equals("apps"),"apps after cinema");
        l.here().groups.put("apps",new ArrayList<>(Arrays.asList("missing:app")));
        l.here().groups.put("inputs",new ArrayList<>(Arrays.asList("missing:input")));
        l.here().start="missing:input";l.here().startRow="inputs";
        h.reset();h.update(l);
        check(h.id().equals("missing:input"),"missing pin retains position");
        check(h.items(l.here(),"inputs").remove("missing:input"),"missing input can be removed");
        l.here().groups.get("inputs").clear();
        h.update(l);
        check(h.row().ids.contains(h.id()),"focus survives removal");
        check(h.items(l.here(),"apps").contains("missing:app"),"missing app remains editable");
        check(l.here().groups.get("apps").remove("missing:app"),"remove missing app");
        h.reset();h.update(l);
        check(h.move(0,-1),"top");
        h.select(h.rows.get(0),0);
        check(h.move(-1,0) && h.id().equals("settings"),"wrap");
        System.out.println("Home loading OK");
    }
}
