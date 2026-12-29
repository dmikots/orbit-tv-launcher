package tv.orbit.launcher;

import java.util.*;

public final class StyleModelTest {
    static void check(boolean b,String msg) {if(!b) throw new AssertionError(msg);}
    public static void main(String[] args) {
        Layout l=new Layout();
        String key=Layout.styleKey("group:1","com.example/.Main");
        Layout.Style style=new Layout.Style();style.font=4;style.size=2;style.fill=7;style.focus=6;style.frame=4;
        l.styles.put(key,style);
        l.styles.put(Layout.styleKey("slot0",1),new Layout.Style());
        l.nav.add(1,"com.example/.Main");l.nav.add(2,"inputs");
        l.navNames.put("com.example/.Main","Мой экран ~ ␞");
        Layout copy=l.copy();
        Layout.Style saved=copy.styles.get(key);
        check(saved.font==4 && saved.size==2 && saved.fill==7 && saved.focus==6 && saved.frame==4,"style round trip");
        check(saved.buttonSize==1 && saved.extent(40,5)==40,"existing styles keep the default button size");
        check(copy.styles.containsKey("slot0|1"),"slot key");
        check(copy.nav.get(copy.nav.size()-1).equals("settings"),"settings last");
        check(copy.nav.contains("com.example/.Main") && copy.nav.contains("inputs"),"custom tabs");
        Home h=new Home();check(h.navLabel(copy,"com.example/.Main").equals("Мой экран ~ ␞"),"custom label");
        style.buttonSize=0;
        saved=l.copy().styles.get(key);
        check(saved.buttonSize==0 && saved.extent(40,5)==35 && saved.size==2,"button size and text size are independent");
        style.font=-1;style.size=10;style.fill=99;style.focus=-1;style.frame=20;style.buttonSize=30;
        saved=l.copy().styles.get(key);
        check(saved.plain(),"invalid style");
        System.out.println("Style model OK");
    }
}
