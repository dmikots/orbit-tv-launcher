package tv.orbit.launcher;

import java.util.Arrays;
import java.util.Collections;
import tv.orbit.launcher.data.ContinueWatching;
import tv.orbit.launcher.data.WatchNextPeriod;

public final class PlayNextTest {
    public static void main(String[] args) {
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
