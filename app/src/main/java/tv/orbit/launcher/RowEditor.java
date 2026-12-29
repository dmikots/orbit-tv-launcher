package tv.orbit.launcher;

import java.util.*;
import tv.orbit.launcher.MainActivity.Page;
import tv.orbit.launcher.data.*;
import tv.orbit.launcher.domain.ServiceLink;

/** Row identities survive renaming, sorting and temporary source loss. */
final class RowEditor {
    private static final String[] GROUP_NAMES={"Игры","Кино и сериалы","Входы телевизора","Музыка","Детям","Избранные приложения"};
    private static final String[] DEVICE_NAMES={"Приставка","Игровая консоль","Телевидение","Ноутбук","Медиаплеер"};
    private static final String[] SIZES={"Компактный","Обычный","Крупный"};
    private final Editor e;
    private final MainActivity a;
    private final Home home;

    RowEditor(Editor editor){e=editor;a=e.a;home=e.home;}
    private Layout.Mode mode(){return e.draft.here();}
    private String name(String key){return home.rowName(mode(),key);}
    private String label(String id){return home.label(mode(),id);}
    private void finish(boolean quick){
        if(quick)a.draw();
        else a.pop();
    }

    void list(){
        e.show("Ряды и источники","Порядок на главной",p->{
            Layout.Mode m=mode();
            for(String key:m.rows)p.add(name(key),()->row(key));
            p.previewKey=p.position<m.rows.size()?m.rows.get(p.position):"";
            p.add("Добавить ряд",this::available);
            if(!m.hiddenRows.isEmpty())p.add("Скрытые ряды",this::hidden);
            p.add("Готово",a::pop);
        });
    }

    void apps(){
        if(e.draft.mode==1){
            e.show("Приложения и входы","Выберите ярлык и его место на главной.",p->{
                for(TvApp app:home.apps)p.add(label(app.id),()->e.positionFor(app.id,false)).app=app;
                p.add("Готово",a::pop);
            });
            return;
        }
        e.show("Приложения и входы","Выберите группу, которую хотите изменить.",p->{
            Set<String> keys=new LinkedHashSet<>();
            for(String key:mode().rows)if(Home.shortcuts(key))keys.add(key);
            keys.add("apps");keys.add("inputs");keys.addAll(mode().groups.keySet());
            p.previewKey="";
            for(String key:keys){
                if(p.position==p.entries.size())p.previewKey=key;
                String suffix=mode().rows.contains(key)?"":"   ·   Скрыт";
                p.add(name(key)+suffix,()->row(key));
            }
            p.add("Новая группа",this::newGroup);
            p.add("Готово",a::pop);
        });
    }

    private void hidden(){
        e.show("Скрытые ряды","В настройках ряда можно вернуть его на прежнее место.",p->{
            for(String key:mode().hiddenRows.keySet())p.add(name(key),()->row(key));
            p.add("Готово",a::pop);
        });
    }

    private void available(){
        e.show("Добавить ряд","Новый ряд появится в конце списка.",p->{
            p.add("Новая группа",this::newGroup);
            Set<String> choices=new LinkedHashSet<>(Arrays.asList("apps","inputs","mix","saved"));
            for(ServiceLink.Provider provider:ServiceLink.Provider.values())choices.add(provider.name());
            for(Channel c:home.channels)choices.add("channel:"+c.id);
            choices.removeAll(mode().rows);
            choices.removeAll(mode().hiddenRows.keySet());
            p.previewKey="";
            for(String key:choices) {
                if(p.position==p.entries.size())p.previewKey=key;
                p.add(name(key),()->{
                    GroupEdit.show(mode(),key);
                    a.pages.pop();
                    a.pages.peek().position=mode().rows.indexOf(key);
                    row(key);
                });
            }
            if(!mode().hiddenRows.isEmpty())p.add("Скрытые ряды",this::hidden);
            p.add("Назад",a::pop);
        });
    }

    private void names(String title,String value,String[] suggestions,OrbitNameDialog.Result apply,Runnable reset) {
        e.show(title,"Выберите название или введите своё.",p->{
            p.add("Ввести название",()->e.input(value,apply));
            for(String preset:suggestions)if(!value.equals(preset))p.add(preset,()->apply.accept(preset));
            if(reset!=null)p.add("Вернуть исходное название",reset);
            p.add("Отмена",a::pop);
        });
    }

