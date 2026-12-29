package tv.orbit.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

final class OrbitMetrics {
    private enum Field { ENTRY, SCREEN, TARGET, OUTCOME, INPUT, SETTING, KIND, ACTION }

    enum Event {
        HOME_SHOWN(Value.ENTRY_ICON,Value.ENTRY_HOME,Value.ENTRY_RESUME,Value.ENTRY_BACK),
        TAB_OPENED(Value.SCREEN_HOME,Value.SCREEN_SEARCH,Value.SCREEN_APPS,Value.SCREEN_LIVE,
            Value.SCREEN_TIMER,Value.SCREEN_SETTINGS,Value.SCREEN_CUSTOM),
        LAUNCH_REQUESTED(Value.TARGET_APP,Value.TARGET_INPUT,Value.TARGET_SERVICE,Value.TARGET_PLAY_NEXT),
        LAUNCH_RESULT(Value.TARGET_APP,Value.TARGET_INPUT,Value.TARGET_SERVICE,Value.TARGET_PLAY_NEXT,
            Value.OUTCOME_DISPATCHED,Value.OUTCOME_FAILED),
        LAUNCH_RETURNED(Value.TARGET_APP,Value.TARGET_INPUT,Value.TARGET_SERVICE,Value.TARGET_PLAY_NEXT),
        SEARCH_OPENED, SEARCH_RESULT_OPENED(Value.TARGET_CONTENT,Value.TARGET_APP),
        INPUT_USED(Value.INPUT_DPAD,Value.INPUT_POINTER),
        SETTINGS_OPENED, LAYOUT_UPDATED,
        SETTING_CHANGED(Value.SETTING_WEATHER,Value.SETTING_AIR_MOUSE,Value.SETTING_TEXT_SIZE,
            Value.SETTING_HOME_MODE,Value.SETTING_HEADER,Value.SETTING_APP_TRANSPARENCY,
            Value.SETTING_CHANNEL_TRANSPARENCY),
        WALLPAPER_CHANGED, SAVER_OPENED(Value.ENTRY_MANUAL,Value.ENTRY_IDLE),
        WEATHER_SETTINGS_OPENED, WEATHER_REFRESH(Value.OUTCOME_AVAILABLE,Value.OUTCOME_UNAVAILABLE),
        TIMER_STARTED(Value.KIND_TIMER_IN_APP,Value.KIND_TIMER_OVERLAY),
        TIMER_ENDED(Value.OUTCOME_EXPIRED,Value.OUTCOME_CANCELLED,Value.OUTCOME_REPLACED),
        LIVE_START, LIVE_FIRST_FRAME, LIVE_ERROR(Value.OUTCOME_TIMEOUT,Value.OUTCOME_SOURCE,Value.OUTCOME_PLAYER),
        LIVE_EXIT(Value.OUTCOME_RENDERED,Value.OUTCOME_NO_FRAME), ABOUT_OPENED, WELCOME_SHOWN,
        FEEDBACK_QR_SHOWN(Value.ENTRY_WELCOME,Value.ENTRY_ABOUT), SUPPORT_QR_SHOWN, CONTENT_INFO_OPENED,
        APP_TILE_ACTION(Value.APP_ACTION_MOVE,Value.APP_ACTION_REMOVE,Value.APP_ACTION_MORE),
        APP_UNINSTALL_RESULT(Value.OUTCOME_REMOVED,Value.OUTCOME_CANCELLED,Value.OUTCOME_FAILED);

        final String id=name().toLowerCase(Locale.ROOT);
        final EnumSet<Field> fields=EnumSet.noneOf(Field.class);
        final EnumSet<Value> allowed=EnumSet.noneOf(Value.class);

        Event(Value... values) {
            for(Value value:values){
                fields.add(value.field);
                allowed.add(value);
            }
        }
    }

