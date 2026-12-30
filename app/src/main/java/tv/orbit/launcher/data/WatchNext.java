package tv.orbit.launcher.data;

import android.annotation.TargetApi;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.media.tv.TvContract.WatchNextPrograms;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Reads only the Watch Next rows exposed to this package by the system TV provider. */
@TargetApi(26)
final class WatchNext {
    private static final String[] COLUMNS = {
        WatchNextPrograms._ID, WatchNextPrograms.COLUMN_PACKAGE_NAME, WatchNextPrograms.COLUMN_TITLE,
        WatchNextPrograms.COLUMN_INTENT_URI, WatchNextPrograms.COLUMN_BROWSABLE,
        WatchNextPrograms.COLUMN_THUMBNAIL_URI, WatchNextPrograms.COLUMN_POSTER_ART_URI,
        WatchNextPrograms.COLUMN_WATCH_NEXT_TYPE, WatchNextPrograms.COLUMN_LAST_PLAYBACK_POSITION_MILLIS,
        WatchNextPrograms.COLUMN_DURATION_MILLIS, WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS
    };
    private static final String ORDER =
        WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS + " DESC, " + WatchNextPrograms._ID + " DESC";
    private final Context context;
    private final OrbitSources sources;

    WatchNext(Context context, OrbitSources sources) {
        this.context = context;
        this.sources = sources;
    }

    List<ContinueWatching> read(WatchNextPeriod period) {
        List<ContinueWatching> result = new ArrayList<>();
        Map<String, String> labels = new HashMap<>();
        Set<String> seen = new HashSet<>();
        try (Cursor cursor = context.getContentResolver().query(WatchNextPrograms.CONTENT_URI,
                COLUMNS, null, null, ORDER)) {
            if (cursor == null) return null;
            long now = System.currentTimeMillis();
            int scanned = 0;
            while (result.size() < 24 && scanned++ < 250 && cursor.moveToNext()) {
                if (cursor.getInt(4) != 1 || cursor.isNull(7)
                        || cursor.getInt(7) != WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE
                        || cursor.getType(8) != Cursor.FIELD_TYPE_INTEGER || cursor.getType(9) != Cursor.FIELD_TYPE_INTEGER
                        || cursor.getLong(8) <= 0 || cursor.getLong(8) >= cursor.getLong(9)) continue;
                long lastEngagement = cursor.getType(10) == Cursor.FIELD_TYPE_INTEGER ? cursor.getLong(10) : 0;
                if (period.remaining(lastEngagement, now) == 0) continue;
                String owner = cursor.getString(1), title = cursor.getString(2);
                if (owner == null || owner.isEmpty() || title == null || title.trim().isEmpty()) continue;
                Intent intent = sources.publishedDestination(owner, cursor.getString(3), true);
                if (intent == null || !seen.add(owner + "\n" + intent.getDataString())) continue;
                String label = labels.get(owner);
                if (label == null) {
                    label = publisherLabel(owner);
                    labels.put(owner, label);
                }
                String art = sources.localPublisherImage(owner, cursor.getString(5));
                if (art == null) art = sources.localPublisherImage(owner, cursor.getString(6));
                ContinueWatching row = ContinueWatching.from(cursor.getLong(0), title, owner, label,
                    intent.getComponent().getClassName(), intent.getDataString(), art, cursor.getLong(8), cursor.getLong(9), lastEngagement);
                if (row != null) result.add(row);
            }
        } catch (RuntimeException unavailable) {
            return null; // Distinguish an unavailable TV provider from an empty list.
        }
        return result;
    }

    private String publisherLabel(String owner) {
        try {
            PackageManager packages = context.getPackageManager();
            String label = packages.getApplicationLabel(packages.getApplicationInfo(owner, 0)).toString().trim();
            return label.isEmpty() ? owner : label;
        } catch (PackageManager.NameNotFoundException | RuntimeException unavailable) {
            return owner;
        }
    }
}