    private void newGroup(){
        names("Новая группа","",GROUP_NAMES,value->{
            String key=GroupEdit.create(mode(),value);
            a.pages.pop();
            if(a.pages.peek().name.equals("Добавить ряд"))a.pages.pop();
            if(a.pages.peek().name.equals("Ряды и источники"))a.pages.peek().position=mode().rows.indexOf(key);
            row(key);
            choose(key);
        },null);
    }

    private void rename(String id,boolean target) {
        String current=target?label(id):name(id);
        String[] preset=target?DEVICE_NAMES:GROUP_NAMES;
        boolean reset=mode().names.containsKey(id)&&!id.startsWith("group:");
        names("Переименовать",current,preset,value->{
            mode().names.put(id,value);
            a.pages.pop();a.pages.peek().name=value;a.draw();
        },reset?()->{
            mode().names.remove(id);
            a.pages.pop();a.pages.peek().name=target?label(id):name(id);a.draw();
        }:null);
    }

    void row(String key){
        e.show(name(key),"Настройки ряда",p->{
            Layout.Mode m=mode();
            p.previewKey=key;
            boolean enabled=m.rows.contains(key);
            if(!enabled)p.add("Добавить на главную",()->{GroupEdit.show(m,key);a.draw();});
            if(Home.shortcuts(key)){
                p.add("Ярлыки",()->members(key));
                p.add("Добавить ярлыки",()->choose(key));
            } else {
                if(key.equals("mix"))p.add("Источники",this::sources);
                if(!key.startsWith("channel:")){
                    String filter=m.series.contains(key+":film")?"Фильмы":m.series.contains(key+":tv")?"Сериалы":"Фильмы и сериалы";
                    p.add(filter,()->{
                        if(m.series.remove(key+":film"))m.series.add(key+":tv");
                        else if(!m.series.remove(key+":tv"))m.series.add(key+":film");
                        a.draw();
                    });
                }
            }
            if(enabled && m.rows.size()>1)p.add("Переместить",()->move(key,null,false));
            p.add("Переименовать",()->rename(key,false));
            p.add("Размер   ·   "+SIZES[sizeOf(key)],()->size(key,key));
            if(enabled)p.add("Скрыть на главной",()->{GroupEdit.hide(m,key);a.pop();});
            if(!Home.shortcuts(key)) {
                if(!e.draft.content && Home.cinema(key))p.add("Показывать кино на главной",()->{e.draft.content=true;a.draw();});
                for(String excluded:m.excluded)if(excluded.startsWith(key+":")){
                    p.add("Вернуть скрытые карточки",()->{
                        for(String item:new ArrayList<>(m.excluded))if(item.startsWith(key+":"))m.excluded.remove(item);
                        a.draw();
                    });
                    break;
                }
            }
            if(key.startsWith("group:"))p.add("Удалить группу",()->e.confirm("Удалить группу?",
                "Группа «"+name(key)+"» исчезнет с главной в этом режиме. Приложения останутся на телевизоре.",
                "Удалить",()->{GroupEdit.delete(m,key);a.pop();}));
            p.add("Готово",a::pop);
        });
    }

    private void sources(){
        e.show("Источники","Выберите сервисы для смешанного ряда.",p->{
            p.previewKey="mix";
            for(ServiceLink.Provider provider:ServiceLink.Provider.values()){
                String key=provider.name();
                List<String> hide=mode().hide;
                p.add(e.check(!hide.contains(key))+provider.name+"   ·   Каталог",()->{
                    if(!hide.remove(key))hide.add(key);
                    a.draw();
                });
            }
            p.add("Готово",a::pop);
        });
    }

    private int sizeOf(String key){
        Integer size=mode().sizes.get(key);
        return size==null?e.draft.size:size;
    }
    private void size(String row,String key) {
        boolean icon=!row.equals(key);
        Page page=e.show(icon?"Размер значка":"Размер","Размер в этой раскладке",p->{
            p.previewKey=row;
            if(icon)Widgets.mark(p,row,key,Math.max(0,ids(mode(),row,false).indexOf(key)));
            for(int i=0;i<SIZES.length;i++){
                int value=i;
                p.add(e.check(mode().sizes.containsKey(key)&&sizeOf(key)==value)+SIZES[i],()->{
                    mode().sizes.put(key,value);e.moving=null;a.pop();
                });
            }
            p.add(e.check(!mode().sizes.containsKey(key))+(icon?"Как в ряду":"Как на всём экране"),()->{
                mode().sizes.remove(key);e.moving=null;a.pop();
            });
        });
        page.position=!mode().sizes.containsKey(key)?3:sizeOf(key);
        e.moving=e.draft.copy();
        page.step=(x,y)->{
            page.position=Math.max(0,Math.min(page.entries.size()-1,page.position+x+y));
            if(page.position==3)e.moving.here().sizes.remove(key);
            else e.moving.here().sizes.put(key,page.position);
        };
        page.cancel=()->{e.moving=null;a.pop();};a.draw();
    }

