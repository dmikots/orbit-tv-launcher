package tv.orbit.launcher;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.PermissionInfo;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import tv.orbit.launcher.data.ContinueWatching;
import tv.orbit.launcher.data.OrbitSources;
import tv.orbit.launcher.data.WatchNextPeriod;

/** Access belongs to the TV provider. The layout stores only the viewer's preference. */
final class PlayNextAccess {
    static final String TITLE="Продолжить просмотр";
    private static final String READ="android.permission.READ_TV_LISTINGS";
    static final String PERIOD="Скрывать карточки через";
    static final String PERIOD_HINT="Срок отсчитывается с последнего просмотра. История в приложении сохранится.";
    private static final String DAYS="watchNext.hideAfterDays";
    private static final String DENIED="watchNext.denied";
    private static final int REQUEST=4061;
    private static final int DETAILS=4062;
    private final MainActivity host;
    private final OrbitSources sources;
    private final boolean runtime;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private boolean foreground, observing, failed, waiting;
    private boolean reading, readAgain;
    private int generation;
    private WatchNextPeriod period;
    private final Runnable expire=this::reload;
    private final ContentObserver observer=new ContentObserver(handler) {
        @Override public void onChange(boolean selfChange) {
            if(observing)reload();
        }
    };

    PlayNextAccess(MainActivity host,OrbitSources sources) {
        this.host=host;
        this.sources=sources;
        runtime=hasRuntimePermission(host);
        period=WatchNextPeriod.fromDays(host.prefs.getInt(DAYS,0));
    }
    WatchNextPeriod period() { return period; }
    void setPeriod(WatchNextPeriod value) {
        if(period==value)return;
        period=value;
        host.prefs.edit().putInt(DAYS,value.days).apply();
        generation++;
        handler.removeCallbacks(expire);
        sync();
    }
    private static boolean hasRuntimePermission(MainActivity host) {
        if(Build.VERSION.SDK_INT<26)return false;
        try {
            PermissionInfo p=host.getPackageManager().getPermissionInfo(READ,0);
            return (p.protectionLevel & PermissionInfo.PROTECTION_MASK_BASE)==PermissionInfo.PROTECTION_DANGEROUS;
        } catch(PackageManager.NameNotFoundException | SecurityException absent) {
            // OEMs without this permission can still expose a public provider.
            return false;
        }
    }
    private boolean allowed() {
        return Build.VERSION.SDK_INT>=26 &&
            (!runtime || host.checkSelfPermission(READ)==PackageManager.PERMISSION_GRANTED);
    }
    boolean active(Layout layout) {
        return OrbitGuide.playNextActive(layout.playNext,allowed());
    }
    private boolean denied() {return host.prefs.getBoolean(DENIED,false);}
    boolean needsSettings() {
        return runtime && !allowed() && denied() && !host.shouldShowRequestPermissionRationale(READ);
    }
    String hint(Layout layout) {
        if(!allowed())return OrbitGuide.playNextAccessHint(denied(),needsSettings());
        if(layout.playNext && host.home.continueWatchingLoaded && !failed &&
                host.home.continueWatching.isEmpty() && period!=WatchNextPeriod.NEVER)
            return "Пока нет карточек. Срок показа можно изменить в следующем пункте.";
        return OrbitGuide.playNextStatus(layout.playNext,host.home.continueWatchingLoaded,
            failed,!host.home.continueWatching.isEmpty());
    }
    String guideHint(OrbitGuide.PlayNext state) {
        if(state==OrbitGuide.PlayNext.UNSUPPORTED || allowed())return OrbitGuide.playNextHint(state);
        if(needsSettings())return "В настройках Orbit разрешите чтение списка телепрограмм.";
        return "Android попросит доступ к списку телепрограмм.";
    }

