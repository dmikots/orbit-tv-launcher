package tv.orbit.launcher;

import static android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT;
import static tv.orbit.launcher.Stage.FG;
import static tv.orbit.launcher.Stage.SUB;
import static tv.orbit.launcher.OrbitMetrics.Event.*;
import static tv.orbit.launcher.OrbitMetrics.Value.*;

import android.content.Intent;
import android.os.Build;
import tv.orbit.launcher.OrbitGuide.Step;
import tv.orbit.launcher.MainActivity.Page;

final class OrbitWelcome {
    enum Screen { GUIDE, ABOUT, IDEA }

    private static final String SEEN = "welcome.seen";
    private static final String PROGRESS = "welcome.step";
    private static final String HOME_CHOOSER = "welcome.homeChooser";
    private static final String HOME_CHOOSER_REPLAY = "welcome.homeChooserReplay";
    private static final String IDEA = "Предложить идею";
    private static final int LEFT = 64;
    private static final int GUIDE_TEXT_WIDTH = 392;
    private static final int GUIDE_BUTTON_Y = 375, GUIDE_BUTTON_STEP = 60;

    private OrbitWelcome() {}

    static void firstVisit(MainActivity host) {
        boolean returning=host.prefs.getBoolean(HOME_CHOOSER,false);
        Page active=host.pages.peek();
        if(returning && active instanceof GuidePage && ((GuidePage)active).step==Step.HOME) {
            finishHomeChooser(host,(GuidePage)active);
            host.draw();
            return;
        }
        if(active!=null || !returning && !OrbitGuide.shouldOpenAutomatically(host.prefs.getBoolean(SEEN,false),true))return;

        String stored=host.prefs.getString(PROGRESS,null);
        Step target=OrbitGuide.resumeStep(stored,returning);
        boolean replay=returning && host.prefs.getBoolean(HOME_CHOOSER_REPLAY,false);
        for(Step step:Step.values()) {
            GuidePage page=new GuidePage(host,step,replay);
            host.pages.push(page);
            if(step==target) {
                if(returning)finishHomeChooser(host,page);
                break;
            }
        }
        rememberStep(host,target,replay);
        host.draw();
        if(stored==null && !returning)OrbitMetrics.report(host,WELCOME_SHOWN);
    }

    static void about(MainActivity host) {
        Page page=new Page("О приложении","",p->{
            p.add("Вернуться в настройки",host::pop);
            p.add("Повторить знакомство",()->guide(host,Step.WELCOME,true));
        });
        page.welcome=Screen.ABOUT;
        page.qr=OrbitSupport.ideaTarget();
        host.push(page);
        OrbitMetrics.report(host,ABOUT_OPENED);
    }

    private static final class GuidePage extends Page {
        final Step step;
        final boolean replay;
        boolean chooserFailed;

        GuidePage(MainActivity host,Step step,boolean replay) {
            super(step.title,"",p->fillGuide(host,(GuidePage)p));
            this.step=step;
            this.replay=replay;
            welcome=Screen.GUIDE;
            cancel=()->back(host,this);
        }
    }

    private static void guide(MainActivity host,Step step,boolean replay) {
        rememberStep(host,step,replay);
        host.push(new GuidePage(host,step,replay));
    }

    private static void rememberStep(MainActivity host,Step step,boolean replay) {
        if(!replay)host.prefs.edit().putString(PROGRESS,step.name()).apply();
    }

    private static void back(MainActivity host,GuidePage page) {
        if(page.step==Step.WELCOME) {
            leaveGuide(host,false);
            return;
        }
        host.pages.pop();
        if(host.pages.peek() instanceof GuidePage)rememberStep(host,((GuidePage)host.pages.peek()).step,page.replay);
        host.draw();
    }

    private static void leaveGuide(MainActivity host,boolean openHome) {
        Page page=host.pages.peek();
        if(page instanceof GuidePage && !((GuidePage)page).replay)
            host.prefs.edit().putBoolean(SEEN,true).remove(PROGRESS).apply();
        resetHomeChooser(host);
        while(host.pages.peek() instanceof GuidePage)host.pages.pop();
        if(openHome && !host.pages.isEmpty())host.editor.exit();
        else host.draw();
    }

