package tv.orbit.launcher;

import java.util.*;
import tv.orbit.launcher.domain.*;

public final class HeroShelfTest {
    static void check(boolean ok,String message) {if(!ok) throw new AssertionError(message);}
    static List<String> keys(List<Home.Row> rows) {
        List<String> keys=new ArrayList<>();
        for(Home.Row r:rows) keys.add(r.key);
        return keys;
    }
    public static void main(String[] args) {
        Home h=new Home();h.films=FilmFixtures.all();
        Layout l=new Layout();l.mode=2;
        Layout.Mode m=l.here();
        m.rows.clear();m.rows.addAll(Arrays.asList("mix","START","apps","IVI"));
        String hero=h.films.get(0).id;
        for(Film f:h.films) if(!f.id.equals(hero)) m.excluded.add("mix:"+f.id);
        List<Home.Row> rows=h.build(l);
        check(rows.get(1).key.equals("hero") && rows.get(1).ids.contains(hero),"hero");
        check(rows.get(2).key.equals("START") && !rows.get(2).ids.contains(hero),"remove next duplicate");
        check(keys(rows).indexOf("apps")==3,"apps index after removed shelf");
        // When the first shelf survives, other shelves remain untouched.
        m.excluded.clear();
        rows=h.build(l);
        check(rows.get(2).key.equals("mix"),"first shelf remains");
        Home.Row start=null;
        for(Home.Row row:rows) if(row.key.equals("START")) start=row;
        check(start!=null && start.ids.contains(hero),"later shelf unchanged");
        // A second single-item shelf can also disappear.
        for(Film f:h.films) if(!f.id.equals(hero)) {
            m.excluded.add("mix:"+f.id);
            m.excluded.add("START:"+f.id);
        }
        rows=h.build(l);
        check(!keys(rows).contains("mix")&&!keys(rows).contains("START"),"empty shelves removed");
        check(keys(rows).indexOf("apps")==2,"apps index after two removals");
        System.out.println("Hero shelves OK");
    }
}
