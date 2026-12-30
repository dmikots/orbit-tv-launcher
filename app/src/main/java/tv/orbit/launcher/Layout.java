package tv.orbit.launcher;

import java.util.*;

final class Layout {
    static final String[] NAMES = {"Ряды", "Сетка 2 × 2", "Кино"};
    static final class Mode {
        final List<String> rows = new ArrayList<>(Arrays.asList("apps","inputs","mix"));
        final List<String> slots = new ArrayList<>(Arrays.asList("", "", "", "all"));
        final List<String> pins = new ArrayList<>();
        final List<String> hide = new ArrayList<>();
        final List<String> excluded = new ArrayList<>();
        final List<String> series = new ArrayList<>();
        final Map<String,List<String>> groups = new LinkedHashMap<>();
        final Map<String,String> names = new LinkedHashMap<>();
        final Map<String,Integer> sizes = new LinkedHashMap<>();
        final Map<String,Integer> hiddenRows = new LinkedHashMap<>();
        String start = "", startRow = "";
        boolean defaultPins = true;
        boolean showApps = true;
    }
    int mode;
    boolean content = true;
    boolean clock = true;
    boolean restore = true;
    boolean largeText, migrated;
    int wallpaper=0, dim=1, size=1, shape=1, gap=1, accent=0;
    int screensaverMinutes;
    int homeAction=0, menuAction=0, redAction=0, greenAction=0, yellowAction=0, blueAction=0;
    boolean labels=true, titles=true, wrap=false, date=true, motion=true, strongMotion=false;
    String photo="";
    static final class Style {
        int font=0, size=1, fill=0, focus=0, frame=0;
        int buttonSize=1;

        int extent(int normal,int step){return normal+(buttonSize-1)*step;}
        boolean plain(){return font==0 && size==1 && fill==0 && focus==0 && frame==0 && buttonSize==1;}
    }
    final Map<String,Style> styles=new LinkedHashMap<>();
    final Map<String,String> navNames=new LinkedHashMap<>();
    static String styleKey(String row,String id) {return row+"|"+id;}
    static String styleKey(String row,int column) {return row+"|"+column;}
    final List<String> nav=new ArrayList<>(Arrays.asList("home","search","all","timer","settings"));
    final Mode[] modes = {new Mode(), new Mode(), new Mode()};
    int appTransparency=CellAppearance.DEFAULT, channelTransparency=CellAppearance.DEFAULT;
    boolean weatherEnabled = true;
    boolean playNext = true;
    WeatherCity weatherCity = WeatherCity.MOSCOW;
    Layout() {
        modes[2].rows.clear();
        modes[2].rows.addAll(Arrays.asList("mix","apps","inputs"));
    }
    Mode here() { return modes[mode]; }
    Layout copy() { return decode(encode()); }

    String modeDescription(boolean featured) {
        switch(mode) {
            case 1:return "Четыре крупные плитки с выбранными ярлыками";
            case 2:
                if(!content)return "Кино скрыто. Его можно включить в разделе «Главный экран».";
                return featured?"Фильм и подборки на главном экране":"Пока нет фильмов для главного экрана";
            default:return "Приложения и входы в отдельных рядах";
        }
    }

    static boolean move(List<String> items, String id, int by) {
        int p = items.indexOf(id);
        if (p < 0 || p + by < 0 || p + by >= items.size()) return false;
        Collections.swap(items,p,p+by);
        return true;
    }

    static int choose(String key, List<String> keys, int fallback) {
        // Two large positions can intentionally launch the same target.
        if (fallback >= 0 && fallback < keys.size() && keys.get(fallback).equals(key)) return fallback;
        int index = keys.indexOf(key);
        return index >= 0 ? index : Math.min(Math.max(0, fallback), keys.size() - 1);
    }

