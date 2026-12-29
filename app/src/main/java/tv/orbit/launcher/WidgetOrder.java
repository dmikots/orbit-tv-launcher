package tv.orbit.launcher;

import java.util.List;

/** The clock and settings form a fixed trailing section. */
final class WidgetOrder {
    static boolean fixed(String key){return key.equals("timer")||key.equals("settings");}
    static int limit(Layout layout){
        int n=layout.nav.size();
        while(n>0&&fixed(layout.nav.get(n-1)))n--;
        return n;
    }
    static void insert(Layout layout,String id){
        if(!fixed(id) && !Layout.legacyTvId(id) && !layout.nav.contains(id))layout.nav.add(limit(layout),id);
    }
    static boolean move(Layout layout,String id,int step){
        int index=layout.nav.indexOf(id);
        if(fixed(id)||index<0||index+step<0||index+step>=limit(layout))return false;
        return Layout.move(layout.nav,id,step);
    }
    static int step(int slot,int x,int y){
        int row=slot/2+y,col=slot%2+x;
        return row<0||row>1||col<0||col>1?slot:row*2+col;
    }

    static int gridColumn(int column){return Math.max(0,Math.min(1,column));}

    static void swapSlots(Layout layout,int first,int second,String firstFallback,String secondFallback){
        if(first==second)return;
        List<String> slots=layout.here().slots;
        String firstId=slots.get(first),secondId=slots.get(second);
        slots.set(first,secondId.isEmpty()?secondFallback:secondId);
        slots.set(second,firstId.isEmpty()?firstFallback:firstId);

        String firstKey=slotStyleKey(first),secondKey=slotStyleKey(second);
        Layout.Style firstStyle=layout.styles.remove(firstKey),secondStyle=layout.styles.remove(secondKey);
        if(firstStyle!=null)layout.styles.put(secondKey,firstStyle);
        if(secondStyle!=null)layout.styles.put(firstKey,secondStyle);
    }

    private static String slotStyleKey(int slot){return Layout.styleKey(slot<2?"slot0":"slot2",slot%2);}
}
