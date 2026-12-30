package tv.orbit.launcher;

import java.util.Collection;
import java.util.Iterator;
import java.util.List;

final class AppActionModel {
    enum Deletion {
        AVAILABLE(""), DETAILS(""), PROTECTED("Защищено Android"), RESTRICTED("Запрещено настройками"),
        UNAVAILABLE("Удаление недоступно");

        final String note;
        Deletion(String note){this.note=note;}
    }

    static Deletion deletion(boolean ownOrHome,boolean system,boolean restricted,boolean canDelete,boolean canManage) {
        if(ownOrHome)return Deletion.PROTECTED;
        if(restricted)return Deletion.RESTRICTED;
        if(!system && canDelete)return Deletion.AVAILABLE;
        if(canManage)return Deletion.DETAILS;
        return system?Deletion.PROTECTED:Deletion.UNAVAILABLE;
    }

    static int popupPosition(int position,int x,int y,int count) {
        return neighbor(position+y,count);
    }

    static int popupLeft(int center,int width) {
        return Math.max(32,Math.min(center-width/2,960-32-width));
    }

    static int popupTip(int tileSize) {
        return Math.max(12,Math.min(20,Math.round(tileSize*.19f)));
    }

    static int popupTop(int tileBottom,int tip,int height) {
        return Math.min(540-height-19,tileBottom+tip+19);
    }

    static int neighbor(int oldColumn,int count) {
        return Math.max(0,Math.min(oldColumn,count-1));
    }

    static boolean belongsToPackage(String id,String packageName) {
        return id.startsWith(packageName+"/");
    }

    static void removePackage(Layout layout,String packageName) {
        removeIds(layout.nav,packageName);
        removeIds(layout.navNames.keySet(),packageName);
        Iterator<String> styles=layout.styles.keySet().iterator();
        while(styles.hasNext()) {
            String key=styles.next();
            if(belongsToPackage(key.substring(key.indexOf('|')+1),packageName))styles.remove();
        }
        for(Layout.Mode mode:layout.modes) {
            removeIds(mode.pins,packageName);
            removeIds(mode.names.keySet(),packageName);
            for(List<String> group:mode.groups.values())removeIds(group,packageName);
            for(int i=0;i<mode.slots.size();i++) {
                if(belongsToPackage(mode.slots.get(i),packageName))mode.slots.set(i,"all");
            }
            if(belongsToPackage(mode.start,packageName))mode.start=mode.startRow="";
        }
    }

    private static void removeIds(Collection<String> ids,String packageName) {
        Iterator<String> entries=ids.iterator();
        while(entries.hasNext())if(belongsToPackage(entries.next(),packageName))entries.remove();
    }
}
