package tv.orbit.launcher;

import static tv.orbit.launcher.OrbitMetrics.Event.*;
import static tv.orbit.launcher.OrbitMetrics.Value.*;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import java.lang.ref.WeakReference;

public final class TimerClock {
    private static final String PREF="orbit_timer", END="end", START="start", BOOT="boot",
            OVERLAY="overlay", NOTIFIED="notified", EXACT="exact", SOUND="sound", POPUP_SECONDS="popup_seconds",
            OUTSIDE_SOUND="outside_sound";
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static WeakReference<MainActivity> active=new WeakReference<>(null);
    private static final Runnable CHECK=()->{
        MainActivity a=active.get();
        if(a!=null && !a.isFinishing() && !a.isDestroyed()) checkActive(a);
    };
    private TimerClock() {}
    private static SharedPreferences prefs(Context c) {return c.getSharedPreferences(PREF,Context.MODE_PRIVATE);}
    private static long now() {return SystemClock.elapsedRealtime();}
    private static int boot(Context c) {
        if(Build.VERSION.SDK_INT<24) return -1;
        return Settings.Global.getInt(c.getContentResolver(),Settings.Global.BOOT_COUNT,-1);
    }
    private static long end(Context c) {
        SharedPreferences p=prefs(c);
        long end=p.getLong(END,0), start=p.getLong(START,0);
        int boot=p.getInt(BOOT,-1), current=boot(c);
        if(end<=0) return 0;
        if((boot>=0 && current>=0 && boot!=current) || now()<start || end<start ||
                end-start>1440*TimerState.MINUTE || p.getBoolean(NOTIFIED,false)) {
            clearTimer(p);return 0;
        }
        return end;
    }
    private static void clearTimer(SharedPreferences p) {
        p.edit().remove(START).remove(END).remove(BOOT).remove(NOTIFIED).remove(EXACT).remove(OUTSIDE_SOUND).apply();
    }
    static String badge(Context c) {return TimerState.badge(end(c),now());}
    private static AlarmManager alarms(Context c) {return (AlarmManager)c.getSystemService(Context.ALARM_SERVICE);}
    private static PendingIntent intent(Context c,long deadline) {
        Intent i=new Intent(c,Receiver.class).setAction("tv.orbit.launcher.TIMER")
                .putExtra(END,deadline);
        return PendingIntent.getBroadcast(c,7143,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }
    private static boolean exact(Context c) {
        return Build.VERSION.SDK_INT<31 || alarms(c).canScheduleExactAlarms();
    }
    private static void schedule(Context c,long deadline) {
        AlarmManager alarm=alarms(c);
        PendingIntent pi=intent(c,deadline);
        boolean precise=false;
        try {
            if(exact(c)) {
                alarm.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,deadline,pi);
                precise=true;
            }
        } catch(SecurityException ignored) {}
        if(!precise) alarm.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,deadline,pi);
        prefs(c).edit().putBoolean(EXACT,precise).apply();
    }
    private static void start(MainActivity a,int minutes) {
        long start=now(), deadline=TimerState.deadline(start,minutes);
        SharedPreferences p=prefs(a);
        boolean replaces=end(a)>start;
        p.edit().putLong(START,start).putLong(END,deadline).putInt(BOOT,boot(a))
                .remove(NOTIFIED).remove(OUTSIDE_SOUND).apply();
        schedule(a,deadline);
        if(replaces)OrbitMetrics.report(a,TIMER_ENDED,OUTCOME_REPLACED);
        OrbitMetrics.report(a,TIMER_STARTED,overlayEnabled(a)?KIND_TIMER_OVERLAY:KIND_TIMER_IN_APP);
        checkActive(a);a.draw();
    }
    private static void cancel(MainActivity a) {
        boolean running=end(a)>now();
        alarms(a).cancel(intent(a,0));
        clearTimer(prefs(a));
        if(running)OrbitMetrics.report(a,TIMER_ENDED,OUTCOME_CANCELLED);
        MAIN.removeCallbacks(CHECK);a.draw();
    }
    static boolean overlayEnabled(Context c) {
        return prefs(c).getBoolean(OVERLAY,false) && Settings.canDrawOverlays(c);
    }
    static int popupSeconds(Context c) {
        return TimerState.popupSeconds(prefs(c).getInt(POPUP_SECONDS,TimerState.DEFAULT_POPUP_SECONDS));
    }
    static boolean soundEnabled(Context c) {return prefs(c).getBoolean(SOUND,true);}

    static void resume(MainActivity a) {
        active=new WeakReference<>(a);
        if(prefs(a).getBoolean(OVERLAY,false) && !Settings.canDrawOverlays(a))
            prefs(a).edit().putBoolean(OVERLAY,false).apply();
        long deadline=end(a);
        if(deadline>now()) schedule(a,deadline);
        checkActive(a);
        // Permission screens may return immediately without an active timer.
        a.draw();
    }
    static void pause(MainActivity a) {
        if(active.get()==a) {active.clear();MAIN.removeCallbacks(CHECK);}
        TimerPopup.dismissInside(a);
    }
    private static void checkActive(MainActivity a) {
        MAIN.removeCallbacks(CHECK);
        long deadline=end(a);
        if(deadline==0) return;
        long remaining=deadline-now();
        if(remaining>0) {
            // Local Handler provides a precise visible-app callback even with an inexact alarm.
            // The badge rounds up to minutes. Redraw at its next change as well as expiry.
            long next=remaining%TimerState.MINUTE;
            MAIN.postDelayed(CHECK,next==0?TimerState.MINUTE:next);
            a.draw();
            return;
        }
        int minutes=expiredMinutes(a,deadline);
        boolean sound=soundEnabled(a) && !prefs(a).getBoolean(OUTSIDE_SOUND,false);
        if(minutes>0) {
            clearTimer(prefs(a));
            OrbitMetrics.report(a,TIMER_ENDED,OUTCOME_EXPIRED);
        }
        a.draw();
        if(minutes>0)TimerPopup.showInside(a,minutes,popupSeconds(a),sound);
    }
    private static int expiredMinutes(Context c,long expectedDeadline) {
        SharedPreferences p=prefs(c);
        if(!TimerState.shouldSignal(end(c),expectedDeadline,now(),p.getBoolean(NOTIFIED,false)))
            return 0;
        return TimerState.intervalMinutes(p.getLong(START,expectedDeadline),expectedDeadline);
    }
    public static final class Receiver extends BroadcastReceiver {
        @Override public void onReceive(Context context,Intent intent) {
            long deadline=intent.getLongExtra(END,0);
            MainActivity a=active.get();
            if(a!=null && !a.isFinishing() && !a.isDestroyed()) {
                if(end(a)==deadline) checkActive(a);
                return;
            }
            if(!overlayEnabled(context))return;
            int minutes=expiredMinutes(context,deadline);
            if(minutes==0)return;
            SharedPreferences p=prefs(context);
            boolean sound=soundEnabled(context) && !p.getBoolean(OUTSIDE_SOUND,false);
            if(TimerPopup.showOutside(context,minutes,popupSeconds(context),sound)) {
                clearTimer(p);
                OrbitMetrics.report(context,TIMER_ENDED,OUTCOME_EXPIRED);
            }
            else if(sound) {
                p.edit().putBoolean(OUTSIDE_SOUND,true).apply();
                TimerPopup.playWithoutWindow();
            }
        }
    }
    private static void settings(MainActivity a,String action,Uri uri) {
        try {
            Intent i=new Intent(action);
            if(uri!=null) i.setData(uri);
            a.startActivity(i);
        } catch(ActivityNotFoundException | SecurityException unavailable) {
            if(uri!=null && Settings.ACTION_MANAGE_OVERLAY_PERMISSION.equals(action)) {
                try {a.startActivity(new Intent(action));return;}
                catch(ActivityNotFoundException | SecurityException ignored) {}
            }
            a.notice("Эти настройки недоступны на телевизоре.");
        }
    }
    private static Uri packageUri(MainActivity a) {return Uri.parse("package:"+a.getPackageName());}
    private enum Phase { IDLE, RUNNING, EXPIRED }
    static void show(MainActivity a) {
        final Phase[] previous={null};
        MainActivity.Page page=new MainActivity.Page("Таймер","",p->{
            long deadline=end(a), remaining=TimerState.remaining(deadline,now());
            Phase phase=deadline==0?Phase.IDLE:remaining>0?Phase.RUNNING:Phase.EXPIRED;
            boolean phaseChanged=phase!=previous[0];
            if(phaseChanged) {
                previous[0]=phase;
                p.position=0;
            }
            boolean running=phase==Phase.RUNNING, expired=phase==Phase.EXPIRED;
            p.hint=running?"Осталось · "+TimerState.badge(deadline,now()):
                    expired?"Интервал завершён.":"Выберите интервал.";
            if(running || expired) {
                p.add("+5 мин",()->{
                    SharedPreferences s=prefs(a);
                    long start=now();
                    long extended=TimerState.extend(end(a),start);
                    s.edit().putLong(START,start).putLong(END,extended).putInt(BOOT,boot(a))
                        .remove(NOTIFIED).remove(OUTSIDE_SOUND).apply();
                    schedule(a,extended);checkActive(a);a.draw();
                });
                p.add(running?"Отменить таймер":"Сбросить",()->cancel(a));
            }
            if(phase==Phase.IDLE) {
                for(int minutes:new int[]{1,5,10,20,30,60}) {
                    if(phaseChanged && minutes==20)p.position=p.entries.size();
                    p.add(minutes+" мин",()->start(a,minutes));
                }
                p.add("Свой интервал",()->custom(a,20));
            } else if(expired) {
                for(int minutes:new int[]{20,5})p.add(minutes+" мин",()->start(a,minutes));
            }
            p.add("Показ сигнала",()->signalSettings(a));
            if(expired) {
                for(int minutes:new int[]{10,30,60,1})p.add(minutes+" мин",()->start(a,minutes));
                p.add("Свой интервал",()->custom(a,20));
            }
            if(running && !prefs(a).getBoolean(EXACT,false))
                p.hint+=" · Система может задержать сигнал";
            if(Build.VERSION.SDK_INT>=31 && !exact(a))
                p.add("Точность таймера · Настройки",()->
                    settings(a,Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,packageUri(a)));
            p.add("Назад",a::pop);
        });
        a.push(page);
    }
    private static String option(String value,boolean selected) {return selected?"✓   "+value:value;}

    private static void signalSettings(MainActivity a) {
        a.push(new MainActivity.Page("Показ сигнала","",p->{
            p.add("Показ · "+(overlayEnabled(a)?"Поверх приложений":"Только в Orbit"),()->mode(a));
            p.add("Длительность окна · "+popupSeconds(a)+" с",()->duration(a));
            p.add("Звук сигнала · "+(soundEnabled(a)?"Вкл.":"Выкл."),()->sound(a));
            p.add("Проверить сигнал",()->TimerPopup.showInside(a,0,popupSeconds(a),soundEnabled(a)));
            p.add("Назад",a::pop);
        }));
    }

    private static void duration(MainActivity a) {
        int[] choices={5,10,15,30,60};
        MainActivity.Page page=new MainActivity.Page("Длительность окна","Через сколько закрывается сигнал.",p->{
            for(int seconds:choices) {
                p.add(option(seconds+" с",popupSeconds(a)==seconds),()->{
                    prefs(a).edit().putInt(POPUP_SECONDS,seconds).apply();a.pop();
                });
            }
            p.add("Назад",a::pop);
        });
        for(int i=0;i<choices.length;i++)if(popupSeconds(a)==choices[i])page.position=i;
        a.push(page);
    }

    private static void sound(MainActivity a) {
        MainActivity.Page page=new MainActivity.Page("Звук сигнала","",p->{
            for(boolean enabled:new boolean[]{true,false}) {
                p.add(option(enabled?"Вкл.":"Выкл.",soundEnabled(a)==enabled),()->{
                    prefs(a).edit().putBoolean(SOUND,enabled).apply();a.pop();
                });
            }
            p.add("Назад",a::pop);
        });
        page.position=soundEnabled(a)?0:1;
        a.push(page);
    }
    private static void mode(MainActivity a) {
        MainActivity.Page page=new MainActivity.Page("Показ таймера","",p->{
            p.add(option("Только в Orbit",!overlayEnabled(a)),()->{prefs(a).edit().putBoolean(OVERLAY,false).apply();a.pop();});
            if(Settings.canDrawOverlays(a)) p.add(option("Поверх приложений",overlayEnabled(a)),()->{
                prefs(a).edit().putBoolean(OVERLAY,true).apply();a.pop();
            });
            else p.add("Разрешить показ поверх приложений",()->settings(a,
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,packageUri(a)));
            p.add("Назад",a::pop);
        });
        page.position=overlayEnabled(a)?1:0;
        a.push(page);
    }
    private static void custom(MainActivity a,int initial) {
        final int[] minutes={initial};
        MainActivity.Page page=new MainActivity.Page("Свой интервал","",p->{
            p.hint=minutes[0]+" мин · ← → изменить";
            p.add("Интервал · "+minutes[0]+" мин",()->{});
            p.add("Запустить",()->{a.pop();start(a,minutes[0]);});
            p.add("Назад",a::pop);
        });
        page.step=(x,y)->{
            if(x!=0 && page.position==0) minutes[0]=Math.max(1,Math.min(1440,minutes[0]+x));
            if(y!=0) page.position=Math.max(0,Math.min(page.entries.size()-1,page.position+y));
        };
        a.push(page);
    }
}
