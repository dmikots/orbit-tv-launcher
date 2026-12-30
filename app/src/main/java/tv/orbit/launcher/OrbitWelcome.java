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
    private static final int GUIDE_TEXT_WIDTH = 398;
    private static final int GUIDE_BUTTON_Y = 310, GUIDE_BUTTON_STEP = 64;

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
            p.add("Назад",host::pop);
            p.add("Пройти настройку заново",()->guide(host,Step.WELCOME,true));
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
            if(step==Step.PLAY_NEXT)position=OrbitGuide.playNextFocus(playNextState(host));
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

    private static void markSeen(MainActivity host) {
        host.prefs.edit().putBoolean(SEEN,true).remove(PROGRESS).apply();
    }

    private static void leaveGuide(MainActivity host,boolean openHome) {
        Page page=host.pages.peek();
        if(page instanceof GuidePage && !((GuidePage)page).replay)markSeen(host);
        resetHomeChooser(host);
        while(host.pages.peek() instanceof GuidePage)host.pages.pop();
        if(openHome && !host.pages.isEmpty())host.editor.exit();
        else host.draw();
    }

    private static void fillGuide(MainActivity host,GuidePage page) {
        switch(page.step) {
            case WELCOME:
                page.add("Настроить Orbit",()->guide(host,page.step.next(),page.replay));
                page.add("Открыть без настройки",()->leaveGuide(host,true));
                break;
            case HOME:
                Runnable next=()->guide(host,page.step.next(),page.replay);
                OrbitGuide.HomeAccess access=homeAccess(host,page);
                if(access==OrbitGuide.HomeAccess.CHOOSER) {
                    page.add("Открыть настройки ТВ",()->chooseHome(host,page));
                    page.add("Не сейчас",next);
                } else page.add("Далее",next);
                break;
            case PLAY_NEXT:
                if(supportsPlayNext()) {
                    page.add(host.playNext.needsSettings()?"Открыть разрешения":OrbitGuide.playNextAction(true),()->host.playNext.select(true));
                    page.add(OrbitGuide.playNextAction(false),()->host.playNext.select(false));
                } else page.add("Открыть Orbit",()->leaveGuide(host,true));
                break;
        }
    }

    private static OrbitGuide.PlayNext playNextState(MainActivity host) {
        return OrbitGuide.playNext(supportsPlayNext(),host.layout.playNext,!host.home.continueWatching.isEmpty());
    }

    static void finishPlayNext(MainActivity host) {
        Page page=host.pages.peek();
        if(page instanceof GuidePage && ((GuidePage)page).step==Step.PLAY_NEXT) {
            leaveGuide(host,true);
        } else if(page==null && !host.prefs.getBoolean(SEEN,false)
                && Step.PLAY_NEXT.name().equals(host.prefs.getString(PROGRESS,null))) {
            // The permission result can arrive before onResume rebuilds the guide pages.
            markSeen(host);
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

    static void render(MainActivity host, Stage s, Page p, HomeRenderer renderer) {
        if(p instanceof GuidePage){renderGuide(host,s,(GuidePage)p,renderer);return;}
        background(s);
        s.icon(host.getDrawable(R.drawable.orbit),LEFT,44,52);
        if(p.welcome==Screen.ABOUT) {
            s.text(p.name,LEFT,107,560,66,54,FG,true);
            s.label("В Orbit нет рекламы, подписок и платных функций.",
                LEFT,193,476,62,23,SUB,false,2,false);
            s.text(IDEA,LEFT,273,475,42,27,FG,true);
            s.text(OrbitSupport.EMAIL,LEFT,319,475,36,23,FG,false);
            qr(host,s,p);
            String caption=p.qr.startsWith("mailto:")?"Написать нам":"Открыть форму";
            s.label(caption,620,397,248,33,19,FG,true,1,true);
            for(int i=0;i<p.entries.size();i++)button(s,p,i,369+i*47);
        } else {
            s.label(p.name,LEFT,108,520,112,48,FG,true,2,false);
                s.text(OrbitSupport.EMAIL,LEFT,193,485,42,30,FG,true);
                String instructions=p.qr.startsWith("mailto:")
                    ?"Напишите нам на почту. Можно открыть письмо по QR-коду."
                    :"Отправьте идею через форму по QR-коду или напишите нам на почту.";
                s.label(instructions,LEFT,258,460,96,23,SUB,false,3,false);
            qr(host,s,p);
            button(s,p,0,426);
        }
    }

    private static void renderGuide(MainActivity host,Stage s,GuidePage page,HomeRenderer renderer) {
        String description, note="";
        String wallpaper;
        switch(page.step) {
            case WELCOME:
                wallpaper="saturn";
                description="Любимые приложения и входы HDMI на одном экране.";
                note="Все функции бесплатны. В Orbit нет рекламы и подписок.";
                break;
            case HOME:
                wallpaper="orbit-guide";
                switch(homeAccess(host,page)) {
                    case SELECTED:
                        description="При нажатии Home уже открывается Orbit.";
                        break;
                    case CHOOSER:
                        description="Чтобы при нажатии Home открывался Orbit, выберите его в настройках телевизора.";
                        break;
                    case MANUAL:
                        description="Если телевизор позволяет сменить главный экран, выберите Orbit в настройках ТВ.";
                        break;
                    default:
                        description="Эту версию Orbit можно открыть из списка приложений.";
                }
                break;
            default:
                wallpaper="whale";
                OrbitGuide.PlayNext state=playNextState(host);
                description=OrbitGuide.playNextDescription(state);
                note=host.playNext.guideHint(state);
        }
        s.box(0,0,960,540,0,0xff080d1a);
        s.art("wallpaper/"+wallpaper+".jpg",0,0,960,540,0);
        s.shade(0,0,960,540,LEFT_RIGHT,0xff080d1a,0xf7080d1a,0xb6080d1a,0x22080d1a,0x08080d1a);
        if(page.step==Step.WELCOME) {
            s.shape(470,140,438,253,10,0xff080b10,0x88afc2d7,1);
            s.previewViewport(477,147,424);
            try {
                Layout preview=host.layout.copy();
                preview.motion=false;
                renderer.render(preview,page);
            } finally { s.viewport(false); }
        }
        s.icon(host.getDrawable(R.drawable.orbit),LEFT,44,36);
        s.text("Orbit TV",LEFT+46,44,125,36,22,FG,true);
        int count=Step.values().length;
        for(int i=0;i<count;i++)s.box(LEFT+164+i*25,60,20,4,2,i<=page.step.ordinal()?FG:0x55ffffff);
        s.text((page.step.ordinal()+1)+" из "+count,LEFT+248,44,90,36,17,SUB,false);
        s.text(page.name,LEFT,112,GUIDE_TEXT_WIDTH+16,50,35,FG,true);
        s.label(description,LEFT,172,GUIDE_TEXT_WIDTH,85,21,FG,false,3,false);
        if(!note.isEmpty())s.label(note,LEFT,238,GUIDE_TEXT_WIDTH,60,18,SUB,false,2,false);
        for(int i=0;i<page.entries.size();i++)button(s,page,i,GUIDE_BUTTON_Y+i*GUIDE_BUTTON_STEP,300,52);
        if(page.step==Step.WELCOME)
            s.text("Идеи для обновлений ждём в разделе «О приложении».",LEFT,456,525,37,17,SUB,false);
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
        boolean focused=index==page.position;
        s.shape(LEFT,y,width,height,10,focused?FG:0xec182133,focused?FG:0x649bb1ce,1);
        int inset=Math.round(height*.42f);
        s.label(entry.name,LEFT+inset,y,width-2*inset,height,20,focused?0xff15202d:FG,focused,1,true);
        s.action(entry.name,LEFT,y,width,height,index==page.position,()->page.select(index),
            ()->{page.select(index);entry.run.run();},null);
    }
}