    // Package names, component IDs and asset keys never contain these separators.
    private static final String FIELD = "\u241e", ITEM = "\u241f";
    static String join(Collection<String> items) {
        StringBuilder text = new StringBuilder();
        for (String item : items) {
            if (item.contains(FIELD) || item.contains(ITEM)) throw new IllegalArgumentException();
            if (text.length() > 0) text.append(ITEM);
            text.append(item.isEmpty() ? "~" : item);
        }
        return text.toString();
    }
    static void read(Collection<String> out, String in) {
        out.clear();
        if (!in.isEmpty()) for (String item : in.split(ITEM, -1)) out.add(item.equals("~") ? "" : item);
    }
    // Length-prefixed values preserve arbitrary user labels, including old separators.
    private static final class Writer {
        final StringBuilder out=new StringBuilder("v2:");
        void put(Object value) {
            String text=String.valueOf(value);
            out.append(text.length()).append(':').append(text);
        }
        void list(Collection<String> values) {put(values.size());for(String v:values) put(v);}
    }
    private static final class Reader {
        final String data; int pos=3;
        Reader(String data) {this.data=data;}
        String get() {
            int colon=data.indexOf(':',pos);
            if(colon<pos) throw new IllegalArgumentException();
            int len=Integer.parseInt(data.substring(pos,colon));
            if(len<0 || len>data.length()-colon-1) throw new IllegalArgumentException();
            pos=colon+1;String value=data.substring(pos,pos+len);pos+=len;return value;
        }
        int number() {return Integer.parseInt(get());}
        int count() {int n=number();if(n<0 || n>10000) throw new IllegalArgumentException();return n;}
        boolean bool() {
            String value=get();
            if(value.equals("true")) return true;
            if(value.equals("false")) return false;
            throw new IllegalArgumentException();
        }
        void list(Collection<String> out) {out.clear();int n=count();while(n-->0) out.add(get());}
    }
    String encode() {
        Writer w=new Writer();
        w.put(mode);w.put(content);w.put(clock);w.put(restore);w.put(largeText);
        for(int v:new int[]{wallpaper,dim,size,shape,gap,accent,homeAction,menuAction,redAction,greenAction,yellowAction,blueAction}) w.put(v);
        for(boolean v:new boolean[]{labels,titles,wrap,date,motion,strongMotion}) w.put(v);
        w.put(photo);w.list(nav);
        for(Mode m:modes) {
            w.list(m.rows);w.list(m.slots);w.list(m.pins);w.list(m.hide);w.list(m.excluded);w.list(m.series);
            w.put(m.start);w.put(m.startRow);w.put(m.defaultPins);w.put(m.showApps);
            w.put(m.groups.size());
            for(Map.Entry<String,List<String>> e:m.groups.entrySet()) {w.put(e.getKey());w.list(e.getValue());}
            w.put(m.names.size());for(Map.Entry<String,String> e:m.names.entrySet()) {w.put(e.getKey());w.put(e.getValue());}
            w.put(m.sizes.size());for(Map.Entry<String,Integer> e:m.sizes.entrySet()) {w.put(e.getKey());w.put(e.getValue());}
            w.put(m.hiddenRows.size());for(Map.Entry<String,Integer> e:m.hiddenRows.entrySet()) {w.put(e.getKey());w.put(e.getValue());}
        }
        w.put(styles.size());
        for(Map.Entry<String,Style> e:styles.entrySet()) {
            w.put(e.getKey());Style v=e.getValue();
            w.put(v.font);w.put(v.size);w.put(v.fill);w.put(v.focus);w.put(v.frame);
        }
        w.put(navNames.size());
        for(Map.Entry<String,String> e:navNames.entrySet()) {w.put(e.getKey());w.put(e.getValue());}
        int customSizes=0;
        for(Style style:styles.values())if(style.buttonSize!=1)customSizes++;
        boolean transparency=appTransparency!=CellAppearance.DEFAULT || channelTransparency!=CellAppearance.DEFAULT;
        boolean separatePlayNext=playNext!=content;
        // Older readers treat a short V2 layout as predating the built-in TV tab and add it back.
        w.put(customSizes);
        for(Map.Entry<String,Style> e:styles.entrySet())if(e.getValue().buttonSize!=1) {
            w.put(e.getKey());w.put(e.getValue().buttonSize);
        }
        w.put(screensaverMinutes);
        w.put(false); // Reserved for the retired pointer setting.
        w.put(weatherEnabled);
        w.put(weatherCity.name);w.put(weatherCity.area);
        w.put(weatherCity.latitude);w.put(weatherCity.longitude);
        // Keep the legacy channel transparency value in its original field.
        if(transparency || separatePlayNext) {w.put(appTransparency);w.put(channelTransparency);}
        if(separatePlayNext)w.put(playNext);
        return w.out.toString();
    }
    private static Layout decodeV2(String data) {
        Layout l=new Layout();
        try {
            Reader r=new Reader(data);
            l.mode=r.number();if(l.mode<0 || l.mode>=3) throw new IllegalArgumentException();
            l.content=r.bool();l.clock=r.bool();l.restore=r.bool();l.largeText=r.bool();
            l.wallpaper=r.number();l.dim=r.number();l.size=r.number();l.shape=r.number();l.gap=r.number();l.accent=r.number();
            l.homeAction=r.number();l.menuAction=r.number();l.redAction=r.number();l.greenAction=r.number();l.yellowAction=r.number();l.blueAction=r.number();
            l.labels=r.bool();l.titles=r.bool();l.wrap=r.bool();l.date=r.bool();l.motion=r.bool();l.strongMotion=r.bool();
            l.wallpaper=range(l.wallpaper,0,LoopScenes.LAST,0);l.dim=range(l.dim,0,2,1);
            l.size=range(l.size,0,2,1);l.shape=range(l.shape,0,2,1);l.gap=range(l.gap,0,2,1);
            l.accent=range(l.accent,0,4,0);l.homeAction=range(l.homeAction,0,7,0);
            l.menuAction=range(l.menuAction,0,7,0);l.redAction=range(l.redAction,0,7,0);
            l.greenAction=range(l.greenAction,0,7,0);l.yellowAction=range(l.yellowAction,0,7,0);l.blueAction=range(l.blueAction,0,7,0);
            l.photo=r.get();
            if(!l.photo.matches("photo-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.jpg")) l.photo="";
            if(l.wallpaper==4 && l.photo.isEmpty()) l.wallpaper=0;
            r.list(l.nav);l.ensureNav();
            for(Mode m:l.modes) {
                r.list(m.rows);r.list(m.slots);if(m.slots.size()!=4) throw new IllegalArgumentException();
                r.list(m.pins);r.list(m.hide);r.list(m.excluded);r.list(m.series);
                m.start=r.get();m.startRow=r.get();m.defaultPins=r.bool();m.showApps=r.bool();
                int n=r.count();while(n-->0) {String key=r.get();List<String> values=new ArrayList<>();r.list(values);m.groups.put(key,values);}
                n=r.count();while(n-->0) m.names.put(r.get(),r.get());
                n=r.count();while(n-->0) {String key=r.get();int size=r.number();m.sizes.put(key,Math.max(0,Math.min(2,size)));}
                n=r.count();while(n-->0) {String key=r.get();m.hiddenRows.put(key,Math.max(0,r.number()));}
                if(m.groups.containsKey("apps")) {m.pins.clear();m.pins.addAll(m.groups.get("apps"));m.defaultPins=false;}
            }
            // Older v2 snapshots end immediately after the modes.
            if(r.pos<data.length()) {
                int n=r.count();
                while(n-->0) {
                    String key=r.get();Style v=new Style();
                    v.font=range(r.number(),0,4,0);v.size=range(r.number(),0,2,1);
                    v.fill=range(r.number(),0,7,0);v.focus=range(r.number(),0,7,0);
                    v.frame=range(r.number(),0,4,0);l.styles.put(key,v);
                }
                n=r.count();while(n-->0) l.navNames.put(r.get(),r.get());
            }
            if(r.pos<data.length()) {
                int n=r.count();
                while(n-->0) {
                    Style style=l.styles.get(r.get());
                    int buttonSize=range(r.number(),0,2,1);
                    if(style!=null)style.buttonSize=buttonSize;
                }
            }
            if(r.pos<data.length()) l.screensaverMinutes=LoopScenes.IDLE_MINUTES[LoopScenes.idleIndex(r.number())];
            if(r.pos<data.length()) {
                r.bool(); // Consume the pointer setting in older layouts.
                l.weatherEnabled=r.bool();
                String name=r.get(),area=r.get(),latitude=r.get(),longitude=r.get();
                try {
                    if(!name.equals(WeatherCity.MOSCOW.name) || !area.isEmpty()
                        || Double.parseDouble(latitude)!=WeatherCity.MOSCOW.latitude
                        || Double.parseDouble(longitude)!=WeatherCity.MOSCOW.longitude)
                        l.weatherCity=new WeatherCity(name,area,Double.parseDouble(latitude),Double.parseDouble(longitude));
                } catch(IllegalArgumentException ignored) {
                    // Invalid coordinates do not affect the rest of the saved layout.
                }
            }
            if(r.pos<data.length()) {l.appTransparency=CellAppearance.normalized(r.number());l.channelTransparency=CellAppearance.normalized(r.number());}
            l.playNext=r.pos<data.length()?r.bool():l.content;
            if(r.pos!=data.length()) throw new IllegalArgumentException();
            l.removeLegacyTv();
            return l;
        } catch(IllegalArgumentException ex) {return new Layout();}
    }
    private static int range(int value,int min,int max,int fallback) {
        return value>=min && value<=max?value:fallback;
    }
    void ensureNav() {
        Set<String> seen=new LinkedHashSet<>();
        for(String id:nav) if(id!=null && !id.isEmpty() && !WidgetOrder.fixed(id) && !legacyTvId(id)) seen.add(id);
        nav.clear();nav.addAll(seen);nav.add("timer");nav.add("settings");
    }

