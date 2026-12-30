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

        // Reflections inherit hue from the scene. Solid / custom fills never borrow it.
        int sea=CellAppearance.frost(0xff195379,CellAppearance.APP_SHELF,-1,10);
        int meadow=CellAppearance.frost(0xff847c25,CellAppearance.APP_SHELF,-1,10);
        assert (sea&255)>((sea>>16)&255)+20;
        assert ((meadow>>16)&255)>(meadow&255)+20;
        assert CellAppearance.frost(0xff195379,shelf,0,10)==0xff212c3c;
        assert CellAppearance.frost(0xff195379,0xff123456,50,10)==0x80123456;
        assert CellAppearance.frost(0xff195379,CellAppearance.APP_GRID,100,10)>>>24==0;
        assert (CellAppearance.frost(0xff195379,CellAppearance.APP_SHELF,-1,97)&255)<(sea&255);
        // A cool reflection used to overflow the blue byte (266), turning it lime green.
        for(int red=0;red<=255;red++)for(int blue=0;blue<=255;blue++) {
            int highlight=CellAppearance.highlight(0xff000000|(red<<16)|blue);
            assert (highlight>>>24)==255;
            assert (highlight&255)>=224 && ((highlight>>8)&255)>=224 && ((highlight>>16)&255)>=224;
            if(blue>red)assert (highlight&255)>=((highlight>>16)&255);
        }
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
