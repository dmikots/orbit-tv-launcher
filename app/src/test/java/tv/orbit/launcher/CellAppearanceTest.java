package tv.orbit.launcher;

public class CellAppearanceTest {
    public static void main(String[] args) {
        int shelf=0xc6212c3c, grid=0xba142030, channel=0xff192534;
        assert CellAppearance.fill(shelf,CellAppearance.DEFAULT)==shelf;
        assert CellAppearance.fill(grid,CellAppearance.DEFAULT)==grid;
        assert CellAppearance.fill(channel,CellAppearance.DEFAULT)==channel;
        assert CellAppearance.fill(shelf,0)==0xff212c3c;
        assert CellAppearance.fill(shelf,50)==0x80212c3c;
        assert CellAppearance.fill(channel,100)==0x00192534;
        assert CellAppearance.fade(0xe0012345,50)==0x70012345;

        Layout legacy=Layout.decode(new Layout().encodeLegacy());
        assert legacy.appTransparency==CellAppearance.DEFAULT;
        assert legacy.channelTransparency==CellAppearance.DEFAULT;
        Layout layout=new Layout();
        layout.appTransparency=75;
        Layout restored=layout.copy();
        assert restored.appTransparency==75;
        assert restored.channelTransparency==CellAppearance.DEFAULT;
        layout.channelTransparency=25;
        restored=LayoutProfile.capture(layout);
        assert restored.appTransparency==75;
        assert restored.channelTransparency==25;
        layout.appTransparency=110;
        assert layout.copy().appTransparency==CellAppearance.DEFAULT;
        System.out.println("CellAppearanceTest passed");
    }
}
