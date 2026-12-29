package tv.orbit.launcher.data;

import android.content.Intent;

public final class Program {
    public final String id, title, packageName, artUri;
    final Intent intent;
    final String destination;
    final Integer availability;

    Program(long rowId, String title, String packageName, String artUri, Intent intent,
            String destination, Integer availability) {
        this.id = packageName + "/" + rowId;
        this.title = title;
        this.packageName = packageName;
        this.artUri = artUri;
        this.intent = intent;
        this.destination = destination;
        this.availability = availability;
    }
}
