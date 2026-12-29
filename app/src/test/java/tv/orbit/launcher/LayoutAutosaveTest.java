package tv.orbit.launcher;

public class LayoutAutosaveTest {
    public static void main(String[] args) {
        Layout saved=new Layout();
        Layout working=saved.copy();
        assert LayoutAutosave.accepted(saved,working,false)==null;

        working.wallpaper=4;
        assert LayoutAutosave.accepted(saved,working,true)==null;
        working.wallpaper=saved.wallpaper;
        assert LayoutAutosave.accepted(saved,working,false)==null;

        working.clock=!saved.clock;
        Layout accepted=LayoutAutosave.accepted(saved,working,false);
        assert accepted!=null && accepted.clock==working.clock;
        assert LayoutAutosave.accepted(accepted,working,false)==null;
        working.largeText=!accepted.largeText;
        assert accepted.largeText!=working.largeText;
        assert LayoutAutosave.accepted(accepted,working,true)==null;
        assert LayoutAutosave.accepted(accepted,working,false).largeText==working.largeText;
        assert LayoutAutosave.accepted(accepted,null,false)==null;
        System.out.println("LayoutAutosaveTest passed");
    }
}
