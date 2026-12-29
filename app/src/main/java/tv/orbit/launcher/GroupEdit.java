package tv.orbit.launcher;

import java.util.*;

/** A group owns its links. Renaming or deleting it never modifies the targets. */
final class GroupEdit {
    static String create(Layout.Mode mode,String name) {
        String key="group:"+UUID.randomUUID();
        mode.groups.put(key,new ArrayList<>());
        mode.names.put(key,name.trim());
        mode.rows.add(key);
        return key;
    }

    static void put(Layout.Mode mode,String from,List<String> source,
                    String to,List<String> target,String id,boolean move) {
        if(!target.contains(id))target.add(id);
        show(mode,to);
        if(move && !to.equals(from)) {
            source.remove(id);
            if(from.equals(mode.startRow) && id.equals(mode.start))mode.startRow=to;
        }
    }

    static void clearStart(Layout.Mode mode,String row,String id) {
        if(row.equals(mode.startRow) && (id==null || id.equals(mode.start))) {
            mode.startRow="";
            mode.start="";
        }
    }

    static void show(Layout.Mode mode,String key) {
        Integer position=mode.hiddenRows.remove(key);
        if(!mode.rows.contains(key))
            mode.rows.add(position==null?mode.rows.size():Math.min(position,mode.rows.size()),key);
        if(key.equals("apps"))mode.showApps=true;
    }

    static void hide(Layout.Mode mode,String key) {
        int position=mode.rows.indexOf(key);
        if(position<0)return;
        mode.hiddenRows.put(key,position);
        mode.rows.remove(position);
        if(key.equals("apps"))mode.showApps=false;
    }

    static void delete(Layout.Mode mode,String key) {
        if(!key.startsWith("group:"))return;
        mode.rows.remove(key);
        mode.hiddenRows.remove(key);
        mode.names.remove(key);
        mode.sizes.remove(key);
        mode.groups.remove(key);
        clearStart(mode,key,null);
    }
}
