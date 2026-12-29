package tv.orbit.launcher;

import java.util.*;
import tv.orbit.launcher.MainActivity.Page;
import tv.orbit.launcher.MainActivity.Fill;
import tv.orbit.launcher.data.TvApp;
import tv.orbit.launcher.domain.Film;

/** Commands for one visible control, shared by Home and the navigation editor. */
final class Widgets {
    private static final String[] ATTR={"Шрифт","Размер текста","Заливка","Цвет фокуса","Форма фокуса","Размер кнопки"};
    private static final String[] COLORS={"Авто","Графит","Океан","Индиго","Мята","Янтарь","Роза","Белый"};
    private static final String[][] VALUES={
        {"Обычный","Жирный","Узкий","С засечками","Моно"},
        {"Мелкий","Обычный","Крупный"},COLORS,COLORS,
        {"Контур","Заливка","Двойная","Линия снизу","Уголки"},
        {"Маленькая","Обычная","Большая"}
    };
    private final Editor e;
    private final MainActivity a;
    private final Home home;
    private final boolean quick,top,slot;
    private final String row,id,styleKey;
    private int col;

    private Widgets(Editor e,String row,String id,int column,boolean quick) {
        this.e=e;this.a=e.a;this.home=e.home;this.row=row;this.id=id;this.col=column;this.quick=quick;
        top=row.equals("top");slot=row.startsWith("slot");
        styleKey=slot?Layout.styleKey(row,col):Layout.styleKey(row,id);
    }

    static void open(MainActivity a) {
        Editor editor=a.editor;
        if(!a.pages.isEmpty() || a.home.rows.isEmpty())return;
        editor.beginQuick();
        Home.Row current=a.home.row();
        Widgets widget=new Widgets(editor,current.key,a.home.id(),a.home.column(current),true);
        if(Home.shortcuts(current.key)&&!widget.id.equals("all")&&!widget.id.equals("edit"))
            editor.rows.shortcut(widget.row,widget.id,true,widget);
        else widget.menu();
    }
    static boolean canMoveHomeApp(MainActivity a,String row,String id) {
        if(row.startsWith("slot"))return true;
        if(row.equals("top"))return !WidgetOrder.fixed(id) && WidgetOrder.limit(a.layout)>1;
        return a.editor.rows.canMoveOnHome(row,id);
    }
    static void moveHomeApp(MainActivity a,String row,String id,int column) {
        if(!canMoveHomeApp(a,row,id))return;
        a.editor.beginQuick();
        Widgets widget=new Widgets(a.editor,row,id,column,true);
        if(widget.top)widget.moveTop(true);
        else if(widget.slot)widget.moveSlot(true);
        else a.editor.rows.moveOnHome(row,id);
    }

    static void position(Editor e,int index){
        new Widgets(e,index<2?"slot0":"slot2",e.home.slot(e.draft,index),index%2,false).menu();
    }

    static boolean previewsStyle(Page page){
        return page.name.equals("Оформление кнопки")||page.hint.equals("Оформление кнопки");
    }

    static void navigation(Editor e) {
        e.show("Верхнее меню","Выберите кнопку, которую хотите изменить.",p->{
            List<String> nav=e.draft.nav;
            p.widgetRow="";p.widgetId="";
            for(int i=0;i<nav.size();i++){
                String key=nav.get(i);
                int column=i;
                if(i==p.position)mark(p,"top",key,i);
                p.add(title(e,key),()->new Widgets(e,"top",key,column,false).menu());
            }
            p.add("Добавить кнопку",()->addTop(e,false,true));
            p.add("Готово",e.a::pop);
        });
    }

    private static String title(Editor e,String key) {
        if(e.draft.navNames.containsKey(key))return e.draft.navNames.get(key);
        if(key.equals("timer"))return "Часы";
        if(key.equals("inputs"))return "Входы";
        if(key.equals("all"))return "Приложения";
        return e.home.label(e.draft.here(),key);
    }

