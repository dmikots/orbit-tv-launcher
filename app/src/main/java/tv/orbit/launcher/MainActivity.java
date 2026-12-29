package tv.orbit.launcher;

import static tv.orbit.launcher.Stage.*;
import static tv.orbit.launcher.OrbitMetrics.Event.*;
import static tv.orbit.launcher.OrbitMetrics.Value.*;
import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.IntConsumer;
import tv.orbit.launcher.data.*;
import tv.orbit.launcher.domain.*;

public final class MainActivity extends Activity {
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    final Home home=new Home();
    private final AppTileActions appTiles=new AppTileActions(this);
    final Deque<Page> pages=new ArrayDeque<>();
    private HomeRenderer renderer;
    private Stage stage;
    private OrbitSources sources;
    SharedPreferences prefs;
    Layout layout;
    WeatherController weather;
    Editor editor;
    private boolean pressed, held, pending, refreshAgain, homeRole, wasStopped, resumed;
    private long idleSince=-1;
    private boolean homeMetricLogged, resumedBefore, leftAfterLaunch;
    private OrbitMetrics.Value homeEntry, dispatchedTarget;
    private final EnumSet<OrbitMetrics.Value> inputUsed=EnumSet.noneOf(OrbitMetrics.Value.class);

    final AccessState.Journey journey=new AccessState.Journey();
    private Page handoffPage;
    private final Runnable tick=new Runnable() {
        public void run() { draw(); stage.postDelayed(this,60000-System.currentTimeMillis()%60000); }
    };
    private final Runnable idleSaver=()->{
        if(idleSince>=0 && saverCanStart() &&
                LoopScenes.remaining(layout.screensaverMinutes,idleSince,SystemClock.uptimeMillis())==0)
            WallpaperSaver.open(this,layout,ENTRY_IDLE);
        else scheduleSaver();
    };
    private final Runnable hold=()->{
        if(!pressed) return;
        held=true;
        if(pages.isEmpty()) context();
        else if(pages.peek().entry().hold!=null) pages.peek().entry().hold.run();
        else held=false;
    };
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs=getSharedPreferences("orbit",MODE_PRIVATE);
        layout=Layout.decode(prefs.getString("layout",null));
        appTiles.restore(state);
        weather=new WeatherController(this);
        home.privateMode=prefs.getBoolean("private",true);
        Layout.read(home.saved,prefs.getString("saved",""));
        sources=new OrbitSources(this);
        stage=new Stage(this,this::draw);
        renderer=new HomeRenderer(this,home,stage);
        editor=new Editor(this);
        setContentView(stage);
        homeRole=Variant.HOME && getIntent().hasCategory(Intent.CATEGORY_HOME);
        home.films=sources.films();
        if(layout.migrated) {
            prefs.edit().putString("layout",layout.encode()).remove("row0").apply();
        }
        PhotoPicker.prune(this);
        if(layout.restore) restore();
        home.update(layout);
    }
    void restore() {
        String key=prefs.getString("row"+layout.mode,"");
        if(key.isEmpty()) return;
        home.current=key;
        home.focus.put(key,prefs.getString("id"+layout.mode,""));
        home.columns.put(key,prefs.getInt("column"+layout.mode,0));
    }
    @Override protected void onResume() {
        super.onResume();
        resumed=true;
        wasStopped=false;
        inputUsed.clear();
        homeMetricLogged=false;
        homeEntry=resumedBefore?ENTRY_RESUME:getIntent().hasCategory(Intent.CATEGORY_HOME)?ENTRY_HOME:ENTRY_ICON;
        resumedBefore=true;
        OrbitMetrics.resume(this);
        if(leftAfterLaunch && dispatchedTarget!=null) {
            OrbitMetrics.report(this,LAUNCH_RETURNED,dispatchedTarget);
            dispatchedTarget=null;
        }
        leftAfterLaunch=false;
        homeRole=Personalize.defaultHome(this);
        stage.motion.active(hasWindowFocus());
        stage.videoActive(hasWindowFocus());
        scheduleSaver();
        if(journey.resumed() && pages.peek()==handoffPage) draw();
        TimerClock.resume(this);
        if(hasWindowFocus())OrbitWelcome.firstVisit(this);
        stage.post(tick);
        refresh();
    }
    void refresh() {
        if(pending) { refreshAgain=true; return; }
        if(isDestroyed() || isFinishing()) return;
        pending=true;
        worker.execute(()->{
            List<TvApp> apps=sources.apps();
            runOnUiThread(()->{
                if(isDestroyed()) return;
                home.apps=apps; draw();
            });
            List<Channel> channels=sources.channels();
            List<ContinueWatching> continueWatching=sources.continueWatching();
            runOnUiThread(()->{
                pending=false;
                if(!isDestroyed()){
                    home.channels=channels;
                    home.continueWatching=continueWatching;
                    home.continueWatchingLoaded=true;
                    int matches=0;
                    for(Film film:home.films) for(ServiceLink link:film.services)
                        if(PublishedOffer.label(channels,link)!=null) matches++;
                    android.util.Log.d("OrbitSources","rows="+channels.size()+" matches="+matches);
                    draw();
                    if(refreshAgain) { refreshAgain=false; refresh(); }
                }
            });
        });
    }
    @Override protected void onPause() {
        resumed=false;
        leftAfterLaunch=dispatchedTarget!=null;
        OrbitMetrics.pause(this);
        scheduleSaver();
        TimerClock.pause(this);
        stage.motion.active(false); stage.removeCallbacks(tick); stopPress();
        stage.clearPointer();
        stage.videoActive(false);
        if(!home.rows.isEmpty()) {
            prefs.edit().putString("row"+layout.mode,home.row().key)
                .putString("id"+layout.mode,home.id()).putInt("column"+layout.mode,home.column(home.row())).apply();
        }
        super.onPause();
    }
    @Override protected void onStop() {
        wasStopped=true;
        journey.stopped();
        editor.checkpoint();
        super.onStop();
    }
    @Override protected void onDestroy() {

        weather.close();
        stage.close(); worker.shutdownNow(); super.onDestroy();
    }
    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if(level>=TRIM_MEMORY_RUNNING_LOW) stage.trim();
    }
    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if(stage!=null) {
            stage.motion.active(focused && !wasStopped);
            stage.videoActive(focused && resumed);
            Page page=pages.peek();
            if(!focused) {
                if(stage.finishPointer(false))draw();
                if(page!=null && page.wallpaperSaver!=null)page.wallpaperSaver.cancelInput();
            }
            if(focused && resumed)OrbitWelcome.firstVisit(this);
            if(focused && resumed && pages.isEmpty() && !homeMetricLogged)draw();
            scheduleSaver();
        }
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(!appTiles.result(request,result))PhotoPicker.result(this,request,result,data);
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        appTiles.save(state);
    }
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if(!Variant.HOME || !Intent.ACTION_MAIN.equals(intent.getAction()) || !intent.hasCategory(Intent.CATEGORY_HOME))return;
        TimerPopup.dismissInside(this);
        boolean repeat=!wasStopped && pages.isEmpty() && homeRole;
        homeRole=Personalize.defaultHome(this);
        stopPress(); stage.clearPointer(); stage.motion.waitForIdle();
        journey.clear(); handoffPage=null;
        editor.interrupt(); pages.clear();
        homeMetricLogged=false;
        homeEntry=ENTRY_HOME;
        if(repeat) shortcut(layout.homeAction);
        else { if(!layout.restore)home.reset();draw(); }
    }
    private void shortcut(int what) {
        switch(what) {
            case 1: apps();break;
            case 2: search();break;
            case 3: library("Моё",null,true);break;
            case 4: editor.start();break;
            case 5:
                push(new Page("Входы","Выберите источник сигнала.",page->{
                    for(TvApp app:home.apps)if(app.input)page.add(app.label,()->launch(app)).app=app;
                    if(page.entries.isEmpty())page.add("Нет доступных входов",this::pop);
                    page.add("Назад",this::pop);
                }));break;
            case 6: library("Где смотреть",null,false);break;
            case 7: context();break;
            default: home.reset();draw();
        }
    }
    @Override public void onBackPressed() {
        stopPress(); stage.clearPointer();
        if(!pages.isEmpty()) {
            Page p=pages.peek();
            if(p.largeQr) { p.largeQr=false;draw();return; }
            if(p.markMenu) { closeMark(p);return; }
            if(p.cancel!=null) p.cancel.run(); else pop();
        } else if(homeRole) {
            home.reset(); draw();
        } else finish();
    }
    void stopPress(){ stage.removeCallbacks(hold); pressed=false; held=false; }
    boolean airMouseEnabled() { return layout.airMouse; }
    void pointerActivity(boolean action) {
        onUserInteraction();
        if(action) { inputMetric(INPUT_POINTER); stopPress(); stage.motion.waitForIdle(); }
    }
    private void inputMetric(OrbitMetrics.Value input) {
        if(OrbitMetrics.enabled(this) && inputUsed.add(input))OrbitMetrics.report(this,INPUT_USED,input);
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        onUserInteraction();
        int code=event.getKeyCode();
        boolean down=event.getAction()==KeyEvent.ACTION_DOWN;
        boolean direction=code==KeyEvent.KEYCODE_DPAD_LEFT || code==KeyEvent.KEYCODE_DPAD_RIGHT ||
            code==KeyEvent.KEYCODE_DPAD_UP || code==KeyEvent.KEYCODE_DPAD_DOWN;
        boolean confirm=code==KeyEvent.KEYCODE_DPAD_CENTER || code==KeyEvent.KEYCODE_ENTER ||
            code==KeyEvent.KEYCODE_NUMPAD_ENTER;
        boolean editing=getCurrentFocus() instanceof EditText;
        if(down && !editing && event.getRepeatCount()==0 &&
                (direction || code==KeyEvent.KEYCODE_DPAD_CENTER))inputMetric(INPUT_DPAD);
        if(code==KeyEvent.KEYCODE_ESCAPE && airMouseEnabled() && !editing) {
            if(event.getAction()==KeyEvent.ACTION_UP && !event.isCanceled())onBackPressed();
            return true;
        }
        boolean pointerFocus=down && !editing && (direction || confirm || code==KeyEvent.KEYCODE_MENU)
            && stage.finishPointer(direction || confirm || (pages.isEmpty() && layout.menuAction==0),!confirm);
        Page page=pages.peek();
        if(page!=null && page.wallpaperSaver!=null && page.wallpaperSaver.key(event))return true;
        if(!pages.isEmpty() && pages.peek().searchScreen!=null &&
                pages.peek().searchScreen.key(event)) return true;
        stage.motion.waitForIdle();
        Remote action=Remote.action(code,editing);
        if(action==Remote.SYSTEM) return super.dispatchKeyEvent(event);
        if(action==Remote.BACKSPACE) {
            if(event.getAction()==KeyEvent.ACTION_UP && !event.isCanceled()) {
                stopPress();
                onBackPressed();
            }
            return true;
        }
        if(action==Remote.OK) {
            if(down && event.getRepeatCount()==0) {
                if(pointerFocus)draw();
                pressed=true; held=false; stage.postDelayed(hold,ViewConfiguration.getLongPressTimeout());
            } else if(down && pressed && !held && event.isLongPress()) {
                stage.removeCallbacks(hold);
                hold.run();
            } else if(!down) {
                boolean run=pressed&&!held&&!event.isCanceled();
                stopPress();
                if(run) { if(pages.isEmpty()) open(); else pages.peek().entry().run.run(); }
            }
            return true;
        }
        if(action==Remote.MENU) {
            if(down&&event.getRepeatCount()==0&&pages.isEmpty()) {
                if(layout.menuAction==0)context();else shortcut(layout.menuAction);
            } else if(pointerFocus)draw();
            return true;
        }
        if(action==Remote.COLOR) {
            int[] map={layout.redAction,layout.greenAction,layout.yellowAction,layout.blueAction};
            int target=map[event.getKeyCode()-KeyEvent.KEYCODE_PROG_RED];
            if(target==0||!pages.isEmpty())return super.dispatchKeyEvent(event);
            if(down&&event.getRepeatCount()==0)shortcut(target);
            return true;
        }
        int x=action==Remote.LEFT?-1:action==Remote.RIGHT?1:0;
        int y=action==Remote.UP?-1:action==Remote.DOWN?1:0;
        if(x==0 && y==0) return super.dispatchKeyEvent(event);
        if(down&&!pressed && (moveSelection(x,y) || pointerFocus))draw();
        return true;
    }
    private boolean moveSelection(int x,int y) {
        Page p=pages.peek();
        if(p==null)return home.move(x,y);
        if(p.largeQr) p.largeQr=false;
        if(p.step!=null) p.step.move(x,y);
        else if(p.film!=null && p.service==null && !p.markMenu) {
            if(x!=0 && p.entry().service!=null) {
                int next=p.position+x;
                if(next>=0 && next<p.entries.size() && p.entries.get(next).service!=null) {
                    p.position=next;p.servicePosition=next;
                }
            } else if(y>0 && p.entry().service!=null) {
                p.servicePosition=p.position;
                if(p.position+1<p.entries.size()) {
                    int next=p.position+1;
                    while(next<p.entries.size() && p.entries.get(next).service!=null) next++;
                    if(next<p.entries.size()) p.position=next;
                }
            } else if(y<0 && p.entry().service==null) p.position=p.servicePosition;
            else if(x!=0 && p.entry().service==null) {
                int first=0;
                while(first<p.entries.size() && p.entries.get(first).service!=null) first++;
                p.position=Math.max(first,Math.min(p.entries.size()-1,p.position+x));
            }
        } else p.position=Math.max(0,Math.min(p.entries.size()-1,p.position+y));
        return true;
    }
    void pointerScroll(int x,int y,float stageX,String hit,boolean hoverChanged) {
        Page p=pages.peek();
        if(p!=null && p.searchScreen!=null) {
            if(p.searchScreen.scroll(stageX,x,y) || hoverChanged)draw();
            return;
        }
        if(p!=null && p.previewChoice && y!=0 && stageX>=43 && stageX<=385) {
            p.position=Math.max(0,Math.min(p.entries.size()-1,p.position+y));
            draw();
            return;
        }
        boolean menuColumn=stageX>=43 && stageX<=385;
        if(p!=null && (p.wallpaperSaver!=null || p.step!=null || hit==null && !menuColumn)) {
            if(hoverChanged)draw();
            return;
        }
        int dx=Integer.signum(x), dy=Integer.signum(y);
        boolean changed=hoverChanged;
        for(int i=0;i<Math.max(Math.abs(x),Math.abs(y));i++)changed |= moveSelection(dx,dy);
        if(changed)draw();
    }
    @Override public void onUserInteraction() {
        super.onUserInteraction();
        idleSince=-1;
        if(stage!=null)scheduleSaver();
    }

    private boolean saverCanStart() {
        return resumed && !isFinishing() && !isDestroyed() && hasWindowFocus() &&
            pages.isEmpty() && layout.screensaverMinutes>0;
    }

    private void scheduleSaver() {
        stage.removeCallbacks(idleSaver);
        if(!saverCanStart()) {
            idleSince=-1;
            return;
        }
        long now=SystemClock.uptimeMillis();
        if(idleSince<0)idleSince=now;
        long remaining=LoopScenes.remaining(layout.screensaverMinutes,idleSince,now);
        if(remaining>=0)stage.postDelayed(idleSaver,remaining);
    }
    void open() {
        String id=home.id();
        if(home.row().key.equals("top"))OrbitMetrics.report(this,TAB_OPENED,tabMetric(id));
        switch(id) {
            case "timer": TimerClock.show(this);break;
            case "inputs": shortcut(5);break;
            case "home": home.reset();draw();break;
            case "saved": library("Моё",null,true);break;
            case "watch": library("Где смотреть",null,false);break;
            case "search": search();break;
            case "settings": case "edit": editor.start();break;
            case "all": apps();break;
            case "livetv":
                startActivity(new Intent(this,LiveTvActivity.class)
                    .putExtra(LiveTvActivity.AIR_MOUSE,layout.airMouse)
                    .putExtra(LiveTvActivity.LARGE_TEXT,layout.largeText)
                    .putExtra(LiveTvActivity.CELL_TRANSPARENCY,layout.channelTransparency));
                break;
            default:
                ContinueWatching resume=home.continuation(id);
                if(resume!=null) {
                    if(!trackedLaunch(TARGET_PLAY_NEXT,()->sources.resumeProgram(this,resume))) unavailable();
                    break;
                }
                Film f=home.film(id); TvApp a=home.app(id); Program p=home.program(id);
                if(f!=null) details(f);
                else if(a!=null) launch(a);
                else if(p!=null) { if(!trackedLaunch(TARGET_SERVICE,()->sources.openProgram(this,p))) unavailable(); }
                else editor.start();
        }
    }
    private OrbitMetrics.Value tabMetric(String id) {
        switch(id) {
            case "home": return SCREEN_HOME;
            case "search": return SCREEN_SEARCH;
            case "all": return SCREEN_APPS;
            case "livetv": return SCREEN_LIVE;
            case "timer": return SCREEN_TIMER;
            case "settings": return SCREEN_SETTINGS;
            default: return SCREEN_CUSTOM;
        }
    }
    void context() {
        if(!appTiles.open())Widgets.open(this);
    }
    private interface Launch { boolean send(); }
    private boolean trackedLaunch(OrbitMetrics.Value target,Launch action) {
        OrbitMetrics.report(this,LAUNCH_REQUESTED,target);
        boolean dispatched=action.send();
        OrbitMetrics.report(this,LAUNCH_RESULT,target,dispatched?OUTCOME_DISPATCHED:OUTCOME_FAILED);
        if(dispatched && OrbitMetrics.enabled(this))dispatchedTarget=target;
        return dispatched;
    }
    void launch(TvApp app){
        if(!trackedLaunch(app.input?TARGET_INPUT:TARGET_APP,()->sources.launchApp(this,app)))unavailable();
    }
    void unavailable(){notice("Не удалось открыть. Проверьте приложение на телевизоре.");refresh();}
    void notice(String text){Toast.makeText(this,text,Toast.LENGTH_SHORT).show();}
    void toggle(Film film) {
        if(!home.saved.remove(film.id)) home.saved.add(film.id);
        prefs.edit().putString("saved",Layout.join(home.saved)).apply(); draw();
    }
    String saveLabel(Film film){return home.saved.contains(film.id)?"Убрать из «Моего»":"Сохранить в «Моё»";}
    void details(Film film) {
        OrbitMetrics.report(this,CONTENT_INFO_OPENED);
        Page p=new Page(film.title,"Выберите сервис. Условия просмотра уточняйте в нём.",page->{
            for(ServiceLink link:film.services) {
                String name=link.provider.name;
                page.add(name,()->offer(film,link)).service=link;
            }
            page.add(saveLabel(film),()->toggle(film));
            page.add("Назад",this::pop);
        });
        p.film=film;
        push(p);
    }
    String accessKey(Film film,ServiceLink link) {
        return AccessState.key(film.id,link.provider);
    }
    AccessState.Mark mark(Film film,ServiceLink link) {
        String key=accessKey(film,link);
        String value=prefs.getString(key,null);
        AccessState.Mark mark=AccessState.decode(value,System.currentTimeMillis());
        if(value!=null && mark==null) prefs.edit().remove(key).apply();
        return mark;
    }
    String markLabel(Film film,ServiceLink link) {
        AccessState.Mark value=mark(film,link);
        return value==null?null:"Вы отметили · "+value.label;
    }
    void closeMark(Page page) {
        page.markMenu=false; page.restoreMarkFocus=true; draw();
    }
    void saveMark(Page page,AccessState.Mark value) {
        String key=accessKey(page.film,page.service);
        SharedPreferences.Editor edit=prefs.edit();
        if(value==null) edit.remove(key);
        else edit.putString(key,AccessState.encode(value,System.currentTimeMillis()));
        edit.apply();
        journey.clear(); handoffPage=null;
        closeMark(page);
    }
    void handoff(Page page,boolean success) {
        if(!success) { notice("Не удалось открыть. Попробуйте QR-код."); return; }
        journey.launched(accessKey(page.film,page.service));
        handoffPage=page;
    }
    boolean canOpen(ServiceLink link) { return sources.canOpenOffer(link); }
    void offer(Film f,ServiceLink link) {
        Page p=new Page(link.provider.name,"Общая отметка хранится на этом телевизоре 30 дней.",page->{
            if(page.markMenu) {
                for(AccessState.Mark value:AccessState.Mark.values())
                    page.add(value.label,()->saveMark(page,value));
                if(mark(f,link)!=null) page.add("Снять отметку",()->saveMark(page,null));
                page.add("Назад",()->closeMark(page));
                return;
            }
            String service=link.provider.name;
            String linkAction=link.provider==ServiceLink.Provider.START
                    ?"Открыть ссылку в START":"Открыть карточку в "+service;
            boolean direct=sources.canOpenOffer(link);
            if(direct) page.add(linkAction,()->
                handoff(page,trackedLaunch(TARGET_SERVICE,()->sources.openOffer(this,link))));
            TvApp a=home.installed(link);
            if(a!=null) page.add("Открыть приложение "+service,()->
                handoff(page,trackedLaunch(TARGET_SERVICE,()->sources.launchApp(this,a)))).app=a;
            page.phoneOnly=!direct && a==null;
            if(!page.phoneOnly) page.add("На телефоне",()->{page.largeQr=!page.largeQr;draw();}).phone=true;
            page.add("Отметить доступ",()->{page.markMenu=true;page.position=0;draw();});
            page.add("Другие сервисы",this::pop);
        });
        p.qr=link.webUrl; p.film=f; p.service=link; push(p);
    }
    void apps() {
        push(new Page("Все приложения","ОК открывает приложение. Удерживайте ОК, чтобы настроить ярлык.",page->{
            for(TvApp app:home.apps) page.add(app.label,()->launch(app),()->editor.quick(app.id)).app=app;
            page.add("Настроить экран",editor::start);
            page.add("Назад",this::pop);
        }));
    }
    void search(){
        OrbitMetrics.report(this,SEARCH_OPENED);
        Page page=new Page("Поиск","",p->p.add("Назад",this::pop));
        page.searchScreen=new SearchScreen(this);
        push(page);
    }
    String norm(String text){return text.toLowerCase(Locale.ROOT).replace('ё','е');}
    void library(String title,String query,boolean saved) {
        String term=query==null?"":norm(query);
        push(new Page(title,query!=null?"По запросу «"+query+"»":saved?"Сохранено на этом телевизоре":"Фильмы и сериалы из каталога",page->{
            if(query!=null) for(TvApp a:home.apps) if(norm(a.label).contains(term)) page.add(a.label,()->launch(a)).app=a;
            for(Film f:home.films) if((!saved||home.saved.contains(f.id))&&norm(f.title+" "+f.genre).contains(term))
                page.add(f.title,()->details(f)).film=f;
            if(page.entries.isEmpty()) page.hint=saved?"Пока пусто. Откройте фильм и выберите «Сохранить в Моё».":"Ничего не найдено";
            if(query!=null) page.add("Новый поиск",()->{pop();search();});
            page.add("Назад",this::pop);
        }));
    }
    interface Fill { void fill(Page page); }
    interface Step { void move(int x,int y); }
    static class Entry {
        final String name;
        final Runnable run,hold;
        TvApp app;
        Film film;
        ServiceLink service;
        boolean phone;
        Entry(String name,Runnable run,Runnable hold) { this.name=name;this.run=run;this.hold=hold; }
    }
    static class Page {
        enum Kind { DEFAULT, SETTINGS_ROOT, HOME_LAYOUT }
        final ArrayList<Entry> entries=new ArrayList<>();
        final Kind kind;
        String name,hint,qr;
        Film film;
        ServiceLink service;
        int position;
        final Fill fill;
        Step step;
        IntConsumer pointerSelection;
        Runnable cancel;
        SearchScreen searchScreen;
        WallpaperSaver wallpaperSaver;
        OrbitWelcome.Screen welcome;
        CellAppearance.Kind cellPreview;
        int[] cellLevels;
        int servicePosition;
        boolean preview, previewChoice, markMenu, restoreMarkFocus, largeQr, phoneOnly, wallpaperLoopPreview, qrMetricLogged;
        String previewKey="",widgetRow="",widgetId=""; int widgetCol;
        Page(String name,String hint,Fill fill){this(name,hint,fill,Kind.DEFAULT);}
        Page(String name,String hint,Fill fill,Kind kind){
            this.name=name;this.hint=hint;this.fill=fill;this.kind=kind;
        }
        Entry add(String name,Runnable run) {return add(name,run,null);}
        Entry add(String name,Runnable run,Runnable hold) {Entry e=new Entry(name,run,hold);entries.add(e);return e;}
        Entry entry(){return entries.get(position);}
        void select(int index) {
            position=index;
            if(entry().service!=null)servicePosition=index;
            if(pointerSelection!=null)pointerSelection.accept(index);
        }
        boolean showsHomeLayout(){
            return kind==Kind.HOME_LAYOUT || kind==Kind.SETTINGS_ROOT && entry().name.equals(Editor.HOME_SCREEN);
        }
    }
    void push(Page page){pages.push(page);draw();}
    void pop(){
        if(pages.peek()==handoffPage) { journey.clear(); handoffPage=null; }
        pages.pop();draw();
    }
    void draw(){
        if(isDestroyed() || isFinishing())return;
        scheduleSaver();
        editor.autosave(pages.peek());
        if(resumed)weather.update(layout);
        home.update(layout);
        Page p=pages.peek();
        if(p!=null) {
            p.entries.clear(); p.fill.fill(p);
            if(p.entries.isEmpty()) p.add("Назад",this::pop);
            if(p.restoreMarkFocus) {
                for(int i=0;i<p.entries.size();i++)
                    if(p.entries.get(i).name.equals("Отметить доступ")) { p.position=i;break; }
                p.restoreMarkFocus=false;
            }
            p.position=Math.min(p.position,p.entries.size()-1);
        }
        if(stage.getWidth()==0)return;
        stage.begin(p);
        if(p==null) renderer.render(layout,null);
        else panel(p);
        stage.end();
        if(p==null && resumed && hasWindowFocus() && !homeMetricLogged) {
            homeMetricLogged=true;
            OrbitMetrics.report(this,HOME_SHOWN,homeEntry);
        } else if(p!=null && homeMetricLogged) {
            homeMetricLogged=false;
            homeEntry=ENTRY_BACK;
        }
    }
    void panel(Page p) {
        Stage s=stage;
        if(p instanceof AppTileActions.Panel) { AppTileActions.render(this,s,renderer,(AppTileActions.Panel)p);return; }
        if(p.welcome!=null) { OrbitWelcome.render(this,s,p);return; }
        if(p.wallpaperSaver!=null) { p.wallpaperSaver.render(s);return; }
        Entry selected=p.entry();
        Film film=p.film!=null?p.film:selected.film;
        if(p.searchScreen!=null) { p.searchScreen.render(stage);return; }
        if(p.service != null || p.film != null && !p.preview) {
            CinemaRenderer.render(this,stage,p,film);
            return;
        }
        MenuRenderer.render(this,stage,renderer,p);
    }


}