    /** Freeze automatic membership only when an actual change is made. */
    private List<String> ids(Layout.Mode m,String key,boolean edit) {
        List<String> ids=m.groups.get(key);
        if(ids==null){
            ids=home.items(m,key);
            ids.remove("all");ids.remove("edit");
            if(edit)m.groups.put(key,ids);
        }
        return ids;
    }

    private void members(String key) {
        e.show(name(key),"Выберите ярлык или добавьте новый.",p->{
            p.previewKey=key;
            for(String id:ids(mode(),key,false))
                p.add(label(id),()->shortcut(key,id,false)).app=home.app(id);
            p.add("Добавить ярлыки",()->choose(key));
            if(!key.startsWith("group:") && (mode().groups.containsKey(key) || key.equals("apps")&&!mode().defaultPins))
                p.add("Вернуть автоматический список",()->e.confirm("Вернуть автоматический список?",
                    "Orbit снова расставит ярлыки автоматически.","Вернуть",()->{
                        mode().groups.remove(key);
                        if(key.equals("apps")){mode().defaultPins=true;mode().pins.clear();}
                        p.position=0;a.draw();
                    }));
            p.add("Готово",a::pop);
        });
    }

    private void choose(String key) {
        e.show("Добавить ярлыки","Отметьте приложения и входы для этого ряда.",p->{
            p.previewKey=key;
            List<String> selected=ids(mode(),key,false);
            for(TvApp app:home.apps){
                if(key.equals("inputs")&&!app.input)continue;
                p.add(e.check(selected.contains(app.id))+label(app.id),()->{
                    List<String> list=ids(mode(),key,true);
                    if(list.remove(app.id))GroupEdit.clearStart(mode(),key,app.id);
                    else list.add(app.id);
                    a.draw();
                }).app=app;
            }
            if(p.entries.isEmpty())p.add("Обновить список",a::refresh);
            p.add("Готово",a::pop);
        });
    }

    void addOne(String key){
        Page page=e.show("Добавить ярлык","Ярлык появится в конце ряда.",p->{
            p.previewKey=key;p.widgetRow="";p.widgetId="";e.moving=null;
            List<String> current=ids(mode(),key,false);
            for(TvApp app:home.apps){
                if(key.equals("inputs")&&!app.input || current.contains(app.id))continue;
                if(p.position==p.entries.size()){
                    e.moving=e.draft.copy();
                    ids(e.moving.here(),key,true).add(app.id);
                    GroupEdit.show(e.moving.here(),key);
                    Widgets.mark(p,key,app.id,current.size());
                }
                p.add(label(app.id),()->{
                    List<String> dest=ids(mode(),key,true);
                    if(!dest.contains(app.id))dest.add(app.id);
                    GroupEdit.show(mode(),key);
                    e.moving=null;
                    e.selectOnHome(key,app.id,dest.indexOf(app.id));
                    a.pop();
                }).app=app;
            }
            if(p.entries.isEmpty())p.add("Все ярлыки уже в ряду",a::pop);
            p.add("Назад",()->{e.moving=null;a.pop();});
        });
        page.cancel=()->{e.moving=null;a.pop();};
    }

