package tv.orbit.launcher;

import static android.graphics.drawable.GradientDrawable.Orientation.*;
import static tv.orbit.launcher.Stage.*;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import java.util.ArrayList;
import java.util.List;
import tv.orbit.launcher.MainActivity.Entry;
import tv.orbit.launcher.MainActivity.Page;
import tv.orbit.launcher.data.Program;
import tv.orbit.launcher.data.TvApp;
import tv.orbit.launcher.domain.Film;
import tv.orbit.launcher.domain.ServiceLink;

/** Menu owns one focus column. All examples use the draft and remain non-interactive. */
final class MenuRenderer {
    private static final int PAPER=0xffffffff, INK=0xff121315, MUTED=0xffbdc1c8;
    private static final int LEFT=43, WIDTH=342, RIGHT=LEFT+WIDTH, LIMIT=508;
    private static final int X=450, W=459;
    private static final int SETTINGS_INK=0xff15202d, SETTINGS_FOCUS=0xfff6f2e9;
    private static final int SETTINGS_LEFT=48, SETTINGS_WIDTH=328, SETTINGS_RIGHT=SETTINGS_LEFT+SETTINGS_WIDTH;
    private static final int SETTINGS_LIMIT=513;
    private static final int PREVIEW_X=404, PREVIEW_TOP=110, PREVIEW_WIDTH=508, CAPTION_TOP=414;
    private static final Paint MEASURE=new Paint(Paint.ANTI_ALIAS_FLAG);
    static { MEASURE.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL)); }
    private MenuRenderer() {}

    static void render(MainActivity a,Stage s,HomeRenderer renderer,Page p) {
        Entry current=p.entry();
        Layout view=p.preview?a.editor.preview():a.layout;
        boolean search=p.name.equals("Поиск");
        boolean timer=timerPage(p.name);
        boolean settings=p.preview||timer;
        if(settings) s.shade(0,0,960,540,BL_TR,0xff0a0e15,0xff111a28,0xff1a283a);
        else {
            s.box(0,0,960,540,0,search?Color.BLACK:0xff0a0b0e);
            if(!search) s.icon(new Symbol("glow",0),214,-211,949);
        }
        if(p.preview) {
            if(p.name.equals("Перемещение")||p.name.equals("Переместить кнопку")){
                renderer.render(view,p);
                int y=p.widgetRow.equals("top")?92: p.widgetRow.startsWith("slot")?475:74;
                String text=p.hint+"    ·    ОК — сохранить    ·    Назад — отменить";
                s.box(175,y,610,38,19,0xf6111620);
                s.label(text,189,y,582,38,fit(text,580,17,14),0xffffd09b,true,1,true);
                return;
            }
            draftPreview(a,s,renderer,p,view);
        }
        else if(timer) timer(a,s,p);
        else if(current.film!=null) film(s,current.film);
        else if(current.app!=null) app(s,current.app);
        else empty(s,p);

        String title=p.name;
        int titleLeft=settings?SETTINGS_LEFT:LEFT+6;
        int titleWidth=settings?SETTINGS_WIDTH:WIDTH-5;
        int titleTop=settings?32:44;
        float size=fit(title,titleWidth,settings?40:34,settings?27:25);
        int n=lines(title,titleWidth,size,3);
        int h=(int)Math.ceil(n*size*1.25f);
        s.label(title,titleLeft,titleTop,titleWidth,h,size,FG,true,n,false);
        int top=settings?Math.max(PREVIEW_TOP,titleTop+h+20):titleTop+h+26;
        if(!p.preview && search && p.hint.startsWith("По запросу")) {
            int count=lines(p.hint,WIDTH-12,16,2);
            s.label(p.hint,LEFT+6,top-12,WIDTH-12,count*21,16,SUB,false,count,false);
            top+=count*21;
        }
        list(s,p,top,view,settings);
    }

    private static boolean timerPage(String name) {
        switch(name) {
            case "Таймер": case "Свой интервал": case "Время вышло":
            case "Показ сигнала": case "Длительность окна": case "Звук сигнала": case "Показ таймера":
                return true;
            default:
                return false;
        }
    }

    private static void timer(MainActivity a,Stage s,Page p) {
        String selection=clean(p.entry().name);
        String seconds=TimerClock.popupSeconds(a)+" с";
        boolean sound=TimerClock.soundEnabled(a);
        boolean overlay=TimerClock.overlayEnabled(a);
        String soundStatus=sound?"Звук включён":"Звук выключен";
        String status="Окно "+seconds+"  ·  "+soundStatus;
        String delivery=overlay
            ?"Пока видно уведомление поверх приложения, пульт управляет им."
            :"Уведомление появится в Orbit. Если время выйдет в другом приложении, оно появится при возврате.";
        String value, caption, note;
        switch(p.name) {
            case "Длительность окна":
                value=selection.matches("[0-9]+ с")?selection:seconds;
                caption="Окно закроется через это время";
                note=value.equals(seconds)?"ОК или «Назад» закрывают окно раньше.":"Сейчас "+seconds+". ОК сохраняет выбранную длительность.";
                break;
            case "Звук сигнала":
                value=sound?"Включён":"Выключен";
                caption="Сейчас";
                note="Если звук включён, он прозвучит один раз. Окно появляется и в беззвучном режиме.";
                break;
            case "Показ таймера":
                value=overlay?"Поверх приложений":"Только в Orbit";
                caption="Текущий режим";
                note="Для показа поверх приложений требуется разрешение Android. Пока видно уведомление, пульт управляет им.";
                break;
            case "Показ сигнала":
                value="Сигнал таймера";
                caption=status;
                note=delivery;
                break;
            case "Свой интервал":
                int separator=p.hint.indexOf(" · ");
                value=separator<0?p.hint:p.hint.substring(0,separator);
                caption=status;
                note="Стрелки влево и вправо меняют время. Выберите «Запустить», чтобы начать отсчёт.";
                break;
            default:
                String badge=TimerClock.badge(a);
                boolean preset=selection.matches("[0-9]+ мин");
                value=preset?selection:badge.isEmpty()?"Таймер":badge;
                caption=status;
                note=preset?"ОК запускает таймер. Телевизор останется включён. "+delivery:delivery;
                if(!preset && p.hint.contains("задержать сигнал"))
                    note+=" Система может задержать сигнал.";
        }
        s.icon(new HomeRenderer.Mark("timer",0xffffce96),PREVIEW_X,128,45);
        s.text(value,PREVIEW_X,186,PREVIEW_WIDTH,77,fit(value,PREVIEW_WIDTH-5,54,32),FG,true);
        s.text(caption,PREVIEW_X,270,PREVIEW_WIDTH,37,fit(caption,PREVIEW_WIDTH-5,21,17),ON,true);
        s.label(note,PREVIEW_X,321,PREVIEW_WIDTH,133,19,SUB,false,5,false);
    }

    private static void draftPreview(MainActivity a,Stage s,HomeRenderer renderer,Page p,Layout layout){
        String name=clean(p.entry().name);
        CellAppearance.Kind cells=p.cellPreview;
        if(cells==null && p.name.equals("Оформление")) {
            if(name.startsWith(Personalize.APP_CELLS))cells=CellAppearance.Kind.APPS;
            else if(name.startsWith(Personalize.CHANNEL_CELLS))cells=CellAppearance.Kind.CHANNELS;
        }
        if(cells!=null) {
            sampleCells(s,renderer,p,layout,cells);
            return;
        }
        if(p.name.equals("Выберите позицию")||p.name.equals("Четыре позиции")){grid(s,a.home,layout,p.position);return;}
        if(p.entry().app!=null && p.widgetRow.isEmpty() && p.previewKey.isEmpty()){app(s,p.entry().app);return;}
        if(p.name.equals("Добавить кнопку")&&!p.widgetId.isEmpty()&&!layout.nav.contains(p.widgetId)) {
            layout=layout.copy();WidgetOrder.insert(layout,p.widgetId);
        }
        s.previewViewport(PREVIEW_X,PREVIEW_TOP,PREVIEW_WIDTH);
        s.box(0,0,960,540,0,BG);
        renderer.render(layout,p);
        s.viewport(false);

        if(p.kind==Page.Kind.SETTINGS_ROOT) {
            settingsOverview(s,name);
            return;
        }
        if(p.showsHomeLayout()) {
            boolean featured=false;
            for(Home.Row row:renderer.rows)if(row.key.equals("hero")){featured=true;break;}
            previewCaption(s,Layout.NAMES[layout.mode],layout.modeDescription(featured));
            return;
        }
        if(p.name.equals("Приватность")) {
            String hovered=s.hoveredTarget();
            if(hovered!=null)for(int i=0;i<p.entries.size();i++)if(hovered.equals(menuPointerKey(p.entries.get(i),i))) {
                name=clean(p.entries.get(i).name);
                break;
            }
            if(name.equals("Назад"))previewCaption(s,"Приватность","Вернитесь в настройки Orbit.");
            else previewCaption(s,"Видимость списка «Моё»",p.hint);
            return;
        }

        String title=previewTitle(p,name);
        String hint=p.hint;
        if(!p.widgetRow.isEmpty()) {
            if(p.name.equals("Добавить кнопку"))hint="ОК — добавить, Назад — отменить.";
            else if(p.name.equals("Верхнее меню"))hint="ОК — настроить выбранную кнопку.";
            else hint="Рамка показывает выбранную кнопку.";
        }
        if(p.previewKey.isEmpty() && p.name.equals("Оформление"))hint=appearanceHint(name,layout);
        if(p.name.equals("Пульт и запуск") && name.equals("Аэромышь"))
            hint="Наведите указатель на плитку и нажмите ОК. Стрелки работают как обычно.";
        if(!p.previewKey.isEmpty() && a.home.items(layout.here(),p.previewKey).isEmpty()
            && !p.previewKey.startsWith("slot") && !p.previewKey.equals("top"))hint="Пока нет доступных карточек. Пустой ряд скрыт с главной.";
        previewCaption(s,title,hint);
    }

    private static void settingsOverview(Stage s,String name){
        switch(name) {
            case Editor.HOME_SCREEN:previewCaption(s,"Вид и состав главной","Выберите ряды или сетку, настройте подборки и профили.");break;
            case "Пульт и запуск":previewCaption(s,"Управление с пульта","Настройте аэромышь, действия кнопок и стартовую плитку.");break;
            case "Приложения и входы":previewCaption(s,"Ярлыки на главной","Выберите, какие приложения и входы будут видны.");break;
            case "Оформление":previewCaption(s,"Фон и плитки","Настройте обои, фон ячеек, часы и погоду.");break;
            case "Приватность":previewCaption(s,"Что видно на главной","Выберите, показывать ли список «Моё».");break;
            case "О приложении":previewCaption(s,"Orbit TV","Информация о приложении и обратная связь.");break;
            default:break;
        }
    }

    private static void sampleCells(Stage s,HomeRenderer renderer,Page page,Layout current,CellAppearance.Kind cells) {
        boolean apps=cells==CellAppearance.Kind.APPS;
        Layout layout=current;
        if(page.cellLevels!=null && s.hoveredTarget()!=null) {
            for(int i=0;i<page.cellLevels.length;i++)if(s.hoveredTarget().equals(menuPointerKey(page.entries.get(i),i))) {
                layout=current.copy();
                if(apps)layout.appTransparency=page.cellLevels[i];else layout.channelTransparency=page.cellLevels[i];
                break;
            }
        }
        s.previewViewport(PREVIEW_X,PREVIEW_TOP,PREVIEW_WIDTH);
        if(apps)renderer.sampleAppCells(layout,page);
        else sampleChannelCards(s,layout.channelTransparency);
        s.viewport(false);
        if(apps)previewCaption(s,"На главном экране","0% — сплошной фон. 100% — прозрачный.");
        else previewCaption(s,"На карточках телеканалов","Настройте прозрачность подложки под текстом.");
    }

    private static void sampleChannelCards(Stage s,int transparency) {
        int light=CellAppearance.CHANNEL_TEXT, note=CellAppearance.CHANNEL_NOTE, focus=CellAppearance.CHANNEL_ACCENT;
        s.shade(0,0,960,540,TL_BR,CellAppearance.CHANNEL_TOP,CellAppearance.CHANNEL_CENTER,CellAppearance.CHANNEL_BOTTOM);
        s.text("Телеканалы",49,32,590,51,40,light,true);
        List<LiveChannels.Channel> channels=LiveChannels.ALL;
        int shown=Math.min(3,channels.size());
        if(shown==0) {
            s.text("Сейчас нет доступных телеканалов",66,118,828,72,25,light,true);
            return;
        }
        float width=(862-(shown-1)*15)/((float)shown);
        for(int i=0;i<shown;i++) {
            LiveChannels.Channel channel=channels.get(i);
            float x=49+i*(width+15), y=118;
            s.box(x,y,width,270,14,CellAppearance.fill(CellAppearance.CHANNEL,transparency));
            if(!s.art("wallpaper/"+LiveTvDirectory.artwork(channel)+".jpg",x,y,width,270,14)) {
                s.art("wallpaper/"+LiveTvDirectory.fallbackArtwork(channel)+".jpg",x,y,width,270,14);
            }
            s.roundedShade(x,y,width,270,14,TOP_BOTTOM,LiveTvDirectory.posterShade(transparency));
            s.text(channel.title,x+17,y+200,width-34,33,24,light,true);
            s.text(channel.category,x+17,y+230,width-34,25,16,note,false);
            if(channel.website!=null) {
                s.shape(x+width-148,y+14,134,30,7,0xf0121c28,0x80596c7b,1);
                s.text("Сайт вещателя ↗",x+width-140,y+14,118,30,13,light,true);
            }
            s.shape(x,y,width,270,14,Color.TRANSPARENT,i==0?focus:0xff364656,i==0?3:1);
        }
        s.text("1 из "+channels.size(),49,480,215,34,17,light,true);
        s.text("Тематические иллюстрации",690,480,221,34,15,note,false);
    }

    private static String previewTitle(Page page,String name){
        if(!page.previewKey.isEmpty()||!page.widgetRow.isEmpty())return name;
        if(page.name.endsWith("?"))return page.name;
        switch(page.name) {
            case "Оформление":
                if(name.equals("Обои и движение"))return "Фон главного экрана";
                if(name.equals("Плитки и подписи"))return "Ярлыки приложений";
                if(name.equals("Верхнее меню"))return "Кнопки навигации";
                if(name.equals("Часы и погода"))return "Часы и погода на главной";
                break;
            case "Обои и движение":
                return name.startsWith("Обои   ·   ")?name.substring("Обои   ·   ".length()):name.replace("   ·   "," · ");
            case "Профили экрана":return "Сохранённая раскладка";
            case "Пульт и запуск":return "Управление с пульта";
        }
        return name;
    }

    private static String appearanceHint(String name,Layout layout){
        switch(name) {
            case "Обои и движение":return "Выберите фон, настройте движение и запуск заставки.";
            case "Плитки и подписи":return "Задайте размер, форму и подписи ярлыков.";
            case "Верхнее меню":return "Измените порядок кнопок и названия разделов.";
            case "Часы":return layout.clock?"Время показано в верхнем меню.":"Время скрыто в верхнем меню.";
            case "Дата":return layout.date?"Дата показана рядом со временем.":"Дата скрыта в верхнем меню.";
            case "Погода":return layout.weatherEnabled?"Измените город или скройте виджет.":"Включите виджет и выберите город.";
            case "Крупный текст":return layout.largeText?"Названия и подписи увеличены.":"Названия и подписи обычного размера.";
            case "Кино на главной":return layout.content?"Фильмы и подборки видны на главной.":"На главной видны приложения и входы.";
            default:return "Сохраните изменения оформления.";
        }
    }

    private static void previewCaption(Stage s,String title,String hint){
        float size=fit(title,PREVIEW_WIDTH-6,30,22);
        int count=lines(title,PREVIEW_WIDTH,size,2);
        int height=(int)Math.ceil(count*size*1.18f);
        s.label(title,PREVIEW_X,CAPTION_TOP,PREVIEW_WIDTH,height,size,FG,true,count,false);
        int top=CAPTION_TOP+height+6;
        int available=SETTINGS_LIMIT-top;
        int lineHeight=count==1?22:20;
        if(!hint.isEmpty() && available>=lineHeight)
            s.label(hint,PREVIEW_X,top,PREVIEW_WIDTH,available,count==1?18:17,SUB,false,available/lineHeight,false);
    }

    private static void illustration(Stage s,String symbol,String title,String description){
        s.icon(new Symbol(symbol,0xffd5dae0),X+166,119,126);
        s.label(title,X,268,W,48,fit(title,W-5,28,21),FG,true,1,true);
        s.label(description,X+18,329,W-36,108,17.5f,MUTED,false,4,true);
    }
    private static void clock(Stage s,Layout layout){
        String time=android.text.format.DateFormat.format("HH:mm",System.currentTimeMillis()).toString();
        s.icon(new Symbol("settings",MUTED),X+18,187,47);
        s.text("Настройки",X+80,175,207,69,26,FG,true);
        if(layout.clock) s.text(time,X+W-147,169,152,80,48,PAPER,true);
        s.box(X+19,271,W-38,1,0,0x33ffffff);
        s.label(layout.clock?"Время телевизора видно в верхней строке.":"Верхняя строка без часов.",
            X+18,300,W-36,66,19,MUTED,false,2,false);
    }
    private static void typography(Stage s,Home home,Layout layout){
        if(home.films.isEmpty()){pins(s,home,layout);return;}
        Film f=home.films.get(0);
        float size=layout.largeText?24:18;
        s.text(f.title,X,151,W,67,layout.largeText?43:33,FG,true);
        s.label(f.description,X,230,W-15,167,size,0xffd8dadf,false,5,false);
    }

    private static void arrangement(Stage s,Home home,Layout layout){
        if(layout.mode==1){grid(s,home,layout,-1);return;}
        List<Home.Row> rows=home.build(layout);
        Home.Row row=rows.get(1);
        if(row.key.equals("apps")||home.films.isEmpty()){
            if(rows.size()>2)shelves(s,home,layout,"");
            else pins(s,home,layout);
            return;
        }
        Film f=home.film(row.ids.get(0));
        if(f==null){shelves(s,home,layout,"");return;}
        boolean cinema=layout.mode==2;
        int top=cinema?57:78, height=cinema?238:192;
        s.art(f.backdrop,X,top,W,height,12);
        s.shade(X+1,top+height/3,W-2,height*2/3-2,TOP_BOTTOM,0x00080a0c,0x54080a0c,0xe7080a0c);
        float size=fit(f.title,W-45,cinema?33:27,20);
        int n=lines(f.title,W-45,size,2);
        s.label(f.title,X+19,top+height-16-n*size*1.26f,W-45,n*size*1.26f,size,FG,true,n,false);
        if(cinema && rows.size()>2)row=rows.get(2);
        shelf(s,home,row,top+height+23);
    }

    private static void shelves(Stage s,Home home,Layout layout,String key){
        List<Home.Row> rows=new ArrayList<>();
        for(Home.Row r:home.build(layout))
            if(!r.key.equals("top")&&!r.key.equals("hero")&&!r.key.equals("footer")) rows.add(r);
        int i=0;
        for(int k=0;k<rows.size();k++)if(rows.get(k).key.equals(key))i=k;
        if(rows.isEmpty()){
            illustration(s,"rows","Пока нет рядов","Добавьте приложения или выберите один из доступных каталогов.");return;
        }
        if(rows.size()==1){shelf(s,home,rows.get(0),179);return;}
        i=Math.max(0,i-1);
        shelf(s,home,rows.get(i),97);
        shelf(s,home,rows.get(i+1),289);
    }
    private static void offerRow(Stage s,Home home,Layout layout,String key){
        List<String> ids=home.items(layout.here(),key);
        if(ids.isEmpty()){
            illustration(s,"rows","В ряду пока пусто","Проверьте выбранные источники и тип контента. Пустой ряд на главной не появится.");
            return;
        }
        shelf(s,home,new Home.Row(key,home.title(key),ids),155);
        String status=!layout.content?"Кино скрыто во всех видах.":layout.here().rows.contains(key)?
            "Ряд добавлен на главную.":"Ряд скрыт на главной.";
        s.label(status,X,342,W,66,17,MUTED,false,2,false);
    }
    private static void shelf(Stage s,Home home,Home.Row row,int top){
        s.text(row.name,X,top,W,33,fit(row.name,W-7,20,16),FG,true);
        if(row.key.equals("apps")){icons(s,home,row.ids,top+47);return;}
        for(int i=0;i<Math.min(3,row.ids.size());i++){
            int x=X+i*157;
            String id=row.ids.get(i);
            Film film=home.film(id);
            Program program=home.program(id);
            s.box(x,top+44,145,82,8,TILE);
            if(film!=null||program!=null)s.art(film!=null?film.poster:program.artUri,x,top+44,145,82,8);
            float size=fit(home.title(id),142,15,13.5f);
            int n=lines(home.title(id),144,size,3);
            s.label(home.title(id),x,top+133,145,n*19,size,SUB,false,n,false);
        }
    }
    private static void icons(Stage s,Home home,List<String> ids,int top) {
        int count=0,x=X;
        for(String id:ids){
            TvApp app=home.app(id);
            if(app==null)continue;
            if(app.icon!=null)s.icon(app.icon,x,top,54);
            else s.icon(new Symbol(app.input?"tv":"apps",FG),x,top,54);
            x+=67;
            if(++count==7)break;
        }
        if(count==0)s.text("Нет закреплённых ярлыков",X,top,W,54,19,MUTED,false);
    }
    private static void pins(Stage s,Home home,Layout layout){
        s.text("Закреплённые приложения",X,164,W,47,26,FG,true);
        icons(s,home,home.pins(layout.here()),231);
        s.label("Остальные ярлыки доступны в разделе «Все приложения».",X,317,W,78,18,MUTED,false,3,false);
    }
    private static void grid(Stage s,Home home,Layout layout,int selected){
        for(int i=0;i<4;i++){
            int x=X+i%2*237,y=98+i/2*181;
            String id=home.slot(layout,i);
            Film film=home.film(id);
            TvApp app=home.app(id);
            Program program=home.program(id);
            s.box(x,y,222,116,11,0xff282d35);
            if(film!=null||program!=null)s.art(film!=null?film.backdrop:program.artUri,x,y,222,116,11);
            else if(app!=null&&app.icon!=null)s.icon(app.icon,x+78,y+25,66);
            else s.icon(new Symbol(app==null?"apps":"tv",MUTED),x+78,y+25,66);
            if(selected>=0 && selected<4 && i!=selected)s.box(x,y,222,116,11,0x990c0e12);
            String title=home.title(id);
            int n=lines(title,220,16,3);
            s.label(title,x,y+123,222,n*20,16,selected==i?FG:MUTED,selected==i,n,false);
        }
    }
    private static void film(Stage s,Film f) {
        s.art(f.backdrop,293,0,667,376,0);
        // Keep the keyboard side completely black on search result pages.
        s.shade(0,0,960,540,LEFT_RIGHT,0xff000000,0xff000000,0xff000000,0xe6000000,0x64000000,0x00000000,0x00000000,0x00000000);
        s.shade(0,95,960,445,TOP_BOTTOM,0x00000000,0x99000000,0xff000000,0xff000000);
        float size=fit(f.title,W-6,36,26);
        int n=lines(f.title,W,size,2);
        s.label(f.title,X,n>1?231:267,W,n*size*1.3f,size,FG,true,n,false);
        s.text(f.metadata,X,328,W,33,fit(f.metadata,W-5,16,13),SUB,true);
        s.label(f.description,X,380,W,125,18,FG,false,5,false);
    }
    private static void app(Stage s,TvApp app) {
        if(app.icon!=null) s.icon(app.icon,X+159,124,141);
        else s.icon(new Symbol(app.input?"tv":"apps",FG),X+159,124,141);
        float size=fit(app.label,W-8,30,20);
        int n=lines(app.label,W,size,3);
        s.label(app.label,X,285,W,n*39,size,FG,true,n,true);
        String description=app.input?"Вход телевизора":app.leanback?"Приложение для телевизора":"Для этого приложения может понадобиться мышь.";
        s.label(description,X,299+n*39,W,70,17,MUTED,false,3,true);
    }
    private static void empty(Stage s,Page p){
        if(p.name.equals("Моё")&&p.entries.size()==1)
            illustration(s,"bookmark","Пока нет сохранённых фильмов","Откройте фильм и выберите «Сохранить в Моё».");
        else if(p.name.equals("Поиск")&&p.hint.equals("Ничего не найдено"))
            illustration(s,"search","Ничего не найдено","Попробуйте другое название или жанр.");
        else if(p.entry().name.equals("Настроить экран"))
            illustration(s,"apps","Любимые приложения","Закрепите самые нужные ярлыки на главной.");
        else if(p.entry().name.equals("Новый поиск"))
            illustration(s,"search","Новый поиск","Найдите другой фильм или приложение.");
        else s.icon(new Symbol("back",MUTED),X+166,190,126);
    }

    private static String symbol(String name){
        if(name.equals("Настроить экран"))return "layout";
        if(name.equals("Четыре позиции")||name.contains("приложения")||name.startsWith("Приложения"))return "apps";
        if(name.startsWith("Оформление")||name.equals("Источники"))return "settings";
        if(name.startsWith("Пульт"))return "remote";
        if(name.equals("Часы"))return "clock";
        if(name.contains("текст"))return "text";
        if(name.contains("Моё")||name.startsWith("Сохранить"))return "bookmark";
        if(name.startsWith("Приватность"))return "lock";
        if(name.equals("Готово"))return "done";
        if(name.equals("Отмена")||name.startsWith("Выйти"))return "close";
        if(name.startsWith("Назад"))return "back";
        if(name.startsWith("Вернуть")||name.startsWith("Восстановить")||name.startsWith("Отменить"))return "reset";
        if(name.startsWith("Переместить"))return "move";
        if(name.startsWith("Закрепить")||name.startsWith("Сделать стартовым"))return "pin";
        if(name.startsWith("Кино")||name.startsWith("Фильмы")||name.equals("Сериалы"))return "play";
        if(name.startsWith("Продолжить"))return "edit";
        if(name.startsWith("Новый поиск"))return "search";
        return "rows";
    }

    private static String settingsSymbol(String name){
        switch(name) {
            case Editor.HOME_SCREEN:return "home";
            case "Ряды":case "Ряды и источники":return "rows";
            case "Четыре позиции":case "Сетка 2 × 2":return "apps";
            case "Кино":case "Кино на главной":return "play";
            case "Оформление":return "brush";
            case "Приложения и входы":return "input";
            case "Профили экрана":return "profiles";
            case "Приватность":return "lock";
            case "О приложении":return "info";
            case "Обои и движение":case "Обои":case "Выбрать фотографию":case "Своя фотография":return "landscape";
            case "Движение":return "motion";
            case "Затемнение главной":return "brightness";
            case "Плитки и подписи":return "apps";
            case "Верхнее меню":return "menu";
            case "Погода":return "weather";
            case "Аэромышь":return "remote";
            case "Найти город":return "search";
            case "Дата":return "calendar";
            case "Автозапуск":case "Длительность окна":case "Свой интервал":case "Интервал":return "clock";
            case "Запустить заставку":return "play";
            case "Показ сигнала":case "Показ таймера":case "Показ":return "tv";
            case "Звук сигнала":case "Проверить сигнал":return "sound";
        }
        String fallback=symbol(name);
        return fallback.equals("rows")?null:fallback;
    }

    /** Original line icons. Each is drawn in a 24-unit square at the target display density. */
    private static final class Symbol extends Drawable {
        final String key;
        final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
        Symbol(String key,int color){
            this.key=key;
            pen.setStrokeCap(Paint.Cap.ROUND);
            pen.setStrokeJoin(Paint.Join.ROUND);
            pen.setStyle(Paint.Style.STROKE);
            pen.setColor(color);
            pen.setStrokeWidth(1.65f);
            if(key.equals("glow")){
                pen.setStyle(Paint.Style.FILL);
                pen.setColor(Color.WHITE);
                pen.setShader(new RadialGradient(12,12,12,new int[]{0xff303641,0xff202530,0x001d2330},
                    new float[]{0f,.45f,1f},Shader.TileMode.CLAMP));
            }
        }
        @Override public int getIntrinsicWidth(){return 24;}
        @Override public int getIntrinsicHeight(){return 24;}
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
        @Override public void setAlpha(int a){pen.setAlpha(a);}
        @Override public void setColorFilter(ColorFilter f){pen.setColorFilter(f);}
        void rect(Canvas c,float l,float t,float r,float b,float radius){c.drawRoundRect(l,t,r,b,radius,radius,pen);}
        void stroke(Canvas c,float... coords){
            Path path=new Path();
            path.moveTo(coords[0],coords[1]);
            for(int i=2;i<coords.length;i+=2)path.lineTo(coords[i],coords[i+1]);
            c.drawPath(path,pen);
        }
        @Override public void draw(Canvas c){
            Rect r=getBounds();
            c.save();c.translate(r.left,r.top);c.scale(r.width()/24f,r.height()/24f);
            if(r.width()>85&&!key.equals("glow"))pen.setStrokeWidth(1.08f);
            switch(key){
                case "glow":c.drawCircle(12,12,12,pen);break;
                case "apps":
                    for(int i=0;i<4;i++){int x=3+(i%2)*10,y=3+(i/2)*10;rect(c,x,y,x+7,y+7,1.8f);}break;
                case "layout":
                    rect(c,2,4,22,20,2.4f);stroke(c,2,10,22,10);stroke(c,9,10,9,20);break;
                case "tv":
                    rect(c,2,4,22,17,2.4f);stroke(c,8,21,16,21);break;
                case "settings":
                    stroke(c,3,7,6,7);stroke(c,12,7,21,7);c.drawCircle(9,7,2.8f,pen);
                    stroke(c,3,17,12,17);stroke(c,18,17,21,17);c.drawCircle(15,17,2.8f,pen);break;
                case "home":
                    stroke(c,3,10,12,3,21,10,21,21,15,21,15,15,9,15,9,21,3,21,3,10);break;
                case "info":
                    c.drawCircle(12,12,9.3f,pen);stroke(c,12,7.2f,12,7.5f);stroke(c,12,11,12,17);break;
                case "input":
                    rect(c,6,4,22,20,2.7f);stroke(c,2,12,16,12,12,8);stroke(c,16,12,12,16);break;
                case "brush":
                    stroke(c,9,15,17,5,20,3,21,4,19,7,12,16,9,15);
                    c.drawArc(3,14,12,22,180,210,false,pen);stroke(c,4,19,2,21,6,21);break;
                case "profiles":
                    rect(c,2,5,19,17,2.2f);stroke(c,6,21,21,21,22,19,22,9);
                    c.drawCircle(8,10,1.8f,pen);stroke(c,12,10,16,10,16,13,12,13);break;
                case "landscape":
                    rect(c,2,4,22,20,2.2f);stroke(c,2,17,8,11,12,15,16,12,22,18);
                    c.drawCircle(17,8,1.35f,pen);break;
                case "motion":
                    stroke(c,4,8,16,8,12,4);stroke(c,16,8,12,12);
                    stroke(c,20,16,8,16,12,12);stroke(c,8,16,12,20);break;
                case "brightness":
                    c.drawCircle(12,12,4.4f,pen);
                    stroke(c,12,2,12,4);stroke(c,12,20,12,22);stroke(c,2,12,4,12);stroke(c,20,12,22,12);
                    stroke(c,5,5,6.6f,6.6f);stroke(c,17.4f,17.4f,19,19);
                    stroke(c,19,5,17.4f,6.6f);stroke(c,6.6f,17.4f,5,19);break;
                case "menu":
                    rect(c,2,5,22,19,2.5f);stroke(c,2,12,22,12);stroke(c,6,8.5f,9,8.5f);stroke(c,13,8.5f,17,8.5f);break;
                case "calendar":
                    rect(c,3,5,21,21,2.2f);stroke(c,3,10,21,10);
                    stroke(c,8,3,8,7);stroke(c,16,3,16,7);stroke(c,8,15,12,15);break;
                case "sound":
                    stroke(c,3,10,7,10,12,6,12,18,7,14,3,14,3,10);
                    c.drawArc(9,7,19,17,-53,106,false,pen);c.drawArc(6,4,22,20,-52,104,false,pen);break;
                case "chevron":stroke(c,9,5,16,12,9,19);break;
                case "clock":
                    c.drawCircle(12,12,9,pen);stroke(c,12,6,12,12,16,14);break;
                case "remote":
                    rect(c,6.6f,2,17.4f,22,4);c.drawCircle(12,8,2.75f,pen);
                    stroke(c,10,14,14,14);stroke(c,10,17,10.2f,17);stroke(c,14,17,14.2f,17);break;
                case "text":
                    stroke(c,2,6,14,6);stroke(c,8,6,8,19);stroke(c,13,10,22,10);stroke(c,17.5f,10,17.5f,19);break;
                case "bookmark":
                    stroke(c,5,21,5,4,6,3,18,3,19,4,19,21,12,16,5,21);break;
                case "lock":
                    rect(c,4.5f,10,19.5f,21,2.5f);c.drawArc(7.5f,2.5f,16.5f,12,180,180,false,pen);
                    stroke(c,7.5f,7,7.5f,10);stroke(c,16.5f,7,16.5f,10);stroke(c,12,14,12,16);break;
                case "done":stroke(c,4,12,10,18,20,6);break;
                case "close":stroke(c,5,5,19,19);stroke(c,19,5,5,19);break;
                case "back":stroke(c,10,5,3,12,10,19);stroke(c,3,12,21,12);break;
                case "reset":c.drawArc(3,3,21,21,-155,295,false,pen);stroke(c,3,3,3,9,9,9);break;
                case "move":stroke(c,7,8,12,3,17,8);stroke(c,7,16,12,21,17,16);stroke(c,12,3,12,21);break;
                case "pin":stroke(c,6,3,18,3,16,6,16,10,20,15,4,15,8,10,8,6,6,3);stroke(c,12,15,12,21);break;
                case "play":stroke(c,6,3,21,12,6,21,6,3);break;
                case "edit":stroke(c,3,21,5,15,17,3,21,7,9,19,3,21);stroke(c,14,6,18,10);break;
                case "search":c.drawCircle(10,10,7,pen);stroke(c,15,15,21,21);break;
                default:rect(c,2,4,22,10,1.5f);rect(c,2,14,22,20,1.5f);
            }
            c.restore();
        }
    }

    /** The editor supplies state markers for accessibly named controls. Strip only that prefix. */
    private static String clean(String raw){
        return raw.startsWith("✓   ")||raw.startsWith("＋   ")?raw.substring(4):raw;
    }
    private static float fit(String text,float width,float desired,float min) {
        MEASURE.setTextSize(desired);
        float measured=MEASURE.measureText(text);
        return measured>width?Math.max(min,desired*width/measured):desired;
    }
    private static int lines(String text,float width,float size,int max){
        MEASURE.setTextSize(size);
        int offset=0;
        for(int count=1;count<max;count++){
            int length=MEASURE.breakText(text,offset,text.length(),true,width-4,null);
            if(offset+length>=text.length())return count;
            int space=text.lastIndexOf(' ',offset+length);
            offset=space>offset?space+1:offset+Math.max(length,1);
            if(offset>=text.length())return count;
        }
        return max;
    }

    private static final int NONE=0, SWITCH=1, CHECK=2, RADIO=3, NEXT=4;
    private static final class Item {
        final String text,detail;
        final boolean on,icon;
        final String glyph;
        final int kind,lines,detailLines,height,pad;
        final float size,detailSize,width;
        Item(Page p,Entry e,Layout layout,boolean settings,int rowWidth) {
            String name=clean(e.name);
            boolean marked=!name.equals(e.name);
            boolean first=name.equals("Начинать с первой плитки")&&p.name.equals("Пульт и запуск");
            boolean visibility=name.equals("Скрыть на главной")||name.equals("Добавить на главную");
            on=first?!layout.restore&&layout.here().start.isEmpty():visibility?name.startsWith("Скрыть"):e.name.startsWith("✓");
            if(visibility || marked && (p.name.equals("Оформление")||p.name.equals("Приватность")||
                    name.equals("Кино на главной")||name.equals("Часы")||name.equals("Дата")||name.equals("Крупный текст")||
                    name.equals("Запоминать фокус")||name.equals("Показывать на главной")||name.equals("Аэромышь")))kind=SWITCH;
            else if(first || marked && (p.kind==Page.Kind.HOME_LAYOUT||p.cellPreview!=null||
                    p.previewKey.isEmpty()&&(p.name.equals("Обои")||p.name.equals("Пульт и запуск"))))kind=RADIO;
            else if(marked)kind=CHECK;
            else if(e.film!=null || name.equals("Источники")||name.equals("Погода")||
                p.name.equals("Оформление")||p.name.equals(Editor.HOME_SCREEN)&&!name.equals("Назад")||
                name.startsWith("Город   ·   ")||name.equals("Найти город")||
                name.equals("Настроить экран") || name.equals("Настроить ряд")||
                p.kind==Page.Kind.SETTINGS_ROOT && !name.equals("Назад")||
                p.name.equals("Четыре позиции")&&!name.equals("Готово"))kind=NEXT;
            else kind=NONE;
            String label=visibility?"Показывать на главной":name.replace("   ·   Каталог","").replace("   ·   ","  ·  ");
            int divider=settings?label.indexOf(" · "):-1;
            text=divider<0?label:label.substring(0,divider).trim();
            detail=divider<0?"":label.substring(divider+3).trim();
            icon=e.app!=null&&e.app.icon!=null;
            glyph=icon||e.film!=null?null:settings?settingsSymbol(text):symbol(text);
            pad=icon||glyph!=null?56:20;
            width=rowWidth-pad-(kind==NONE?14:52);
            float desired=settings?(layout.largeText?23:21):(layout.largeText?21:18);
            size=fit(text,width-3,desired,settings?17:(layout.largeText?17:15.5f));
            lines=lines(text,width,size,3);
            detailSize=layout.largeText?17:15.5f;
            detailLines=detail.isEmpty()?0:lines(detail,width,detailSize,2);
            height=Math.max(settings?52:layout.largeText?52:47,
                Math.round(size*1.25f*lines+detailSize*1.22f*detailLines+(detailLines>0?16:14)));
        }
    }
    private static void list(Stage s,Page p,int y,Layout layout,boolean settings){
        int n=p.entries.size(),focus=p.position;
        int left=settings?SETTINGS_LEFT:LEFT,width=settings?SETTINGS_WIDTH:WIDTH;
        int limit=settings?SETTINGS_LIMIT:LIMIT;
        // Reserve room for the selected item first, then as many neighbours as fit.
        Item[] items=new Item[n];
        int first=focus,last=focus;
        items[focus]=new Item(p,p.entry(),layout,settings,width);
        int free=limit-y-items[focus].height;
        int gap=settings?4:5;
        for(int round=0;free>38 && (first>0||last<n-1);round++) {
            boolean before=first>0 && (last==n-1||round%2==0);
            int i=before?first-1:last+1;
            items[i]=new Item(p,p.entries.get(i),layout,settings,width);
            if(items[i].height+gap>free) {
                if(!settings)break;
                int alternate=before?last+1:first-1;
                if(alternate<0||alternate>=n)break;
                i=alternate;
                before=!before;
                items[i]=new Item(p,p.entries.get(i),layout,true,width);
                if(items[i].height+gap>free)break;
            }
            if(before)first--;else last++;
            free-=items[i].height+gap;
        }
        if(first>0||last<n-1){
            float height=limit-y-free;
            int guide=settings?SETTINGS_RIGHT+9:RIGHT+12;
            s.box(guide,y,2,height,1,0x24ffffff);
            s.box(guide,y+height*first/n,2,height*(last-first+1)/n,1,0x88ffffff);
        }
        for(int i=first;i<=last;i++){
            Item item=items[i];
            drawItem(s,p,i,item,left,width,y,i==focus,settings);
            y+=item.height+gap;
        }
    }
    private static String menuPointerKey(Entry entry,int index) { return "menu:"+index+":"+entry.name; }
    private static void drawItem(Stage s,Page page,int index,Item row,int left,int width,int y,boolean selected,boolean settings) {
        Entry e=page.entries.get(index);
        String key=menuPointerKey(e,index);
        boolean focused=s.actionFocused(key,selected);
        int h=row.height;
        int right=left+width;
        float mid=y+h/2f;
        boolean apply=row.text.equals("Готово");
        int ink=settings?SETTINGS_INK:INK;
        int color=focused?ink:0xffe6e8ed;
        int minor=focused?0xff455261:MUTED;
        if(focused) s.box(left,y,width,h,settings?11:Math.min(h/2f,24f),settings?SETTINGS_FOCUS:PAPER);
        if(row.icon)s.icon(e.app.icon,left+16,mid-14,28);
        else if(row.glyph!=null) {
            int glyphColor=focused?ink:0xffd5dee9;
            Drawable glyph=row.glyph.equals("weather")
                ?new WeatherMark(WeatherReading.Type.PARTLY,glyphColor):new Symbol(row.glyph,glyphColor);
            s.icon(glyph,left+18,settings?mid-12:mid-11,settings?24:22);
        }
        float lineH=row.size*1.22f*row.lines;
        float detailHeight=row.detailSize*1.22f*row.detailLines;
        float textTop=mid-(lineH+detailHeight)/2-(row.detailLines>0?2:0);
        s.label(row.text,left+row.pad,textTop,row.width,lineH+1,row.size,color,focused||apply,row.lines,false);
        if(row.detailLines>0)
            s.label(row.detail,left+row.pad,textTop+lineH+2,row.width,detailHeight+1,row.detailSize,minor,false,row.detailLines,false);
        int active=focused?0xff22262c:0xffccd6e2;
        switch(row.kind){
            case SWITCH:
                s.shape(right-49,mid-10,35,20,10,row.on?active:focused?0xff8995a2:0xff4c5664,0x336b7889,1);
                s.box(right-(row.on?32:47),mid-8,16,16,8,row.on&&!focused?ink:FG);
                break;
            case RADIO:
                if(settings) {
                    if(row.on)s.icon(new Symbol("done",focused?ink:ON),right-37,mid-12,24);
                } else {
                    s.shape(right-36,mid-10,20,20,10,0,row.on?active:minor,1.5f);
                    if(row.on)s.box(right-31,mid-5,10,10,5,active);
                }
                break;
            case CHECK:
                s.shape(right-36,mid-10,20,20,6,row.on?active:0,row.on?active:minor,1.4f);
                if(row.on)s.label("✓",right-36,mid-10,20,20,15,focused?FG:ink,true,1,true);
                break;
            case NEXT:
                if(settings)s.icon(new Symbol("chevron",minor),right-34,mid-11,22);
                else s.label("›",right-36,mid-15,22,28,25,minor,false,1,true);
                break;
        }
        String state=row.kind==SWITCH?(row.on?", включено":", выключено"):
            row.kind==CHECK||row.kind==RADIO?(row.on?", выбрано":", не выбрано"):"";
        String label=row.detail.isEmpty()?row.text:row.text+", "+row.detail;
        s.action(key,label+state,left,y,width,h,selected,()->page.select(index),e.run,e.hold);
    }
}