    private static void fillGuide(MainActivity host,GuidePage page) {
        switch(page.step) {
            case WELCOME:
                page.add("Начать настройку",()->guide(host,page.step.next(),page.replay));
                page.add("Сразу на главную",()->leaveGuide(host,true));
                break;
            case HOME:
                Runnable next=()->guide(host,page.step.next(),page.replay);
                OrbitGuide.HomeAccess access=homeAccess(host,page);
                if(access==OrbitGuide.HomeAccess.SELECTED)page.add("К просмотру",next);
                else {
                    if(access==OrbitGuide.HomeAccess.CHOOSER)page.add("Выбрать главный экран",()->chooseHome(host,page));
                    page.add("Пропустить шаг",next);
                }
                break;
            case PLAY_NEXT:
                page.add("Открыть Orbit",()->leaveGuide(host,true));
                if(supportsPlayNext())page.add(OrbitGuide.playNextAction(host.layout.playNext),
                    ()->host.editor.setPlayNextVisible(!host.layout.playNext));
                break;
        }
    }

    private static void chooseHome(MainActivity host,GuidePage page) {
        Intent settings=Personalize.homeSettingsIntent(host);
        if(settings!=null) {
            host.prefs.edit().putBoolean(HOME_CHOOSER,true).putBoolean(HOME_CHOOSER_REPLAY,page.replay).apply();
            try {
                host.startActivity(settings);
                return;
            } catch(RuntimeException ignored) {
                resetHomeChooser(host);
            }
        }
        page.chooserFailed=true;
        page.position=0;
        host.draw();
    }

    private static void finishHomeChooser(MainActivity host,GuidePage page) {
        resetHomeChooser(host);
        page.position=OrbitGuide.focusAfterHomeChooser(homeAccess(host,page));
    }

    private static void resetHomeChooser(MainActivity host) {
        host.prefs.edit().remove(HOME_CHOOSER).remove(HOME_CHOOSER_REPLAY).apply();
    }

    private static OrbitGuide.HomeAccess homeAccess(MainActivity host,GuidePage page) {
        return OrbitGuide.homeAccess(Variant.HOME,Personalize.defaultHome(host),
            !page.chooserFailed && Personalize.homeSettingsIntent(host)!=null);
    }

    private static boolean supportsPlayNext() { return Build.VERSION.SDK_INT>=26; }

    private static void details(MainActivity host, Screen screen, String title, String payload) {
        Page page=new Page(title,"",p->p.add("Назад",host::pop));
        page.welcome=screen;
        page.qr=payload;
        host.push(page);
    }

    static void render(MainActivity host, Stage s, Page p) {
        if(p instanceof GuidePage){renderGuide(host,s,(GuidePage)p);return;}
        background(s);
        s.icon(host.getDrawable(R.drawable.orbit),LEFT,44,52);
        if(p.welcome==Screen.ABOUT) {
            s.text(p.name,LEFT,107,560,66,54,FG,true);
            s.label("Лаунчер бесплатен. В Orbit нет рекламы и премиум-подписки.",
                LEFT,193,476,62,23,SUB,false,2,false);
            s.text(IDEA,LEFT,273,475,42,27,FG,true);
            s.text(OrbitSupport.EMAIL,LEFT,319,475,36,23,FG,false);
            qr(host,s,p);
            String caption=p.qr.startsWith("mailto:")?"QR для письма":"QR для формы";
            s.label(caption,620,397,248,33,19,FG,true,1,true);
            for(int i=0;i<p.entries.size();i++)button(s,p,i,369+i*47);
        } else {
            s.label(p.name,LEFT,108,520,112,48,FG,true,2,false);
                s.text(OrbitSupport.EMAIL,LEFT,193,485,42,30,FG,true);
                String instructions=p.qr.startsWith("mailto:")
                    ?"Напишите на этот адрес или отсканируйте QR-код камерой телефона. Письмо отправите сами."
                    :"Отсканируйте QR-код, чтобы предложить идею в форме, или напишите на этот адрес.";
                s.label(instructions,LEFT,258,460,96,23,SUB,false,3,false);
            qr(host,s,p);
            button(s,p,0,426);
        }
    }

