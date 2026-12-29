package tv.orbit.launcher.data;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class Channel {
    public final String id, title, packageName;
    public final List<Program> programs;

    Channel(long rowId, String title, String packageName, List<Program> programs) {
        this.id = packageName + "/" + rowId;
        this.title = title;
        this.packageName = packageName;
        this.programs = Collections.unmodifiableList(new ArrayList<>(programs));
    }
}