    static void mark(Page page,String row,String id,int column){
        page.widgetRow=row;page.widgetId=id;page.widgetCol=column;
    }
    private Page page(String title,String hint,Fill fill){
        return e.show(title,hint,p->{mark(p,row,id,col);fill.fill(p);});
    }
    private void close(){
        e.moving=null;
        if(quick)e.draft=null;
        a.pop();
    }
    private void cancelMove(){
        e.moving=null;
        a.pop();
    }
    void styleEntry(Page p){
        mark(p,row,id,col);
        p.add("Оформление кнопки",this::appearance);
    }
    private void menu(){
        String name=top?title(e,id):home.label(e.draft.here(),id);
        Page menu=page(name,"Действия кнопки",p->{
            if(top){
                if(!WidgetOrder.fixed(id)&&e.draft.nav.contains(id)&&WidgetOrder.limit(e.draft)>1)
                    p.add("Переместить",this::moveTop);
                styleEntry(p);
                p.add("Добавить",()->addTop(e,quick,false));
                if(!WidgetOrder.fixed(id)&&e.draft.nav.contains(id)){
                    p.add("Переименовать",this::renameTop);
                    p.add(quick?"Скрыть с главной":"Скрыть",()->{
                        e.draft.nav.remove(id);
                        if(quick){e.selectOnHome(row,"",col);a.draw();}
                        else a.pop();
                    });
                }
                if(quick)p.add("Верхнее меню",()->{e.start();navigation(e);});
            } else {
                if(slot)p.add("Переместить",this::moveSlot);
                styleEntry(p);
                Film film=home.film(id);
                if(quick&&film!=null) {
                    p.add(a.saveLabel(film),()->{a.toggle(film);close();});
                    p.add("Другие сервисы",()->{e.draft=null;a.pages.pop();a.details(film);});
                }
                if(slot){
                    p.add("Заменить позицию",()->e.slot(slotIndex(),quick));
                    TvApp app=home.app(id);
                    if(quick && app!=null && !app.input)p.add("Скрыть с главной",()->{
                        e.draft.here().slots.set(slotIndex(),"all");
                        GroupEdit.clearStart(e.draft.here(),row,id);
                        e.selectOnHome(row,"all",col);
                        e.finishHomeMove(true);
                    });
                }
                else {
                    String source=source();
                    if(film!=null&&source!=null)p.add("Не показывать здесь",()->{
                        e.draft.here().excluded.add(source+":"+id);e.selectOnHome(row,"",col);a.draw();
                    });
                    if(Home.shortcuts(row))p.add("Добавить",()->e.rows.addOne(row));
                    if(source!=null)p.add("Настроить ряд",()->{e.start();e.rows.row(source);});
                }
            }
            if(quick) {
                p.add("Настроить экран",e::start);
                if(a.prefs.contains("previous"))p.add("Отменить последнее изменение",
                    e::restorePrevious);
            }
            p.add("Назад",this::close);
        });
        menu.cancel=this::close;
    }

    private String source(){
        Layout.Mode mode=e.draft.here();
        if(mode.rows.contains(row))return row;
        if(row.equals("hero"))for(String key:mode.rows)
            if(Home.cinema(key)&&home.items(mode,key).contains(id))return key;
        return null;
    }

    private static void addTop(Editor e,boolean quick,boolean fromList) {
        Page page=e.show("Добавить кнопку","В верхнее меню",p->{
            List<String> nav=e.draft.nav;
            Set<String> choices=new LinkedHashSet<>(Arrays.asList("home","search","saved","watch","all","livetv","inputs"));
            for(TvApp app:e.home.apps)choices.add(app.id);
            choices.removeAll(nav);
            p.widgetRow="";p.widgetId="";e.moving=null;
            for(String key:choices) {
                if(p.position==p.entries.size()){
                    e.moving=e.draft.copy();
                    WidgetOrder.insert(e.moving,key);
                    mark(p,"top",key,e.moving.nav.indexOf(key));
                }
                p.add(title(e,key),()->{
                    e.moving=null;
                    WidgetOrder.insert(e.draft,key);
                    int pos=nav.indexOf(key);
                    if(quick){e.selectOnHome("top",key,pos);e.a.pop();}
                    else {
                        e.a.pages.pop();
                        if(!fromList)e.a.pages.pop();
                        e.a.pages.peek().position=pos;e.a.draw();
                    }
                }).app=e.home.app(key);
            }
            p.add("Назад",()->{e.moving=null;e.a.pop();});
        });
        page.cancel=()->{e.moving=null;e.a.pop();};
    }

    private void renameTop(){
        page("Переименовать","Название в верхнем меню",p->{
            p.add("Ввести название",()->e.input(title(e,id),value->{
                e.draft.navNames.put(id,value);finishRename();
            }));
            if(e.draft.navNames.containsKey(id))p.add("Вернуть исходное название",()->{
                e.draft.navNames.remove(id);finishRename();
            });
            p.add("Назад",a::pop);
        });
    }
    private void finishRename(){
        if(quick)e.selectOnHome(row,id,col);
        a.pages.pop();
        a.pages.peek().name=title(e,id);
        a.draw();
    }

