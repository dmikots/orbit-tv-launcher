package tv.orbit.launcher.data;

import android.annotation.TargetApi;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.database.sqlite.SQLiteException;
import android.media.tv.TvContract;
import android.media.tv.TvContract.Channels;
import android.media.tv.TvContract.PreviewPrograms;
import android.net.Uri;
import android.text.TextUtils;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Optional, read-only published rows. Never requests a role, grant or watch history. */
@TargetApi(26)
final class PreviewChannels {
    private static final String[] CHANNELS = {
        Channels._ID, Channels.COLUMN_PACKAGE_NAME, Channels.COLUMN_DISPLAY_NAME,
        Channels.COLUMN_TYPE, Channels.COLUMN_BROWSABLE
    };
    private static final String[] BASE_PROGRAMS = {
        PreviewPrograms._ID, PreviewPrograms.COLUMN_PACKAGE_NAME, PreviewPrograms.COLUMN_TITLE,
        PreviewPrograms.COLUMN_INTENT_URI, PreviewPrograms.COLUMN_BROWSABLE,
        PreviewPrograms.COLUMN_THUMBNAIL_URI, PreviewPrograms.COLUMN_POSTER_ART_URI
    };
    private static final String[] PROGRAMS = Arrays.copyOf(BASE_PROGRAMS, BASE_PROGRAMS.length + 1);
    static {
        PROGRAMS[BASE_PROGRAMS.length] = PreviewPrograms.COLUMN_AVAILABILITY;
    }

    private final OrbitSources sources;
    private final ContentResolver resolver;
    private boolean legacyProjection;

    PreviewChannels(Context context, OrbitSources sources) {
        this.sources = sources;
        resolver = context.getContentResolver();
    }

    List<Channel> read() {
        List<Channel> rows = new ArrayList<>();
        try (Cursor cursor = resolver.query(Channels.CONTENT_URI, CHANNELS, null, null, null)) {
            if (cursor == null) return rows;
            int queries = 0;
            while (queries < 24 && cursor.moveToNext()) {
                if (!Channels.TYPE_PREVIEW.equals(cursor.getString(3)) || cursor.getInt(4) != 1) continue;
                long id = cursor.getLong(0);
                String owner = cursor.getString(1), title = cursor.getString(2);
                if (TextUtils.isEmpty(owner) || TextUtils.isEmpty(title)) continue;
                queries++;
                List<Program> programs = programs(id, owner);
                if (!programs.isEmpty()) rows.add(new Channel(id, title, owner, programs));
            }
        } catch (RuntimeException unavailable) {
            // Access to rows from other packages varies by TV and Home role.
        }
        return rows;
    }

    private List<Program> programs(long channelId, String owner) {
        List<Program> entries = new ArrayList<>();
        Uri uri = TvContract.buildPreviewProgramsUriForChannel(channelId);
        try (Cursor cursor = queryPrograms(uri)) {
            if (cursor == null) return entries;
            int column = cursor.getColumnIndex(PreviewPrograms.COLUMN_AVAILABILITY);
            int scanned = 0;
            while (entries.size() < 12 && scanned++ < 36 && cursor.moveToNext()) {
                if (!owner.equals(cursor.getString(1)) || cursor.getInt(4) != 1) continue;
                String title = cursor.getString(2);
                if (TextUtils.isEmpty(title)) continue;
                Intent intent = sources.publishedDestination(owner, cursor.getString(3), false);
                if (intent == null) continue;
                String art = sources.localPublisherImage(owner, cursor.getString(5));
                if (art == null) art = sources.localPublisherImage(owner, cursor.getString(6));
                entries.add(new Program(cursor.getLong(0), title, owner, art, intent,
                        intent.getDataString(), availability(cursor, column)));
            }
        } catch (RuntimeException unavailable) {
            // Keep the remaining channels if a publisher's data is inaccessible.
        }
        return entries;
    }

    private Cursor queryPrograms(Uri uri) {
        if (!legacyProjection) {
            try {
                Cursor cursor = resolver.query(uri, PROGRAMS, null, null, null);
                if (cursor != null) return cursor;
            } catch (IllegalArgumentException | SQLiteException | UnsupportedOperationException unsupported) {
                // Some OEM providers reject the entire query for an unknown optional column.
            }
            legacyProjection = true;
        }
        return resolver.query(uri, BASE_PROGRAMS, null, null, null);
    }

    private static Integer availability(Cursor cursor, int column) {
        // SQL NULL must not turn into AVAILABILITY_AVAILABLE (zero). Reject strings and overflow.
        if (column < 0 || cursor.getType(column) != Cursor.FIELD_TYPE_INTEGER) return null;
        long value = cursor.getLong(column);
        return value >= 0 && value <= 5 ? (int) value : null;
    }
}
