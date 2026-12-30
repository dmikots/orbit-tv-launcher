package tv.orbit.launcher;

import java.util.ArrayList;
import java.util.Arrays;
import static tv.orbit.launcher.AppActionModel.Deletion.*;

public final class AppTileActionsTest {
    public static void main(String[] args) {
        for(int mask=0;mask<32;mask++) {
            boolean owner=(mask&1)!=0, system=(mask&2)!=0, restricted=(mask&4)!=0;
            boolean uninstall=(mask&8)!=0, settings=(mask&16)!=0;
            AppActionModel.Deletion route=AppActionModel.deletion(owner,system,restricted,uninstall,settings);
            if(owner)assert route==PROTECTED;
            else if(restricted)assert route==RESTRICTED;
            else if(!system && uninstall)assert route==AVAILABLE;
            else if(settings)assert route==DETAILS;
            else assert route==(system?PROTECTED:UNAVAILABLE);
        }
        assert AppActionModel.popupPosition(0,1,0,3)==0;
        assert AppActionModel.popupPosition(1,0,1,3)==2;
        assert AppActionModel.popupPosition(0,-1,0,3)==0;
        assert AppActionModel.popupPosition(0,0,-1,3)==0;
        assert AppActionModel.popupPosition(2,0,1,3)==2;
        assert AppActionModel.popupPosition(1,0,-1,3)==0;
        for(int width:new int[]{202,224,247,269})for(int center:new int[]{68,90,480,892}) {
            int left=AppActionModel.popupLeft(center,width);
            assert left>=32 && left+width<=928;
            assert center>=left+20 && center<=left+width-20;
        }
        assert AppActionModel.popupTip(88)==17;
        assert AppActionModel.popupTop(314,17,150)==350;
        int gridTip=AppActionModel.popupTip(113);
        assert gridTip==20;
        for(int height:new int[]{150,165}) {
            int top=AppActionModel.popupTop(322,gridTip,height);
            assert top-gridTip>=334 && top+height<=521;
        }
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
