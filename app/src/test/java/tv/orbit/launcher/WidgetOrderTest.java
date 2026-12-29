package tv.orbit.launcher;

import java.util.*;

public final class WidgetOrderTest {
    public static void main(String[] args) {
        Layout original=new Layout();
        Layout trial=original.copy();
        WidgetOrder.insert(trial,"inputs");
        WidgetOrder.insert(trial,"inputs");
        assert Collections.frequency(trial.nav,"inputs")==1;
        assert !original.nav.contains("inputs");
        assert !WidgetOrder.move(trial,"inputs",1);
        assert !WidgetOrder.move(trial,"settings",-1);
        assert !WidgetOrder.move(trial,"timer",-1);
        assert WidgetOrder.move(trial,"inputs",-1);
        assert trial.nav.get(trial.nav.size()-1).equals("settings");
        assert WidgetOrder.step(1,1,0)==1;
        assert WidgetOrder.step(2,-1,0)==2;
        assert WidgetOrder.step(0,0,1)==2;
        assert WidgetOrder.step(3,0,-1)==1;
        Layout.Style style=new Layout.Style();style.frame=4;
        trial.styles.put(Layout.styleKey("slot0",1),style);
        trial.styles.put(Layout.styleKey("top","inputs"),style);
        Layout saved=trial.copy();
        assert saved.styles.get("slot0|1").frame==4;
        assert saved.styles.get("top|inputs").frame==4;
        assert original.styles.isEmpty();
        gridSwap();
        System.out.println("WidgetOrderTest passed");
    }

    private static void gridSwap() {
        Layout draft=new Layout();
        draft.mode=1;
        draft.here().slots.set(1,"same");
        Layout.Style styled=new Layout.Style();
        styled.font=3;styled.size=2;styled.focus=4;styled.frame=2;styled.buttonSize=2;
        draft.styles.put("slot0|0",styled);
        Layout preview=draft.copy();
        WidgetOrder.swapSlots(preview,0,1,"same","same");
        assert preview.here().slots.equals(Arrays.asList("same","same","","all"));
        assert !preview.styles.containsKey("slot0|0");
        Layout.Style moved=preview.copy().styles.get("slot0|1");
        assert moved.font==3 && moved.size==2 && moved.focus==4 && moved.frame==2 && moved.buttonSize==2;
        assert draft.here().slots.get(0).isEmpty() && draft.styles.containsKey("slot0|0");

        draft.here().slots.set(2,"configured-film");
        preview=draft.copy();
        WidgetOrder.swapSlots(preview,0,2,"same","fallback-app");
        assert preview.here().slots.get(0).equals("configured-film");
        assert preview.here().slots.get(2).equals("same");
        assert preview.styles.get("slot2|0").buttonSize==2;
    }
}
