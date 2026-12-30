package tv.orbit.launcher.data;

/** A resumable Watch Next entry with a verified destination in its publisher's app. */
public final class ContinueWatching {
    public final String id, title, source, artUri;
    public final int percent;
    public final long lastEngagementMillis;
    final String packageName, activityName, link;

    private ContinueWatching(long rowId, String title, String packageName, String source,
            String activityName, String link, String artUri, int percent, long lastEngagementMillis) {
        this.id = "playnext:" + packageName + "/" + rowId;
        this.title = title;
        this.packageName = packageName;
        this.source = source;
        this.activityName = activityName;
        this.link = link;
        this.artUri = artUri;
        this.percent = percent;
        this.lastEngagementMillis = lastEngagementMillis;
    }

    /** A refresh may replace a programme between pressing and releasing OK. */
    public boolean sameDestination(ContinueWatching other) {
        return other != null && id.equals(other.id) && activityName.equals(other.activityName)
                && link.equals(other.link);
    }

    public boolean publishedBy(String publisher) {
        return publisher != null && publisher.equals(packageName);
    }

    public int progressWidth(int track) {
        return Math.min(track, Math.max(3, Math.round(track * percent / 100f)));
    }

    public static ContinueWatching from(long rowId, String title, String packageName, String source,
            String activityName, String link, String artUri, long position, long duration, long lastEngagementMillis) {
        if (rowId < 1 || title == null || title.trim().isEmpty() || position <= 0 || position >= duration)
            return null;
        int percent = Math.max(1, Math.min(99, (int) Math.round(100.0 * position / duration)));
        return new ContinueWatching(rowId, title.trim(), packageName, source, activityName, link, artUri, percent, lastEngagementMillis);
    }
}