    void shortcut(String key,String id,boolean quick){shortcut(key,id,quick,null);}
    void shortcut(String key,String id,boolean quick,Widgets widget) {
        Page page=e.show(label(id),home.title(id),p->{
            p.previewKey=key;
            List<String> targets=ids(mode(),key,false);
            boolean member=targets.contains(id);
            if(member && targets.size()>1)p.add("Переместить",()->move(key,id,quick));
            if(widget!=null){
                widget.styleEntry(p);
                p.add("Добавить",()->addOne(key));
            }
            if(!member || !mode().rows.contains(key))p.add("Закрепить на главной",()->{
                List<String> list=ids(mode(),key,true);
                if(!list.contains(id))list.add(id);
                GroupEdit.show(mode(),key);
                finish(quick);
            });
            p.add("Добавить в группу",()->destination(key,id,false));
            if(member)p.add("Перенести в группу",()->destination(key,id,true));
            p.add("Переименовать",()->rename(id,true));
            p.add("Размер значка",()->size(key,id));
            if(member && mode().rows.contains(key))p.add("Сделать стартовым",()->{
                mode().start=id;mode().startRow=key;e.draft.restore=false;finish(quick);
            });
            if(member)p.add(widget!=null?"Скрыть с главной":"Убрать из ряда",()->{
                int position=targets.indexOf(id);
                ids(mode(),key,true).remove(id);GroupEdit.clearStart(mode(),key,id);
                if(widget!=null)e.selectOnHome(key,"",position);
                finish(quick);
            });
            if(quick){
                p.add("Настроить ряд",()->{e.start();row(key);});
                p.add("Настроить экран",e::start);
                if(a.prefs.contains("previous"))p.add("Отменить последнее изменение",
                    e::restorePrevious);
            }
            p.add("Назад",()->{if(quick)e.draft=null;a.pop();});
        });
        if(quick)page.cancel=()->{e.draft=null;a.pop();};
    }

    private void destination(String from,String id,boolean move) {
        e.show(move?"Перенести в группу":"Добавить в группу",label(id),p->{
            Set<String> keys=new LinkedHashSet<>(mode().rows);
            keys.add("apps");keys.add("inputs");keys.addAll(mode().groups.keySet());
            p.previewKey="";
            for(String key:keys){
                if(!Home.shortcuts(key)||from.equals(key))continue;
                if(key.equals("inputs")&&!id.startsWith("input/"))continue;
                if(!move && ids(mode(),key,false).contains(id)&&mode().rows.contains(key))continue;
                if(p.position==p.entries.size())p.previewKey=key;
                String suffix=mode().rows.contains(key)?"":"   ·   Показать";
                p.add(name(key)+suffix,()->transfer(from,key,id,move));
            }
            p.add("Новая группа",()->names("Новая группа","",GROUP_NAMES,value->{
                a.pages.pop();
                transfer(from,GroupEdit.create(mode(),value),id,move);
            },null));
            p.add("Отмена",a::pop);
        });
    }

    private void transfer(String from,String to,String id,boolean move){
        GroupEdit.put(mode(),from,ids(mode(),from,move),to,ids(mode(),to,true),id,move);
        a.pop();
    }

    /** The in-progress order belongs only to the preview. */
    private void move(String key,String target,boolean quick){
        move(key,target,quick,false);
    }
    boolean canMoveOnHome(String key,String id) {
        if(!Home.shortcuts(key))return false;
        List<String> order=ids(a.layout.here(),key,false);
        return order.contains(id) && order.size()>1;
    }
    void moveOnHome(String key,String id) { move(key,id,true,true); }
    private void move(String key,String target,boolean quick,boolean direct){
        boolean horizontal=target!=null;
        String id=horizontal?target:key;
        Layout preview=e.draft.copy();
        List<String> order=horizontal?ids(preview.here(),key,true):preview.here().rows;
        if(!order.contains(id))return;
        int originalPosition=order.indexOf(id);
        e.moving=preview;
        Page page=e.show("Перемещение",horizontal?"Влево и вправо":"Вверх и вниз",p->{
            p.previewKey=key;
            p.position=order.indexOf(id);
            if(horizontal)Widgets.mark(p,key,id,p.position);
            for(String item:order){
                String title=horizontal?label(item):name(item);
                p.add(title+(item.equals(id)?horizontal?"     ↔":"     ↕":""),()->{
                    if(direct && order.indexOf(id)==originalPosition){e.finishHomeMove(false);return;}
                    List<String> original=horizontal?ids(mode(),key,true):mode().rows;
                    original.clear();original.addAll(order);
                    e.moving=null;
                    if(!quick) {
                        Iterator<Page> stack=a.pages.iterator();
                        stack.next();stack.next();
                        if(stack.hasNext()) {
                            Page parent=stack.next();
                            if(horizontal || parent.name.equals("Ряды и источники"))parent.position=order.indexOf(id);
                        }
                    }
                    if(quick&&horizontal)e.selectOnHome(key,id,order.indexOf(id));
                    if(direct)e.finishHomeMove(true);else a.pop();
                });
            }
        });
        page.step=(x,y)->Layout.move(order,id,horizontal?x:y);
        page.cancel=()->{if(direct)e.finishHomeMove(false);else {e.moving=null;a.pop();}};
    }
}

