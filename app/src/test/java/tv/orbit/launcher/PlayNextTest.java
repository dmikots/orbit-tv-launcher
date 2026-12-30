package tv.orbit.launcher;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import tv.orbit.launcher.data.ContinueWatching;
import tv.orbit.launcher.data.CoverReference;
import tv.orbit.launcher.data.WatchNextPeriod;

public final class PlayNextTest {
    public static void main(String[] args) {
        coverPolicy();
        coverResponses();
        for (boolean oldFlag : new boolean[]{true, false}) {
            assert !OrbitGuide.playNextActive(oldFlag, false);
            assert OrbitGuide.playNextActive(oldFlag, true) == oldFlag;
        }
        assert OrbitGuide.playNextAccessHint(false, false).contains("телепрограмм");
        assert OrbitGuide.playNextAccessHint(true, false).contains("повторить");
        assert OrbitGuide.playNextAccessHint(true, true).contains("настройки");
        assert !OrbitGuide.playNextStatus(true, true, true, false).equals(
                OrbitGuide.playNextStatus(true, true, false, false));
        assert OrbitGuide.playNextStatus(false, true, false, true).contains("Включите");
        long now = 1_800_000_000_000L, day = 86_400_000L;
        assert WatchNextPeriod.fromDays(-1) == WatchNextPeriod.NEVER;
        assert WatchNextPeriod.fromDays(2) == WatchNextPeriod.NEVER;
        assert WatchNextPeriod.NEVER.remaining(1, now) == Long.MAX_VALUE;
        for (int days : new int[]{1,3,7,14,30,90}) {
            WatchNextPeriod period = WatchNextPeriod.fromDays(days);
            assert period.days == days;
            long boundary = now - day * days;
            assert period.remaining(boundary - 1, now) == 0;
            assert period.remaining(boundary, now) == 0;
            assert period.remaining(boundary + 1, now) == 1;
            assert period.remaining(now, now) == day * days;
            assert period.remaining(now - day * 100, now) == 0;
            assert period.remaining(now - 1, now) > 0;
            assert period.remaining(0, now) == Long.MAX_VALUE;
            assert period.remaining(-1, now) == Long.MAX_VALUE;
            assert period.remaining(Long.MAX_VALUE, now) > 0;
        }
        ContinueWatching episode = entry(1, 150, 500);
        ContinueWatching film = entry(2, 200, 500);
        assert episode.percent == 30;
        assert episode.sameDestination(entry(1, 200, 500));
        assert !episode.sameDestination(null);
        assert !episode.sameDestination(film);
        assert !episode.sameDestination(ContinueWatching.from(1,"Серия","tv.example","Источник",
            "tv.example.Art","example://series/new",null,200,500,0));
        assert episode.publishedBy("tv.example");
        assert !episode.publishedBy("tv.example.other");
        assert episode.progressWidth(240)==72;
        assert entry(3,1,1000).progressWidth(240)>=3;
        assert entry(3, 0, 1000) == null;
        assert entry(3, 1000, 1000) == null;
        assert entry(3, 500, -1) == null;

        for (int mode = 0; mode < Layout.NAMES.length; mode++) {
            coldStart(mode, true, episode, film);
            coldStart(mode, false, episode, film);
            Layout layout = new Layout();
            layout.mode = mode;
            Home home = new Home();
            home.update(layout);
            assert home.rows.stream().noneMatch(r -> r.key.equals(Home.PLAY_NEXT));
            home.select(home.row(), home.column(home.row()));
            String originalRow = home.row().key;
            String originalId = home.id();
            home.continueWatching = Arrays.asList(episode, film);
            home.update(layout);
            assert originalRow.equals(home.row().key) && originalId.equals(home.id());
            Home.Row shelf = home.rows.stream().filter(r -> r.key.equals(Home.PLAY_NEXT)).findFirst().get();
            assert shelf.ids.equals(Arrays.asList(episode.id, film.id));
            assert home.rows.indexOf(shelf) == (mode == 1 ? 3 : 2);
            home.select(shelf, 1);
            home.continueWatching = Arrays.asList(film, episode);
            home.update(layout);
            assert home.id().equals(film.id);
            layout.content = false;
            home.update(layout);
            assert home.rows.stream().anyMatch(r -> r.key.equals(Home.PLAY_NEXT));
            layout.playNext = false;
            home.update(layout);
            assert home.rows.stream().noneMatch(r -> r.key.equals(Home.PLAY_NEXT));
            assert !home.row().ids.isEmpty();
            layout.playNext = true;
            home.continueWatching = Collections.emptyList();
            home.update(layout);
            assert home.rows.stream().noneMatch(r -> r.key.equals(Home.PLAY_NEXT));
            assert !home.row().ids.isEmpty();
        }
        System.out.println("Play Next progress and home focus OK");
    }

