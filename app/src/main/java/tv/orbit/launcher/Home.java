package tv.orbit.launcher;

import java.util.*;
import tv.orbit.launcher.data.*;
import tv.orbit.launcher.domain.*;

final class Home {
    static final String PLAY_NEXT = "playnext";
    static final class Row {
        final String key, name;
        final List<String> ids;
        Row(String key, String name,List<String> ids) {
            this.key=key; this.name=name; this.ids=ids;
        }
    }

    List<Film> films=Collections.emptyList();
    List<TvApp> apps=Collections.emptyList();
    List<Channel> channels=Collections.emptyList();
    List<ContinueWatching> continueWatching=Collections.emptyList();
    boolean continueWatchingLoaded;
    final Set<String> saved=new LinkedHashSet<>();
    boolean privateMode;
    final Map<String,Integer> columns=new HashMap<>();
    final Map<String,String> focus=new HashMap<>();
    String current="";
    boolean wrap;
    int index=1;
    List<Row> rows=Collections.emptyList();

    Film film(String id) { for(Film f:films) if(f.id.equals(id)) return f; return null; }
    TvApp app(String id) { for(TvApp a:apps) if(a.id.equals(id)) return a; return null; }
    Channel channel(String id) { for(Channel c:channels) if(id.equals("channel:"+c.id)) return c; return null; }
    Program program(String id) {
        for(Channel c:channels) for(Program p:c.programs) if(("program:"+p.id).equals(id)) return p;
        return null;
    }
    ContinueWatching continuation(String id) {
        for(ContinueWatching entry:continueWatching) if(entry.id.equals(id)) return entry;
        return null;
    }
    TvApp installed(ServiceLink link) {
        for(TvApp a:apps) if(link.provider.matchesPackage(a.packageName)) return a;
        return null;
    }
    String title(String id) {
        switch(id) {
            case "home": return "Главная";
            case "search": return "Поиск";
            case "saved": return "Моё";
            case "watch": return "Где смотреть";
            case "timer": return "Таймер";
            case "settings": return "Настройки";
            case "all": return "Все приложения";
            case "livetv": return "Телеканалы";
            case PLAY_NEXT: return "Продолжить просмотр";
            case "edit": return "Настроить экран";
            case "apps": return "Приложения";
            case "inputs": return "Входы";
            case "mix": return "Фильмы из сервисов";
            default:
                Film film=film(id); if(film!=null) return film.title;
                TvApp app=app(id); if(app!=null) return app.label;
                Channel c=channel(id); if(c!=null) return c.title;
                Program p=program(id); if(p!=null) return p.title;
                ContinueWatching next=continuation(id); if(next!=null) return next.title;
                for(ServiceLink.Provider provider:ServiceLink.Provider.values())
                    if(provider.name().equals(id)) return "Фильмы "+provider.name;
                return "Недоступно";
        }
    }
    static String autoPinKey(String id,String label,boolean input) {
        String name=label==null?"":label.trim();
        return input || name.isEmpty() ? "id:"+id : "name:"+name.toLowerCase(Locale.ROOT);
    }
    static boolean shortcuts(String key) {
        return key.equals("apps") || key.equals("inputs") || key.startsWith("group:");
    }
    static boolean cinema(String key) {
        return !shortcuts(key) && !key.startsWith("channel:") && !key.equals(PLAY_NEXT);
    }
    String rowName(Layout.Mode m,String key) {
        if(m.names.containsKey(key)) return m.names.get(key);
        if(key.equals("apps")) return "Приложения";
        if(key.equals("inputs")) return "Входы";
        if(key.startsWith("group:")) return "Группа";
        return title(key);
    }
    String navLabel(Layout l,String key) {
        if(l.navNames.containsKey(key)) return l.navNames.get(key);
        return label(l.here(),key);
    }
    String label(Layout.Mode m,String key) {
        return m.names.containsKey(key)?m.names.get(key):title(key);
    }
    List<String> pins(Layout.Mode m) {
        if(m.groups.containsKey("apps")) return new ArrayList<>(m.groups.get("apps"));
        if(!m.defaultPins) return new ArrayList<>(m.pins);
        List<String> ids=new ArrayList<>();
        Set<String> seen=new HashSet<>();
        for(TvApp a:apps) {
            if(!a.input && seen.add(autoPinKey(a.id,a.label,false))) ids.add(a.id);
            if(ids.size()==10) break;
        }
        return ids;
    }
    List<String> editPins(Layout.Mode m) {
        if(m.defaultPins) {
            m.pins.clear();m.pins.addAll(pins(m));m.defaultPins=false;
        }
        return m.groups.containsKey("apps")?m.groups.get("apps"):m.pins;
    }
    boolean matches(Layout.Mode m,String key,Film f,ServiceLink s) {
        if(key.equals("mix")) return !m.hide.contains(s.provider.name());
        return key.equals("saved") ? saved.contains(f.id) : s.provider.name().equals(key);
    }
    List<String> items(Layout.Mode m,String key) {
        List<String> ids=new ArrayList<>();
        if(shortcuts(key)) {
            List<String> configured=m.groups.get(key);
            if(configured!=null) {
                ids.addAll(configured);
            } else if(key.equals("apps")) {
                for(String id:pins(m)) if(app(id)==null || !app(id).input) ids.add(id);
            } else if(key.equals("inputs")) {
                for(TvApp a:apps) if(a.input) ids.add(a.id);
            }
            ids.removeAll(Collections.singleton("edit"));
            if(key.equals("apps") && !ids.contains("all")) ids.add("all");
            return ids;
        }
        Channel c=channel(key);
        if(c!=null) {
            for(Program p:c.programs) ids.add("program:"+p.id);
            return ids;
        }
        if(key.equals("saved") && privateMode) return ids;
        for(Film f:films) {
            if(m.excluded.contains(key+":"+f.id)) continue;
            if(m.series.contains(key+":film") && f.series || m.series.contains(key+":tv") && !f.series) continue;
            for(ServiceLink s:f.services) if(matches(m,key,f,s)) {
                ids.add(f.id); break;
            }
        }
        return ids;
    }
    String slot(Layout l,int i) {
        String id=l.here().slots.get(i);
        if(id.isEmpty()) {
            List<String> pins=pins(l.here());
            id=i<3 && i<pins.size()?pins.get(i):"all";
        }
        if(!l.content && (film(id)!=null || id.startsWith("program:"))) {
            List<String> pins=pins(l.here());
            id=i<pins.size()?pins.get(i):"all";
        }
        return id.equals("edit")?"all":id;
    }
    List<Row> build(Layout l) {
        List<Row> list=new ArrayList<>();
        l.ensureNav();
        list.add(new Row("top","",new ArrayList<>(l.nav)));
        if(l.mode==1) {
            for(int i=0;i<4;i+=2)
                list.add(new Row("slot"+i,"",Arrays.asList(slot(l,i), slot(l,i+1))));
        } else {
            for(String key:l.here().rows) {
                if(!shortcuts(key) && !l.content) continue;
                if(key.equals("apps") && !l.here().showApps) continue;
                List<String> ids=items(l.here(),key);
                if(!ids.isEmpty()) list.add(new Row(key,rowName(l.here(),key),ids));
            }
            if(l.mode==2) {
                int firstIndex=-1;
                for(int i=1;i<list.size();i++) if(cinema(list.get(i).key)) {firstIndex=i;break;}
                if(firstIndex>=0) {
                    Row first=list.get(firstIndex);
                    String featured=first.ids.get(0);
                    if(!privateMode) for(String id:saved) if(first.ids.contains(id)) {featured=id;break;}
                    list.add(firstIndex,new Row("hero","",Arrays.asList(featured)));
                    first.ids.remove(featured);
                    if(first.ids.isEmpty()) {
                        list.remove(first);
                        for(int i=firstIndex+1;i<list.size();) {
                            Row next=list.get(i);
                            if(!cinema(next.key)) {i++;continue;}
                            if(!next.ids.remove(featured) || !next.ids.isEmpty()) break;
                            list.remove(i);
                        }
                    }
                }
            }
            if(list.size()==1)
                list.add(new Row("apps",rowName(l.here(),"apps"),items(l.here(),"apps")));
        }
        if(l.playNext && !continueWatching.isEmpty()) {
            List<String> ids=new ArrayList<>(continueWatching.size());
            for(ContinueWatching entry:continueWatching) ids.add(entry.id);
            int position=list.size();
            for(int i=1;i<list.size();i++) if(list.get(i).key.equals("apps")) {position=i+1;break;}
            list.add(position,new Row(PLAY_NEXT,title(PLAY_NEXT),ids));
        }
        return list;
    }
    void reset() { current=""; index=1; focus.clear(); columns.clear(); }
    int column(Row r) {
        int column=columns.containsKey(r.key)?columns.get(r.key):0;
        return r.key.startsWith("slot")?WidgetOrder.gridColumn(column):Layout.choose(focus.get(r.key),r.ids,column);
    }
    void select(Row r,int position) {
        current=r.key; index=rows.indexOf(r);
        columns.put(r.key,position); focus.put(r.key,r.ids.get(position));
    }
    void update(Layout l) {
        wrap=l.wrap;
        rows=build(l);
        if(current.isEmpty()) {
            String start=l.here().start;
            for(int i=1;i<rows.size();i++) {
                Row r=rows.get(i);
                if(r.ids.contains(start) && (l.here().startRow.isEmpty() || l.here().startRow.equals(r.key))) {select(r,r.ids.indexOf(start));return;}
            }
            // Package scanning finishes after the first frame. A manual move sets current.
            if(!start.isEmpty()) {index=1;return;}
        }
        for(Row r:rows) if(r.key.equals(current)) {
            index=rows.indexOf(r);
            if(current.equals(PLAY_NEXT) && !r.ids.contains(focus.get(current))) select(r,column(r));
            return;
        }
        index=Math.min(index,rows.size()-1);
        if(current.equals(PLAY_NEXT)) {
            if(!continueWatchingLoaded && l.content) return;
            select(rows.get(index),column(rows.get(index)));
            return;
        }
        if(!films.isEmpty() || !apps.isEmpty()) current=rows.get(index).key;
    }
    Row row(){return rows.get(index);}
    String id(){return row().ids.get(column(row()));}
    boolean move(int x,int y) {
        int next=index+y;
        if(next<0||next>=rows.size()) return false;
        Row dest=rows.get(next);
        int p=column(row());
        int col=y==0?p+x:column(dest);
        // The 2×2 layout follows the physical column, including on revisits.
        if(y!=0 && dest.key.startsWith("slot") && row().key.startsWith("slot")) col=p;
        else if(y!=0&&!focus.containsKey(dest.key)) {
            if(dest.key.equals("top")) col=Layout.choose("all",dest.ids,0);
            if(!dest.key.equals("top")&&!row().key.equals("top")&&!row().key.equals("apps")&&!dest.key.equals("apps"))
                col=Math.min(dest.ids.size()-1,p);
        }
        if(y==0 && wrap && !dest.ids.isEmpty()) col=(col+dest.ids.size())%dest.ids.size();
        if(col<0||col>=dest.ids.size()) return false;
        select(row(),p); select(dest,col);
        return true;
    }
}
