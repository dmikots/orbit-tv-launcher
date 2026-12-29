package tv.orbit.launcher;

import java.util.*;
import tv.orbit.launcher.domain.*;

public class HomeTest {
    public static void main(String[] args) {
        Home h=new Home();Layout l=new Layout();
        h.films=FilmFixtures.all();h.update(l);
        assert h.row().key.equals("apps");
        assert h.id().equals("all");
        assert h.move(0,1)&&h.row().key.equals("mix");
        assert h.move(1,0);
        String selected=h.id();
        assert h.move(0,-1)&&h.row().key.equals("apps");
        assert h.move(0,1)&&h.id().equals(selected);
        l.here().series.add("mix:tv");h.update(l);
        assert h.row().ids.equals(Arrays.asList("fixture-series-a","fixture-series-b"));
        h.saved.add("fixture-saved");h.privateMode=true;
        assert h.items(l.here(),"saved").isEmpty();
        h.privateMode=false;assert h.items(l.here(),"saved").equals(Arrays.asList("fixture-saved"));
        l.mode=2;h.reset();h.update(l);
        assert h.row().key.equals("hero");
        String hero=h.id(); assert h.move(0,1)&&!h.row().ids.contains(hero);
        l.content=false;h.reset();h.update(l);
        assert h.row().key.equals("apps");
        assert h.rows.stream().noneMatch(r->r.key.equals("hero"));
        System.out.println("HomeTest passed");
    }
}