    private static void renderGuide(MainActivity host,Stage s,GuidePage page) {
        int canvas=0xff0a1224;
        s.box(0,0,960,540,0,canvas);
        String asset=page.step==Step.PLAY_NEXT?"orbit-resume.jpg":"orbit-guide.jpg";
        if(!s.art("wallpaper/"+asset,64,0,896,540,0))s.art("wallpaper/saturn.jpg",64,0,896,540,0);
        int columnRight=LEFT+GUIDE_TEXT_WIDTH;
        s.box(0,0,columnRight,540,0,canvas);
        s.shade(columnRight,0,132,540,LEFT_RIGHT,canvas,0x900a1224,0x000a1224);
        s.icon(host.getDrawable(R.drawable.orbit),LEFT,43,48);
        s.text((page.step.ordinal()+1)+" из "+Step.values().length,LEFT+64,51,160,32,18,SUB,false);
        s.text(page.name,LEFT,117,GUIDE_TEXT_WIDTH,59,32,FG,true);

        String description, note="";
        switch(page.step) {
            case WELCOME:
                description="Все функции бесплатны. В Orbit нет рекламы и платных подписок.";
                note="Есть пожелания? Напишите нам в разделе «О приложении».";
                break;
            case HOME:
                switch(homeAccess(host,page)) {
                    case SELECTED:
                        description="Кнопка Home уже открывает Orbit.";
                        break;
                    case CHOOSER:
                        description="Хотите открывать Orbit кнопкой с домиком? Выберите Orbit в настройках телевизора.";
                        break;
                    case MANUAL:
                        description="Чтобы открывать Orbit кнопкой с домиком, выберите его в настройках телевизора.";
                        note="Пропустите шаг, если выбор главного экрана недоступен.";
                        break;
                    default:
                        description="На этом телевизоре открывайте Orbit из списка приложений.";
                }
                break;
            default:
                boolean hasEntries=!host.home.continueWatching.isEmpty();
                OrbitGuide.PlayNext state=OrbitGuide.playNext(supportsPlayNext(),host.layout.playNext,hasEntries);
                description=OrbitGuide.playNextDescription(state);
                note=OrbitGuide.playNextHint(state);
        }
        s.label(description,LEFT,204,GUIDE_TEXT_WIDTH,82,21,FG,false,3,false);
        if(!note.isEmpty())s.label(note,LEFT,297,GUIDE_TEXT_WIDTH,66,18,SUB,false,3,false);
        for(int i=0;i<page.entries.size();i++)button(s,page,i,GUIDE_BUTTON_Y+i*GUIDE_BUTTON_STEP,344,50);
    }

    private static void qr(MainActivity host,Stage s,Page page) {
        if(s.art("qr:"+page.qr,620,142,248,248,0)) {
            s.shape(614,136,260,260,8,0,0x60ffffff,1);
            if(!page.qrMetricLogged) {
                page.qrMetricLogged=true;
                OrbitMetrics.report(host,FEEDBACK_QR_SHOWN,
                    page.welcome==Screen.ABOUT?ENTRY_ABOUT:ENTRY_WELCOME);
            }
        }
    }

    private static void background(Stage s) {
        s.box(0,0,960,540,0,0xff101523);
        s.art("wallpaper/saturn.jpg",0,0,960,540,0);
        s.shade(0,0,960,540,LEFT_RIGHT,0xff080c16,0xf9080c16,0xde080c16,0x76080c16,0x18080c16);
    }

    private static void button(Stage s, Page page, int index, int y) {
        button(s,page,index,y,294,41);
    }

    private static void button(Stage s,Page page,int index,int y,int width,int height) {
        MainActivity.Entry entry=page.entries.get(index);
        String key="welcome:"+index;
        boolean focused=s.actionFocused(key,index==page.position);
        s.shape(LEFT,y,width,height,10,focused?FG:0xec182133,focused?FG:0x649bb1ce,1);
        int inset=Math.round(height*.42f);
        s.text(entry.name,LEFT+inset,y,width-2*inset,height,21,focused?0xff15202d:FG,focused);
        s.action(key,entry.name,LEFT,y,width,height,index==page.position,()->page.select(index),
            ()->{page.select(index);entry.run.run();},null);
    }
}
