package tv.orbit.launcher.data;

import android.content.Intent;
import android.graphics.drawable.Drawable;

/** One launchable activity or TV input. Pins use id, never a translated label. */
public final class TvApp {
    public final String id, packageName, label;
    public final Drawable icon;
    public final boolean input, leanback;
    final Intent intent;

    TvApp(String id, String label, Drawable icon, boolean input, boolean leanback, Intent intent) {
        this.id = id;
        this.packageName = intent.getComponent().getPackageName();
        this.label = label;
        this.icon = icon;
        this.input = input;
        this.leanback = leanback;
        this.intent = intent;
    }
}
