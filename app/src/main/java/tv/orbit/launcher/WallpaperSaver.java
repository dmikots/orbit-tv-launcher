package tv.orbit.launcher;

import static android.view.KeyEvent.*;
import static tv.orbit.launcher.Stage.*;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.format.DateFormat;
import android.view.KeyEvent;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** A temporary Orbit page. Changing the scene here never edits the saved wallpaper. */
final class WallpaperSaver {
    private static final long LABEL_TIME_MS=7_000;
    private final MainActivity host;
    private final Layout settings;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private MainActivity.Page page;
    private final Runnable hideLabels=this::redraw;
    private int scene;
    private int armedKey=KEYCODE_UNKNOWN;
    private long labelsUntil;

    private WallpaperSaver(MainActivity host, Layout settings) {
        this.host = host;
        this.settings = settings.copy();
        scene = LoopScenes.firstFor(settings.wallpaper);
    }

    static void open(MainActivity host, Layout settings) {
        open(host,settings,OrbitMetrics.Value.ENTRY_MANUAL);
    }

    static void open(MainActivity host,Layout settings,OrbitMetrics.Value entry) {
        host.stopPress();
        WallpaperSaver saver=new WallpaperSaver(host,settings);
        saver.page=new MainActivity.Page("Заставка","",p->p.add("Закрыть заставку",saver::close));
        saver.page.wallpaperSaver=saver;
        saver.page.cancel=saver::close;
        saver.showLabels();
        host.push(saver.page);
        OrbitMetrics.report(host,OrbitMetrics.Event.SAVER_OPENED,entry);
    }

    boolean key(KeyEvent event) {
        int key=event.getKeyCode();
        switch(key) {
            case KEYCODE_DPAD_LEFT: case KEYCODE_DPAD_RIGHT: case KEYCODE_DPAD_DOWN:
            case KEYCODE_MENU:
            case KEYCODE_PROG_RED: case KEYCODE_PROG_GREEN: case KEYCODE_PROG_YELLOW: case KEYCODE_PROG_BLUE:
                return true;
            case KEYCODE_DPAD_UP: case KEYCODE_DPAD_CENTER: case KEYCODE_ENTER: case KEYCODE_NUMPAD_ENTER:
            case KEYCODE_BACK: case KEYCODE_DEL:
                break;
            default:
                return false;
        }
        if(event.getAction()==ACTION_DOWN && event.getRepeatCount()==0)armedKey=key;
        if(event.getAction()==ACTION_UP) {
            boolean activate=armedKey==key && !event.isCanceled();
            cancelInput();
            if(activate) {
                if(key==KEYCODE_DPAD_UP)next();
                else close();
            }
        }
        return true;
    }

    void cancelInput() { armedKey=KEYCODE_UNKNOWN; }

    private void next() {
        scene=LoopScenes.next(scene);
        showLabels();
        redraw();
    }

    private void showLabels() {
        labelsUntil=SystemClock.uptimeMillis()+LABEL_TIME_MS;
        handler.removeCallbacks(hideLabels);
        handler.postAtTime(hideLabels,labelsUntil-WallpaperLighting.CAPTION_FADE_MS);
    }

    private void redraw() {
        if(host.pages.peek()==page)host.draw();
    }

    private void close() {
        handler.removeCallbacks(hideLabels);
        if(host.pages.peek()==page)host.pop();
    }

    void render(Stage s) {
        s.videoScene(settings,scene,true);
        s.shadeAtLeft(0,366,164,.66f);
        Date now=new Date();
        String time=DateFormat.format("HH:mm",now).toString();
        String date=new SimpleDateFormat("EEEE, d MMMM",new Locale("ru")).format(now);
        s.text(time,48,31,470,67,48,FG,true);
        s.textShadow(4f,0xc8000000);
        s.text(date,50,101,500,34,19,FG,false);
        s.textShadow(3.2f,0xe0000000);

        long remaining=labelsUntil-SystemClock.uptimeMillis();
        float opacity=WallpaperLighting.captionOpacity(remaining);
        if(opacity>0f) {
            int alpha=Math.round(opacity*255)<<24;
            s.shadeAtLeft(424,663,143,opacity*.62f);
            s.text(LoopScenes.name(scene),49,459,490,30,20,alpha|(FG&0xffffff),true);
            s.textShadow(3.2f,Math.round(opacity*224)<<24);
            s.text("↑ Другая сцена   ·   ОК или Назад — выйти",49,490,610,25,16,alpha|(SUB&0xffffff),false);
            s.textShadow(3.2f,Math.round(opacity*224)<<24);
            if(remaining<=WallpaperLighting.CAPTION_FADE_MS) {
                handler.removeCallbacks(hideLabels);
                handler.postDelayed(hideLabels,Math.min(16,remaining));
            }
            s.action("Другая сцена",48,456,449,35,false,this::next,null);
        }
        s.action("Закрыть заставку",48,492,512,26,true,this::close,null);
        if(opacity<=0f)s.actionPointerArea(0,0,960,540);
    }
}
