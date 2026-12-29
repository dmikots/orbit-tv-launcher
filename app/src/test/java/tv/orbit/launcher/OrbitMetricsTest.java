package tv.orbit.launcher;

import java.util.Map;
import static tv.orbit.launcher.OrbitMetrics.Event.*;
import static tv.orbit.launcher.OrbitMetrics.Value.*;

public final class OrbitMetricsTest {
    public static void main(String[] args) {
        assert !OrbitMetrics.configured();
        assert OrbitMetrics.Event.LAUNCH_RESULT.id.equals("launch_result");
        Map<String,Object> launch=OrbitMetrics.properties(LAUNCH_RESULT, TARGET_APP, OUTCOME_DISPATCHED);
        assert launch.size()==3 && launch.get("schema_version").equals(1);
        assert launch.get("target").equals("app") && launch.get("outcome").equals("dispatched");
        assert OrbitMetrics.properties(LAUNCH_RESULT, TARGET_APP)==null;
        assert OrbitMetrics.properties(LAUNCH_RESULT, TARGET_APP, TARGET_SERVICE)==null;
        assert OrbitMetrics.properties(LAUNCH_RESULT, TARGET_APP, OUTCOME_DISPATCHED, SCREEN_SETTINGS)==null;
        assert OrbitMetrics.properties(LAUNCH_RESULT, TARGET_APP, OUTCOME_EXPIRED)==null;
        assert OrbitMetrics.properties(SUPPORT_QR_SHOWN).size()==1;
        assert OrbitMetrics.properties(SUPPORT_QR_SHOWN, TARGET_SERVICE)==null;
        assert OrbitMetrics.properties(SETTING_CHANGED,SETTING_APP_TRANSPARENCY).get("setting").equals("app_transparency");
        assert OrbitMetrics.properties(SETTING_CHANGED,SETTING_CHANNEL_TRANSPARENCY).get("setting").equals("channel_transparency");
        assert OrbitMetrics.properties(APP_TILE_ACTION,APP_ACTION_MOVE).get("action").equals("move");
        assert OrbitMetrics.properties(APP_UNINSTALL_RESULT,OUTCOME_REMOVED).get("outcome").equals("removed");
        assert OrbitMetrics.properties(APP_UNINSTALL_RESULT,APP_ACTION_REMOVE)==null;
        System.out.println("OrbitMetricsTest passed");
    }
}