    void select(boolean show) {
        if(waiting)return;
        if(!show || allowed()) {
            apply(show);
            return;
        }
        if(!runtime)return;
        waiting=true;
        try {
            if(needsSettings()) {
                Intent intent=new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package",host.getPackageName(),null));
                host.startActivityForResult(intent,DETAILS);
            } else host.requestPermissions(new String[]{READ},REQUEST);
        } catch(RuntimeException unavailable) {
            waiting=false;
            host.notice("Не удалось открыть разрешения. Проверьте настройки Orbit на телевизоре.");
        }
    }
    boolean settingsResult(int code) {
        if(code!=DETAILS)return false;
        complete(false);
        return true;
    }
    void permissionResult(int code, String[] names, int[] grants) {
        if(code!=REQUEST)return;
        boolean answered=names.length==1 && READ.equals(names[0]) && grants.length==1;
        complete(answered);
    }
    private void complete(boolean answered) {
        waiting=false;
        if(allowed()) {
            host.prefs.edit().remove(DENIED).apply();
            apply(true);
        } else {
            if(answered)host.prefs.edit().putBoolean(DENIED,true).apply();
            host.editor.setPlayNextVisible(false);
            host.notice("Без доступа список останется скрытым.");
        }
    }
    private void apply(boolean show) {
        boolean changed=host.layout.playNext!=show;
        host.editor.setPlayNextVisible(show);
        if(!changed)sync();
        OrbitWelcome.finishPlayNext(host);
    }

    private long clockOffset;
    private static long wallClockOffset() {
        return System.currentTimeMillis()-android.os.SystemClock.elapsedRealtime();
    }
    void resume() {
        clockOffset=wallClockOffset();
        foreground=true;
        sync();
    }
    // A scheduled delay uses uptime, but the provider stores wall time. Check on the existing clock tick.
    void checkClock() {
        if(!foreground || period==WatchNextPeriod.NEVER)return;
        long offset=wallClockOffset();
        if(Math.abs(offset-clockOffset)>1000) {
            clockOffset=offset;
            sync();
        }
    }
    void pause() {
        foreground=false;
        stopReading();
    }
    void close() {
        pause();
        worker.shutdownNow();
    }
    private void stopReading() {
        generation++;
        readAgain=false;
        handler.removeCallbacks(expire);
        stopObserving();
    }
    private void stopObserving() {
        if(observing) {
            observing=false;
            try { host.getContentResolver().unregisterContentObserver(observer); }
            catch(RuntimeException ignored) {}
        }
    }
    void sync() {
        if(Build.VERSION.SDK_INT<26 || !active(host.layout)) {
            stopReading();
            host.trimWatchNextCovers();
            host.home.continueWatching=Collections.emptyList();
            host.home.continueWatchingLoaded=true;
            failed=false;
            return;
        }
        if(!foreground)return;
        if(!observing) {
            try {
                host.getContentResolver().registerContentObserver(
                    android.media.tv.TvContract.WatchNextPrograms.CONTENT_URI,true,observer);
                observing=true;
            } catch(RuntimeException unsupported) {
                // Some TV providers allow reads but not notifications. Also refresh on resume.
            }
        }
        reload();
    }
    private void reload() {
        if(!foreground)return;
        if(reading) {
            readAgain=true;
            return;
        }
        if(!active(host.layout))return;
        reading=true;
        int token=generation;
        WatchNextPeriod requested=period;
        host.home.continueWatchingLoaded=false;
        worker.execute(()->{
            List<ContinueWatching> items=sources.continueWatching(requested);
            handler.post(()->readFinished(token,items));
        });
    }
    private void readFinished(int token,List<ContinueWatching> items) {
        // An observer update queues one more read without invalidating this result.
        if(token==generation && foreground && !host.isDestroyed()) {
            failed=items==null;
            host.home.continueWatching=failed || !active(host.layout)?Collections.emptyList():items;
            host.home.continueWatchingLoaded=true;
            handler.removeCallbacks(expire);
            long now=System.currentTimeMillis(), delay=Long.MAX_VALUE;
            for(ContinueWatching item:host.home.continueWatching)
                delay=Math.min(delay,period.remaining(item.lastEngagementMillis,now));
            if(delay!=Long.MAX_VALUE)handler.postDelayed(expire,delay);
            host.draw();
        }
        reading=false;
        if(readAgain) {
            readAgain=false;
            reload();
        }
    }
}
