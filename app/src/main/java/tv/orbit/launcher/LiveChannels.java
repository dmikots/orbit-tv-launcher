package tv.orbit.launcher;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Official broadcaster sites plus optional, separately authorized local streams. */
final class LiveChannels {
    static final class Channel {
        final String title, category, language, stream, website;

        private Channel(String title, String category, String stream, String website) {
            this.title = title;
            this.category = category;
            this.language = "русский";
            this.stream = stream;
            this.website = website;
        }

        private Channel(String title, String category, String website) {
            this(title, category, null, website);
        }
    }

    static final List<Channel> ALL = Collections.unmodifiableList(Arrays.asList(
        new Channel("НТВ", "Федеральный", "https://www.ntv.ru/air/"),
        new Channel("Россия 1", "Федеральный", "https://smotrim.ru/channel/1"),
        new Channel("Россия 24", "Новости", "https://smotrim.ru/channel/3"),
        new Channel("Культура", "Познавательный", "https://smotrim.ru/channel/4"),
        new Channel("360°", "Новости", "https://360.ru/streams/"),
        new Channel("Москва Доверие", "Региональный", "https://b1.doverie-tv.ru/live"),
        new Channel("Арктика 24", "Региональный", "https://www.pomorie.ru/arctic/")
    ));
    private static final int MAX_FILE_BYTES = 48_000;

    static List<Channel> read(Context context) {
        List<Channel> channels = new ArrayList<>();
        try (InputStream input = context.getAssets().open("live-channels.json")) {
            ByteArrayOutputStream data = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (data.size() + count > MAX_FILE_BYTES) return ALL;
                data.write(buffer, 0, count);
            }
            JSONArray entries = new JSONArray(new String(data.toByteArray(), StandardCharsets.UTF_8));
            for (int i = 0; i < entries.length() && i < 50; i++) {
                JSONObject entry = entries.optJSONObject(i);
                if (entry == null) continue;
                String title = entry.optString("title").trim();
                String category = entry.optString("category").trim();
                String stream = entry.optString("stream");
                if (title.isEmpty() || title.length() > 160 || category.isEmpty() || category.length() > 70
                        || !isPublicHls(stream)) continue;
                channels.add(new Channel(title, category, stream, null));
            }
        } catch (IOException | JSONException ignored) {
            // An optional local file never prevents opening official broadcaster sites.
        }
        channels.addAll(ALL);
        return Collections.unmodifiableList(channels);
    }

    static boolean isPublicHls(String stream) {
        try {
            URI uri = new URI(stream);
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null
                && uri.getRawUserInfo() == null && uri.getRawQuery() == null && uri.getRawFragment() == null
                && uri.getPath() != null && uri.getPath().endsWith(".m3u8");
        } catch (URISyntaxException invalid) {
            return false;
        }
    }

    private LiveChannels() {}
}