    static boolean legacyTvId(String id) {return "livetv".equals(id) || "input/live".equals(id);}

    private static boolean legacyTvReference(String key,char separator) {
        if(legacyTvId(key))return true;
        int split=key.indexOf(separator);
        // A group or Android TV recommendation row has a colon in its own ID.
        if(separator==':' && (key.startsWith("group:") || key.startsWith("channel:")))
            split=key.indexOf(separator,split+1);
        return split>=0 && (legacyTvId(key.substring(0,split)) || legacyTvId(key.substring(split+1)));
    }

    private static void removeLegacyTvIds(Collection<String> ids) {
        for(Iterator<String> it=ids.iterator();it.hasNext();)
            if(legacyTvId(it.next()))it.remove();
    }

    private static void removeLegacyTvReferences(Collection<String> keys,char separator) {
        for(Iterator<String> it=keys.iterator();it.hasNext();)
            if(legacyTvReference(it.next(),separator))it.remove();
    }

    private void removeLegacyTv() {
        removeLegacyTvIds(navNames.keySet());
        removeLegacyTvReferences(styles.keySet(),'|');
        for(Mode m:modes) {
            removeLegacyTvIds(m.rows);
            for(int i=0;i<m.slots.size();i++)
                if(legacyTvId(m.slots.get(i)))m.slots.set(i,"");
            removeLegacyTvIds(m.pins);
            removeLegacyTvIds(m.hide);
            removeLegacyTvReferences(m.excluded,':');
            removeLegacyTvReferences(m.series,':');
            removeLegacyTvIds(m.groups.keySet());
            for(List<String> items:m.groups.values())removeLegacyTvIds(items);
            removeLegacyTvIds(m.names.keySet());
            removeLegacyTvIds(m.sizes.keySet());
            removeLegacyTvIds(m.hiddenRows.keySet());
            if(legacyTvId(m.start))m.start=m.startRow="";
            else if(legacyTvId(m.startRow))m.startRow="";
        }
    }