    private void moveTop(){moveTop(false);}
    private void moveTop(boolean direct){
        Layout preview=e.moving=e.draft.copy();
        Page move=page("Переместить кнопку","Влево и вправо",p->{
            int pos=preview.nav.indexOf(id);
            mark(p,row,id,pos);
            p.add("Поставить здесь",()->{
                col=pos;e.moving=null;
                e.draft.nav.clear();e.draft.nav.addAll(preview.nav);
                if(quick){
                    e.selectOnHome(row,id,col);
                    if(direct)e.finishHomeMove(true);else a.pop();
                }
                else {
                    a.pages.pop();a.pages.pop();a.pages.peek().position=col;a.draw();
                }
            });
        });
        move.step=(x,y)->{if(x!=0)WidgetOrder.move(preview,id,x);};
        move.cancel=direct?()->e.finishHomeMove(false):this::cancelMove;
    }

    private int slotIndex(){return (row.equals("slot2")?2:0)+col;}
    private void moveSlot(){moveSlot(false);}
    private void moveSlot(boolean direct){
        int start=slotIndex();
        e.moving=e.draft.copy();
        int[] current={start};
        Page move=page("Переместить кнопку","Выберите место",p->{
            int pos=current[0];
            String key=pos<2?"slot0":"slot2";
            int dest=pos;
            mark(p,key,id,dest%2);
            p.add("Поменять местами",()->{
                e.draft=e.moving;e.moving=null;
                if(quick){
                    e.selectOnHome(key,id,dest%2);
                    if(direct)e.finishHomeMove(true);else a.pop();
                }
                else {
                    a.pages.pop();a.pages.pop();a.pages.peek().position=dest;a.draw();
                }
            });
        });
        move.step=(x,y)->{
            int next=WidgetOrder.step(current[0],x,y);
            if(next==current[0])return;
            current[0]=next;
            e.moving=e.draft.copy();
            WidgetOrder.swapSlots(e.moving,start,next,home.slot(e.draft,start),home.slot(e.draft,next));
        };
        move.cancel=direct?()->e.finishHomeMove(false):this::cancelMove;
    }

    private static int value(Layout.Style s,int index) {
        switch(index){
            case 0:return s.font;
            case 1:return s.size;
            case 2:return s.fill;
            case 3:return s.focus;
            case 4:return s.frame;
            default:return s.buttonSize;
        }
    }
    private static void set(Layout.Style s,int index,int v){
        switch(index){
            case 0:s.font=v;break;
            case 1:s.size=v;break;
            case 2:s.fill=v;break;
            case 3:s.focus=v;break;
            case 4:s.frame=v;break;
            default:s.buttonSize=v;
        }
    }
    private Layout.Style style(Layout layout){
        Layout.Style stored=layout.styles.get(styleKey);
        return stored==null?new Layout.Style():stored;
    }
    private void appearance(){
        page("Оформление кнопки",top?title(e,id):home.label(e.draft.here(),id),p->{
            Layout.Style current=style(e.draft);
            for(int i=0;i<ATTR.length;i++){
                if(id.equals("settings")&&i<2)continue;
                int field=i;
                p.add(ATTR[i]+"   ·   "+VALUES[i][value(current,i)],()->options(field));
            }
            if(!current.plain())p.add("Сбросить оформление",()->e.confirm("Сбросить оформление?",
                "Вернётся оформление по умолчанию.","Сбросить",()->{
                    e.draft.styles.remove(styleKey);
                    a.draw();
                }));
            p.add("Назад",a::pop);
        });
    }

    private void options(int field){
        e.moving=e.draft.copy();
        Layout.Style preview=style(e.moving);
        e.moving.styles.put(styleKey,preview);
        int old=value(preview,field);
        String[] labels=VALUES[field];
        Page menu=page(ATTR[field],"Оформление кнопки",p->{
            p.position=value(preview,field);
            for(int i=0;i<labels.length;i++){
                int option=i;
                p.add(e.check(i==old)+labels[i],()->{
                    set(preview,field,option);
                    if(preview.plain())e.draft.styles.remove(styleKey);
                    else e.draft.styles.put(styleKey,preview);
                    e.moving=null;
                    a.pop();
                });
            }
        });
        menu.step=(x,y)->set(preview,field,Math.max(0,Math.min(labels.length-1,menu.position+x+y)));
        menu.cancel=()->{e.moving=null;a.pop();};
    }
}

