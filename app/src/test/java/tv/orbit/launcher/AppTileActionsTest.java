package tv.orbit.launcher;

import java.util.ArrayList;
import java.util.Arrays;
import static tv.orbit.launcher.AppActionModel.Deletion.*;

public final class AppTileActionsTest {
    public static void main(String[] args) {
        assert AppActionModel.deletion(true,false,false,true)==PROTECTED;
        assert AppActionModel.deletion(false,true,false,true)==PROTECTED;
        assert AppActionModel.deletion(false,false,true,true)==RESTRICTED;
        assert AppActionModel.deletion(false,false,false,false)==UNAVAILABLE;
        assert AppActionModel.deletion(false,false,false,true)==AVAILABLE;
        assert AppActionModel.popupPosition(0,1,0,3)==1;
        assert AppActionModel.popupPosition(1,0,1,3)==1;
        assert AppActionModel.popupPosition(0,-1,0,3)==0;
        assert AppActionModel.neighbor(2,2)==1;
        assert AppActionModel.neighbor(1,4)==1;

        Layout layout=new Layout();
        layout.nav.add(1,"example.app/One");
        layout.nav.add(2,"example.app.extra/Other");
        layout.navNames.put("example.app/One","Custom");
        layout.styles.put(Layout.styleKey("top","example.app/One"),new Layout.Style());
        layout.here().groups.put("apps",new ArrayList<>(Arrays.asList("example.app/Two","example.app.extra/Other")));
        layout.modes[1].slots.set(2,"example.app/One");
        layout.modes[1].start="example.app/One";
        layout.modes[1].startRow="slot2";
        AppActionModel.removePackage(layout,"example.app");
        assert !layout.nav.contains("example.app/One") && layout.nav.contains("example.app.extra/Other");
        assert layout.navNames.isEmpty() && layout.styles.isEmpty();
        assert layout.here().groups.get("apps").equals(Arrays.asList("example.app.extra/Other"));
        assert layout.modes[1].slots.get(2).equals("all") && layout.modes[1].start.isEmpty();
        System.out.println("AppTileActionsTest passed");
    }
}