    private static void coverPolicy() {
        String reference="https://storage.googleapis.com/atv-reference-app-videos/movies/demo-background.jpg";
        assert CoverReference.network("com.android.tv.reference",reference).uri != null;
        String sample = reference.replace("/atv-reference-", "/androiddevelopers/samples_assets/atv-reference-");
        assert CoverReference.network("com.android.tv.reference",sample).uri != null;
        assert CoverReference.network("com.android.tv.reference",sample.replace("samples_assets","other")).uri == null;
        assert CoverReference.network("com.android.tv.reference",reference.replace("atv-reference-app-videos","other")).uri == null;
        assert CoverReference.network("com.android.tv.reference",reference.replace(".jpg",".mp4")).uri == null;
        assert CoverReference.network("tv.other",reference).uri == null;
        String rutube = "pic.rutube.ru/video/sample.jpg";
        assert CoverReference.network("ru.rutube.app.tv", "https://" + rutube).uri != null;
        assert CoverReference.network("ru.rutube.app.tv", "http://" + rutube).uri.startsWith("https://");
        assert CoverReference.network("tv.other", "https://" + rutube).uri == null;
        assert CoverReference.network("ru.rutube.app.tv", "https://pic.rutube.ru.evil.invalid/a").uri == null;
        assert CoverReference.network("ru.rutube.app.tv", "https://other@pic.rutube.ru/a").uri == null;
        assert CoverReference.network("ru.rutube.app.tv", "https://pic.rutube.ru:444/a").uri == null;
        CoverReference rutubeCdn = CoverReference.network("ru.rutube.app.tv", "https://pic.rtbcdn.ru/video/ab/test.jpg?sign=demo");
        assert rutubeCdn.uri != null && rutubeCdn.host.equals("pic.rtbcdn.ru");
        assert CoverReference.network("ru.rutube.app.tv", "https://rtbcdn.ru/video/test.jpg").uri == null;
        assert CoverReference.network("rtb.mobile.android", "https://pic.rtbcdn.ru/video/test.jpg").uri != null;
        assert CoverReference.network("ru.rutube.app.tv", "https://pic.rtbcdn.ru.other.org/video/test.jpg").uri == null;
        assert CoverReference.network("ru.rutube.app.tv", "https://pic.rtbcdn.ru/hls-vod/demo.m3u8").uri == null;
        assert CoverReference.network("ru.kinopoisk.tv", "https://avatars.mds.yandex.net/get-kinopoisk-image/0/x").uri != null;
        assert CoverReference.network("ru.kinopoisk.tv", "https://avatars.mds.yandex.net/get-ott/0/x/orig").uri != null;
        assert CoverReference.network("ru.kinopoisk.tv", "https://edge.ott.yandex.net/get-ott/0/x/orig").uri != null;
        assert CoverReference.network("ru.kinopoisk.tv", "https://ru-4.edge2.media.ott.yandex.net/artwork/a/b").uri != null;
        assert CoverReference.network("ru.kinopoisk.tv", "https://s3-2.ru-4.static.deep.yandex.net/custom/media/a.png").uri != null;
        assert CoverReference.network("ru.kinopoisk.tv", "https://other.yandex.net/api/profile").uri == null;
        assert CoverReference.network("ru.kinopoisk.tv", "https://avatars.mds.yandex.net.other.org/get-ott/0/x/orig").uri == null;
        assert CoverReference.network("ru.kinopoisk.tv", "https://avatars.mds.yandex.net/get-kinopoisk-image/../get-foreign/x").uri == null;
        assert CoverReference.network("ru.kinopoisk.tv", "https://avatars.mds.yandex.net/get-ott/%2e%2e/get-foreign/x").uri == null;
        assert CoverReference.network("ru.kinopoisk.tv", "https://avatars.mds.yandex.net/get-ott/%0d/image").uri == null;
        String ivi = "https://thumbs.dfs.ivi.ru/storage28/contents/x/y/cover.jpg/858x483/?sig=example";
        assert CoverReference.network("ru.ivi.client", ivi).uri != null;
        assert CoverReference.network("ru.ivi.client", "https://edge-3.regional.ivi.ru/art/poster.webp").uri != null;
        assert CoverReference.network("ru.kinopoisk.tv", ivi).uri == null;
        assert CoverReference.network("ru.ivi.client", "https://thumbs.dfs.ivi.ru.evil.org/storage/cover.jpg").uri == null;
        assert CoverReference.network("ru.ivi.client", "https://thumbs.dfs.ivi.ru/api/profile").uri == null;
        CoverReference blocked = CoverReference.network("ru.rutube.app.tv", "https://user-123.cdn.example.org/image?id=secret");
        assert blocked.uri == null && blocked.host.equals("example.org");
        for (String publisher : new String[]{"ru.ivi.client", "com.vk.tv", "ru.mts.mtstv", "ru.start.androidmobile",
                "com.google.android.youtube.tv", "ru.rt.video.app.tv", "com.netflix.ninja", "ru.more.play"}) {
            CoverReference diagnostic = CoverReference.network(publisher, "https://user-123.cdn.example.org/image?id=secret");
            assert diagnostic.uri == null && diagnostic.host.equals("example.org");
        }
        assert CoverReference.network("tv.other", "https://cdn.example.org/image").host.equals("example.org");
        assert CoverReference.network("tv.other", "https://user-123.cdn.example.org/?id=secret").host == null;
        assert CoverReference.network("tv.other", "https://user-123.cdn.example.org?id=secret").host == null;
        assert CoverReference.network("tv.other", "https://127.0.0.1/image").host == null;
        assert CoverReference.network("tv.other", "https://[2001:db8::1]/image").host == null;
        assert CoverReference.network("ru.kinopoisk.tv", "https://device.home/image").host == null;
        assert CoverHttp.publicAddress(new byte[]{1, 1, 1, 1});
        assert !CoverHttp.publicAddress(new byte[]{127, 0, 0, 1});
        assert !CoverHttp.publicAddress(new byte[]{10, 0, 0, 1});
        assert !CoverHttp.publicAddress(new byte[]{(byte)169, (byte)254, 1, 1});
        CoverReference remote = CoverReference.network("ru.rutube.app.tv", "https://" + rutube);
        CoverReference local = CoverReference.local("content://fixture/cover");
        ContinueWatching episode = ContinueWatching.from(1,"Серия","ru.rutube.app.tv","Источник",
            "tv.example.Art","example://series/1",remote,local,100,500,0);
        assert episode.covers().equals(Arrays.asList(local,remote));
    }

