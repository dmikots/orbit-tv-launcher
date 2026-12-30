package tv.orbit.launcher;

import static tv.orbit.launcher.OrbitMetrics.Event.*;
import static tv.orbit.launcher.OrbitMetrics.Value.*;

import java.util.*;
import tv.orbit.launcher.MainActivity.Page;
import tv.orbit.launcher.MainActivity.Fill;
import tv.orbit.launcher.data.*;
import tv.orbit.launcher.domain.*;

/** The only writer of layout state. Privacy is intentionally outside layout undo. */
final class Editor {
    static final String SETTINGS="Настройки", HOME_SCREEN="Главный экран";
    static final String SHARE_USAGE="Отправлять статистику использования";
    final MainActivity a;
    final Home home;
    Layout draft;
    Layout moving;
    OrbitNameDialog dialog;
    final RowEditor rows;
    private int candidate=-1;
    String help;
    Editor(MainActivity a) {this.a=a; home=a.home;rows=new RowEditor(this);}
    Layout preview() {
        if(moving!=null)return moving;
        if(candidate<0) return draft;
        Layout view=draft.copy(); view.mode=candidate;
        return view;
    }
    String message(Page page) {
        if(help!=null) return help;
        if(!draft.content) return "Кино скрыто на главной. Приложения и входы доступны.";
        if(page.previewKey.length()>0&&!page.previewKey.equals("apps")&&!page.previewKey.startsWith("slot")) {
            int n=home.items(draft.here(),page.previewKey).size();
            return n==0?"Пока нет карточек. На главной ряд скрыт.":"Карточек в ряду — "+n;
        }
        return "Настройки сохраняются автоматически.";
    }
    void checkpoint() {
        autosave(a.pages.peek());
    }
    void interrupt() {
        checkpoint();
        if(dialog!=null)dialog.dialog.dismiss();
        clear();
    }
    void autosave(Page page) {
        boolean temporary=moving!=null || candidate>=0 || page!=null && page.previewChoice;
        Layout value=LayoutAutosave.accepted(a.layout,draft,temporary);
        if(value!=null)persist(value,false);
    }
    private void persist(Layout value,boolean recoveredDraft) {
        Layout previous=a.layout;
        android.content.SharedPreferences.Editor changes=a.prefs.edit()
            .putString("previous",a.layout.encode()).putString("layout",value.encode());
        if(recoveredDraft)changes.remove("draft");
        changes.apply();
        if(a.layout.mode!=value.mode)home.reset();
        a.layout=value;
        if(previous.playNext!=value.playNext)a.playNext.sync();
        OrbitMetrics.report(a,LAYOUT_UPDATED);
        if(previous.wallpaper!=value.wallpaper || !previous.photo.equals(value.photo))OrbitMetrics.report(a,WALLPAPER_CHANGED);
        if(previous.weatherEnabled!=value.weatherEnabled || !previous.weatherCity.sameLocation(value.weatherCity))
            OrbitMetrics.report(a,SETTING_CHANGED,SETTING_WEATHER);
        if(previous.largeText!=value.largeText)OrbitMetrics.report(a,SETTING_CHANGED,SETTING_TEXT_SIZE);
        if(previous.mode!=value.mode)OrbitMetrics.report(a,SETTING_CHANGED,SETTING_HOME_MODE);
        if(previous.appTransparency!=value.appTransparency)OrbitMetrics.report(a,SETTING_CHANGED,SETTING_APP_TRANSPARENCY);
        if(previous.clock!=value.clock || previous.date!=value.date || !previous.nav.equals(value.nav)
            || !previous.navNames.equals(value.navNames))OrbitMetrics.report(a,SETTING_CHANGED,SETTING_HEADER);
    }
    void selectOnHome(String row,String id,int column) {
        home.current=row;
        home.columns.put(row,column);
        if(id.isEmpty())home.focus.remove(row);else home.focus.put(row,id);
    }
    void restorePrevious() {
        String previous=a.prefs.getString("previous",null);
        if(previous!=null)replace(Layout.decode(previous));
    }
    void exit(){
        autosave(a.pages.peek());
        clear();
        a.pages.clear(); a.draw();
    }
    void finishHomeMove(boolean confirmed) {
        if(confirmed)autosave(null);
        clear();
        a.pop();
    }
    void forgetUninstalledApp(String packageName) {
        Layout value=a.layout.copy();
        AppActionModel.removePackage(value,packageName);
        if(!value.encode().equals(a.layout.encode()))persist(value,false);
        if(draft!=null)AppActionModel.removePackage(draft,packageName);
    }
    void setPlayNextVisible(boolean visible) {
        if(draft!=null)draft.playNext=visible;
        else if(a.layout.playNext!=visible) {
            Layout value=a.layout.copy();
            value.playNext=visible;
            persist(value,false);
        }
        a.draw();
    }
    private void clear(){
        draft=null;moving=null;candidate=-1;help=null;
    }
    void beginQuick(){
        clear();
        draft=a.layout.copy();
    }
    Page show(String title,String hint,Fill fill){
        return show(title,hint,fill,Page.Kind.DEFAULT);
    }
    private Page show(String title,String hint,Fill fill,Page.Kind kind){
        Page p=new Page(title,hint,fill,kind);p.preview=true; a.push(p);return p;
    }
    void start() {
        OrbitMetrics.report(a,SETTINGS_OPENED);
        a.pages.clear();
        beginQuick();
        Page menu=show(SETTINGS,"",p->{
            p.add(HOME_SCREEN,this::homeSettings);
            p.add("Оформление",()->new Personalize(this).appearance());
            p.add("Пульт и запуск",()->new Personalize(this).remote());
            p.add("Приложения и входы",rows::apps);
            p.add("Приватность",this::privacy);
            p.add("О приложении",()->OrbitWelcome.about(a));
        },Page.Kind.SETTINGS_ROOT);
        menu.cancel=this::exit;
    }
    private void homeSettings() {
        show(HOME_SCREEN,"Выберите, как выглядит главный экран и что на нём показывать.",p->{
            p.add("Вид главной   ·   "+Layout.NAMES[draft.mode],this::modes);
            if(draft.mode==1)p.add("Четыре позиции",this::slots);
            else p.add("Ряды и источники",rows::list);
            p.add(check(draft.content)+"Кино на главной",()->{draft.content=!draft.content;a.draw();});
            if(android.os.Build.VERSION.SDK_INT>=26)
                p.add(check(a.playNext.active(draft))+PlayNextAccess.TITLE,()->a.playNext.select(!a.playNext.active(draft)));
            if(a.playNext.active(draft))
                p.add(PlayNextAccess.PERIOD+"   ·   "+a.playNext.period().label,this::playNextPeriod);
            p.add("Профили экрана",this::profiles);
            p.add("Назад",a::pop);
        });
    }
    private void playNextPeriod() {
        Page options=new Page("Срок показа",PlayNextAccess.PERIOD_HINT,p->{
            for(WatchNextPeriod period:WatchNextPeriod.values())
                p.add(check(period==a.playNext.period())+period.label,()->{
                    a.playNext.setPeriod(period);
                    a.pop();
                });
        });
        options.position=a.playNext.period().ordinal();
        options.preview=true;
        a.push(options);
    }
    void modes() {
        candidate=draft.mode;
        Page p=show("Вид главной","",page->{
            page.position=candidate;
            for(int i=0;i<3;i++) {
                int mode=i;
                page.add(check(draft.mode==i)+Layout.NAMES[i],()->{draft.mode=mode;candidate=-1;a.pop();});
            }
        },Page.Kind.HOME_LAYOUT);
        p.selectionChanged=position->candidate=position;
        p.step=(x,y)->candidate=Math.max(0,Math.min(2,candidate+x+y));
        p.cancel=()->{candidate=-1;a.pop();};
    }
    String check(boolean yes){return yes?"✓   ":"＋   ";}
    void confirm(String question,String hint,String action,Runnable accept) {
        show(question,hint,p->{
            p.add("Отмена",a::pop);
            p.add(action,()->{a.pages.pop();accept.run();});
        });
    }
    void input(String value,OrbitNameDialog.Result result) {
        Layout active=draft;
        dialog=new OrbitNameDialog(a,"Название",value,text->{if(active==draft)result.accept(text);});
        OrbitNameDialog shown=dialog;
        dialog.dialog.setOnDismissListener(ignored->{if(dialog==shown)dialog=null;});
    }
    void profiles(){
        show("Профили экрана","На телевизоре можно сохранить три раскладки. Фото, список «Моё» и настройки приватности хранятся отдельно.",p->{
            for(int i=1;i<=3;i++) {
                String key="profile."+i,title="Профиль "+i;
                String stored=a.prefs.getString(key,null);
                p.add(title+"   ·   "+(stored==null?"Пусто":Layout.NAMES[Layout.decode(stored).mode]),()->profile(key,title));
            }
            if(a.prefs.contains("previous"))p.add("Восстановить предыдущую раскладку",this::restorePrevious);
            if(a.prefs.contains("draft"))p.add("Продолжить черновик",()->confirm("Восстановить черновик?",
                "Orbit применит изменения из черновика предыдущей версии.","Восстановить",()->{
                    draft=Layout.decode(a.prefs.getString("draft",null));
                    Layout value=LayoutAutosave.accepted(a.layout,draft,false);
                    if(value!=null)persist(value,true);
                    else a.prefs.edit().remove("draft").apply();
                    a.draw();
                }));
            p.add("Сбросить раскладку",()->confirm("Сбросить раскладку?",
                "Orbit сбросит все раскладки. Профили и список «Моё» сохранятся.",
                "Сбросить",()->replace(new Layout())));
            p.add("Готово",a::pop);
        });
    }
    void profile(String key,String title){
        show(title,"Сохраните текущую раскладку в профиле. Личное фото сменится тёмным фоном.",p->{
            String stored=a.prefs.getString(key,null);
            Runnable save=()->{
                a.prefs.edit().putString(key,LayoutProfile.capture(draft).encode()).apply();
                a.notice(title+" сохранён");a.pop();
            };
            if(stored!=null){
                p.add("Загрузить раскладку",()->confirm("Загрузить раскладку?",
                    "Загрузка профиля заменит текущую раскладку.","Загрузить",()->replace(Layout.decode(stored))));
                p.add("Заменить текущей раскладкой",()->confirm("Заменить "+title.toLowerCase(Locale.ROOT)+"?",
                    "Orbit перезапишет профиль текущей раскладкой.","Заменить",save));
                p.add("Удалить профиль",()->confirm("Удалить "+title.toLowerCase(Locale.ROOT)+"?",
                    "Главный экран и другие профили останутся без изменений.","Удалить",()->{
                    a.prefs.edit().remove(key).apply();a.pop();
                }));
            }else p.add("Сохранить текущую раскладку",save);
            p.add("Назад",a::pop);
        });
    }
    private void replace(Layout layout) {
        draft=layout;
        a.draw();
    }
    void privacy() {
        show("Приватность","Настройка действует во всех раскладках. Orbit не собирает историю просмотра.",p->{
            p.add(check(home.privateMode)+"Скрыть «Моё» на главной",()->{
                home.privateMode=!home.privateMode;
                a.prefs.edit().putBoolean("private",home.privateMode).apply();a.draw();
            });
            if(OrbitMetrics.configured())p.add(check(OrbitMetrics.enabled(a))+SHARE_USAGE,()->{
                OrbitMetrics.setEnabled(a,!OrbitMetrics.enabled(a));
                a.draw();
            });
            p.add("Назад",a::pop);
        });
    }
    void slots() {
        Page page=show("Четыре позиции","Выберите плитку, которую хотите изменить.",p->{
            for(int i=0;i<4;i++) {
                int index=i;
                p.add((i+1)+"   "+home.label(draft.here(),home.slot(draft,i)),()->Widgets.position(this,index));
            }
            p.add("Готово",a::pop);
        });
        gridKeys(page);
    }
    private void gridKeys(Page page) {
        page.step=(x,y)->{
            if(page.position==4){if(y<0)page.position=3;return;}
            int next=page.position+x+y*2;
            if(x!=0&&next/2!=page.position/2)return;
            page.position=Math.max(0,Math.min(4,next));
        };
    }
    void slot(int index,boolean quick) {
        show("Заменить позицию "+(index+1),"Выберите фильм, приложение или вход.",p->{
            p.add("Все приложения",()->assign(index,"all",quick));
            p.add("Поиск",()->assign(index,"search",quick));
            p.add("Моё",()->assign(index,"saved",quick));
            for(Film f:home.films)p.add(f.title,()->assign(index,f.id,quick));
            for(TvApp app:home.apps)p.add(home.label(draft.here(),app.id),()->assign(index,app.id,quick)).app=app;
            for(Channel c:home.channels)for(Program program:c.programs)
                p.add(program.title,()->assign(index,"program:"+program.id,quick));
            p.add("Назад",a::pop);
        });
    }
    private void assign(int index,String id,boolean quick) {
        draft.here().slots.set(index,id);
        if(quick){selectOnHome(index<2?"slot0":"slot2",id,index%2);a.pop();}
        else {a.pages.pop();a.pop();}
    }
    void positionFor(String id,boolean quick) {
        Page page=show("Выберите позицию",home.label(draft.here(),id),p->{
            for(int i=0;i<4;i++){
                int index=i;
                p.add((i+1)+"   "+home.label(draft.here(),home.slot(draft,i)),()->{
                    draft.here().slots.set(index,id);
                    if(quick)selectOnHome(index<2?"slot0":"slot2",id,index%2);
                    a.pop();
                });
            }
            p.add("Отмена",()->{if(quick)draft=null;a.pop();});
        });
        gridKeys(page);
        if(quick)page.cancel=()->{draft=null;a.pop();};
    }
    /** Long OK in the complete applications list also works outside Home. */
    void quick(String id) {
        if(a.pages.isEmpty()){Widgets.open(a);return;}
        TvApp app=home.app(id);
        if(app==null)return;
        beginQuick();
        if(draft.mode==1)positionFor(id,true);
        else rows.shortcut(app.input?"inputs":"apps",id,true);
    }
}
