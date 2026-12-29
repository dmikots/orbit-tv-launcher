package tv.orbit.launcher;

import java.util.*;
import tv.orbit.launcher.domain.*;

public final class HomeNavigationTest {
    static void check(boolean ok,String message) { if(!ok) throw new AssertionError(message); }
    public static void main(String[] args) {
        Layout l=new Layout();
        Home empty=new Home();
        empty.update(l);
        check(empty.row().key.equals("apps"),"empty content goes to apps");
        check(empty.id().equals("all"),"empty apps has usable action");
        check(empty.move(0,-1),"return to top");
        check(empty.move(0,1)&&empty.id().equals("all"),"return from top");

        Home h=new Home();h.films=FilmFixtures.all();
        // Default applications already precede the catalog.
        h.update(l);
        check(h.row().key.equals("apps"),"apps first");
        check(h.move(0,1)&&h.row().key.equals("mix"),"apps to films");
        String selected=h.id();
        check(h.move(1,0),"long row horizontal");
        String moved=h.id();
        check(h.move(0,-1)&&h.row().key.equals("apps"),"up to apps");
        check(h.move(0,1)&&h.id().equals(moved),"remember film");
        l.here().hide.addAll(Arrays.asList("START","IVI","KINOPOISK","OKKO","KION","WINK","RUTUBE"));
        h.update(l);
        check(h.rows.stream().noneMatch(r->r.key.equals("mix")),"missing sources hide row");
        check(h.row().ids.size()>0 && h.id()!=null,"focus survives removed row");

        l.mode=1;h.reset();h.update(l);
        check(h.move(1,0),"top right");
        check(h.move(0,1)&&h.column(h.row())==1,"down same column");
        check(h.move(-1,0)&&h.column(h.row())==0,"bottom left");
        check(h.move(0,-1)&&h.column(h.row())==0,"up same column");
        check(h.move(0,1)&&h.column(h.row())==0,"down same column on revisit");
        check(h.move(1,0)&&h.move(0,-1)&&h.column(h.row())==1,"right column return");
        l.here().slots.set(0,"search");
        l.here().slots.set(1,"search");
        h.update(l);
        h.select(h.row(),1);
        l.here().slots.set(1,"all");
        h.update(l);
        check(h.column(h.row())==1 && h.id().equals("all"),"grid focus stays in the same position after its target changes");
        System.out.println("Home navigation scenarios OK");
    }
}
