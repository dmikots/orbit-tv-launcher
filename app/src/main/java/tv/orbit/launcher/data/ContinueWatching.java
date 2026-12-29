package tv.orbit.launcher.data;

/** A resumable Watch Next entry with a verified destination in its publisher's app. */
public final class ContinueWatching {
    public final String id, title, source, artUri;
    public final int percent;
    final String packageName, activityName, link;

    private ContinueWatching(long rowId, String title, String packageName, String source,
            String activityName, String link, String artUri, int percent) {
        this.id = "playnext:" + packageName + "/" + rowId;
        this.title = title;
        this.packageName = packageName;
        this.source = source;
        this.activityName = activityName;
        this.link = link;
        this.artUri = artUri;
        this.percent = percent;
    }

    public static ContinueWatching from(long rowId, String title, String packageName, String source,
            String activityName, String link, String artUri, long position, long duration) {
        if (rowId < 1 || title == null || title.trim().isEmpty() || position <= 0 || position >= duration)
            return null;
        int percent = Math.max(1, Math.min(99, (int) Math.round(100.0 * position / duration)));
        return new ContinueWatching(rowId, title.trim(), packageName, source, activityName, link, artUri, percent);
    }
}