    private static void coverResponses() {
        String header = "HTTP/1.1 200 OK\r\nContent-Type: image/png\r\n";
        try {
            byte[] fixed = response(header + "Content-Length: 3\r\n\r\nabc");
            byte[] chunked = response(header + "Transfer-Encoding: chunked\r\n\r\n2\r\nab\r\n1\r\nc\r\n0\r\n\r\n");
            assert Arrays.equals(fixed, "abc".getBytes(StandardCharsets.US_ASCII));
            assert Arrays.equals(chunked, fixed);
        } catch (IOException error) { throw new AssertionError(error); }
        rejected("HTTP/1.1 302 Found\r\nLocation: https://example.invalid/\r\n\r\n", "redirect_blocked");
        rejected("HTTP/1.1 403 Forbidden\r\n\r\n", "refused");
        rejected("HTTP/1.1 404 Not Found\r\n\r\n", "not_found");
        rejected("HTTP/1.1 200 OK\r\nContent-Type: text/html\r\n\r\n<img>", "invalid_image");
        rejected(header + "Content-Length: 2097153\r\n\r\n", "too_large");
        rejected(header + "Transfer-Encoding: chunked\r\nContent-Length: 1\r\n\r\n", "bad_response");
    }

    private static byte[] response(String message) throws IOException {
        return CoverHttp.response(new ByteArrayInputStream(message.getBytes(StandardCharsets.US_ASCII)));
    }

    private static void rejected(String message, String category) {
        try {
            response(message);
            throw new AssertionError("Expected " + category);
        } catch (CoverHttp.Failure failure) { assert category.equals(failure.category); }
        catch (IOException error) { throw new AssertionError(error); }
    }

    private static void coldStart(int mode, boolean content, ContinueWatching first, ContinueWatching selected) {
        Layout layout = new Layout();
        layout.mode = mode;
        layout.content = content;
        Home home = new Home();
        home.current = Home.PLAY_NEXT;
        home.focus.put(Home.PLAY_NEXT, selected.id);
        home.columns.put(Home.PLAY_NEXT, 1);
        home.update(layout);
        assert home.current.equals(Home.PLAY_NEXT) : "Keep saved focus while loading Play Next";
        home.continueWatching = Arrays.asList(first, selected);
        home.continueWatchingLoaded = true;
        home.update(layout);
        assert home.row().key.equals(Home.PLAY_NEXT) && home.id().equals(selected.id);
        home.continueWatching = Collections.emptyList();
        home.update(layout);
        assert !home.row().key.equals(Home.PLAY_NEXT) && home.row().ids.contains(home.id());

        Home disabled = new Home();
        disabled.current = Home.PLAY_NEXT;
        layout.playNext = false;
        disabled.update(layout);
        assert !disabled.current.equals(Home.PLAY_NEXT) && disabled.row().ids.contains(disabled.id());
    }

    private static ContinueWatching entry(long id, long position, long duration) {
        return ContinueWatching.from(id, "Серия", "tv.example", "Источник", "tv.example.Art",
            "example://series/" + id, null, position, duration, 0);
    }
}