    String encodeLegacy() {
        StringBuilder b = new StringBuilder("v1");
        b.append(FIELD).append(mode).append(FIELD).append(content).append(FIELD).append(clock)
                .append(FIELD).append(restore).append(FIELD).append(largeText);
        for (Mode m : modes) {
            b.append(FIELD).append(join(m.rows)).append(FIELD).append(join(m.slots))
                .append(FIELD).append(join(m.pins)).append(FIELD).append(join(m.hide))
                .append(FIELD).append(join(m.excluded)).append(FIELD).append(join(m.series))
                .append(FIELD).append(m.start).append(FIELD).append(m.defaultPins).append(FIELD).append(m.showApps);
        }
        return b.toString();
    }
    static Layout decode(String data) {
        Layout l = new Layout();
        if (data == null) return l;
        if(data.startsWith("v2:")) return decodeV2(data);
        try {
            String[] fields = data.split(FIELD, -1);
            if (fields.length != 33 || !fields[0].equals("v1")) return l;
            int i = 1;
            l.mode = Integer.parseInt(fields[i++]);
            if (l.mode < 0 || l.mode >= 3) return new Layout();
            l.content = Boolean.parseBoolean(fields[i++]);
            l.playNext = l.content;
            l.clock = Boolean.parseBoolean(fields[i++]);
            l.restore = Boolean.parseBoolean(fields[i++]);
            l.largeText = Boolean.parseBoolean(fields[i++]);
            for (Mode m : l.modes) {
                read(m.rows, fields[i++]); read(m.slots, fields[i++]);
                if (m.slots.size() != 4) return new Layout();
                read(m.pins, fields[i++]); read(m.hide, fields[i++]);
                read(m.excluded, fields[i++]); read(m.series, fields[i++]);
                m.start = fields[i++];
                m.defaultPins = Boolean.parseBoolean(fields[i++]);
                m.showApps = Boolean.parseBoolean(fields[i++]);
            }
            // The old default mixed shelf had an implicit applications shelf.
            // Preserve explicit layouts and migrate the untouched default only.
            Mode simple=l.modes[0];
            if(simple.rows.equals(Arrays.asList("mix")) && simple.defaultPins && simple.showApps) {
                simple.rows.clear();simple.rows.addAll(Arrays.asList("apps","inputs","mix"));l.migrated=true;
            }
            for(Mode m:l.modes) {
                if(m.showApps && !m.rows.contains("apps")) m.rows.add("apps");
                if(!m.defaultPins) m.groups.put("apps",new ArrayList<>(m.pins));
            }
            l.removeLegacyTv();
        } catch (IllegalArgumentException ex) { return new Layout(); }
        return l;
    }
}
