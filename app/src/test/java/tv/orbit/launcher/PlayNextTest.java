package tv.orbit.launcher;

import java.util.Arrays;
import java.util.Collections;
import tv.orbit.launcher.data.ContinueWatching;

public final class PlayNextTest {
    public static void main(String[] args) {
        ContinueWatching episode = entry(1, 150, 500);
        ContinueWatching film = entry(2, 200, 500);
        assert episode.percent == 30;
        assert entry(3, 0, 1000) == null;
        assert entry(3, 1000, 1000) == null;
        assert entry(3, 500, -1) == null;

        for (int mode = 0; mode < Layout.NAMES.length; mode++) {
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

    private static ContinueWatching entry(long id, long position, long duration) {
        return ContinueWatching.from(id, "Серия", "tv.example", "Источник", "tv.example.Art",
            "example://series/" + id, null, position, duration);
    }
}