    enum Value {
        ENTRY_ICON(Field.ENTRY,"icon"), ENTRY_HOME(Field.ENTRY,"home"),
        ENTRY_RESUME(Field.ENTRY,"resume"), ENTRY_BACK(Field.ENTRY,"back"),
        ENTRY_MANUAL(Field.ENTRY,"manual"), ENTRY_IDLE(Field.ENTRY,"idle"),
        ENTRY_WELCOME(Field.ENTRY,"welcome"), ENTRY_ABOUT(Field.ENTRY,"about"),
        SCREEN_HOME(Field.SCREEN,"home"), SCREEN_SEARCH(Field.SCREEN,"search"),
        SCREEN_APPS(Field.SCREEN,"apps"), SCREEN_LIVE(Field.SCREEN,"live"),
        SCREEN_TIMER(Field.SCREEN,"timer"), SCREEN_SETTINGS(Field.SCREEN,"settings"),
        SCREEN_CUSTOM(Field.SCREEN,"custom"),
        TARGET_APP(Field.TARGET,"app"), TARGET_INPUT(Field.TARGET,"input"),
        TARGET_SERVICE(Field.TARGET,"service"), TARGET_PLAY_NEXT(Field.TARGET,"play_next"),
        TARGET_CONTENT(Field.TARGET,"content"),
        OUTCOME_DISPATCHED(Field.OUTCOME,"dispatched"), OUTCOME_FAILED(Field.OUTCOME,"failed"),
        OUTCOME_REMOVED(Field.OUTCOME,"removed"),
        OUTCOME_AVAILABLE(Field.OUTCOME,"available"), OUTCOME_UNAVAILABLE(Field.OUTCOME,"unavailable"),
        OUTCOME_EXPIRED(Field.OUTCOME,"expired"), OUTCOME_CANCELLED(Field.OUTCOME,"cancelled"),
        OUTCOME_REPLACED(Field.OUTCOME,"replaced"),
        OUTCOME_RENDERED(Field.OUTCOME,"rendered"), OUTCOME_NO_FRAME(Field.OUTCOME,"no_frame"),
        OUTCOME_TIMEOUT(Field.OUTCOME,"timeout"), OUTCOME_SOURCE(Field.OUTCOME,"source"),
        OUTCOME_PLAYER(Field.OUTCOME,"player"),
        INPUT_DPAD(Field.INPUT,"dpad"), INPUT_POINTER(Field.INPUT,"pointer"),
        SETTING_WEATHER(Field.SETTING,"weather"), SETTING_AIR_MOUSE(Field.SETTING,"air_mouse"),
        SETTING_TEXT_SIZE(Field.SETTING,"text_size"), SETTING_HOME_MODE(Field.SETTING,"home_mode"),
        SETTING_HEADER(Field.SETTING,"header"),
        SETTING_APP_TRANSPARENCY(Field.SETTING,"app_transparency"),
        SETTING_CHANNEL_TRANSPARENCY(Field.SETTING,"channel_transparency"),
        KIND_TIMER_IN_APP(Field.KIND,"in_app"), KIND_TIMER_OVERLAY(Field.KIND,"overlay"),
        APP_ACTION_MOVE(Field.ACTION,"move"), APP_ACTION_REMOVE(Field.ACTION,"uninstall"),
        APP_ACTION_MORE(Field.ACTION,"more");

        final Field field;
        final String wire;
        Value(Field field,String wire){this.field=field;this.wire=wire;}
    }

    interface Backend {
        boolean configured();
        void resume(Context context);
        void pause();
        void disable();
        void report(String event, Map<String,Object> properties);
    }

    private static final String CONSENT="analytics.opt_in";
    private static final Backend backend=loadBackend();

    private OrbitMetrics() {}

    private static Backend loadBackend() { return null; }

    static boolean configured() { return backend!=null && backend.configured(); }

    static boolean enabled(Context context) {
        return configured() && preferences(context).getBoolean(CONSENT,false);
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences("orbit",Context.MODE_PRIVATE);
    }

    static synchronized void setEnabled(Context context,boolean enabled) {
        if(!configured() || enabled(context)==enabled)return;
        preferences(context).edit().putBoolean(CONSENT,enabled).apply();
        if(enabled)resume(context);
        else run("disable",backend::disable);
    }

    static synchronized void resume(Context context) {
        if(enabled(context))run("resume",()->backend.resume(context));
    }

    static synchronized void pause(Context context) {
        if(enabled(context))run("pause",backend::pause);
    }

    static synchronized void report(Context context,Event event,Value... values) {
        if(!enabled(context))return;
        Map<String,Object> data=properties(event,values);
        if(data!=null)run("report",()->backend.report(event.id,data));
    }

    static Map<String,Object> properties(Event event,Value... values) {
        if(values.length!=event.fields.size())return null;
        Map<String,Object> output=new LinkedHashMap<>();
        output.put("schema_version",1);
        for(Value value:values){
            if(value==null || !event.allowed.contains(value))return null;
            String key=value.field.name().toLowerCase(Locale.ROOT);
            if(output.put(key,value.wire)!=null)return null;
        }
        return output;
    }

    private static void run(String operation,Runnable task) {
        try { task.run(); }
        catch(RuntimeException | LinkageError error) {
            Log.w("OrbitMetrics","SDK "+operation+" unavailable: "+error.getClass().getSimpleName());
        }
    }
}
