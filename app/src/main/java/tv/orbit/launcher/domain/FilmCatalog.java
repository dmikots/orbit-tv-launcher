package tv.orbit.launcher.domain;

import java.util.Collections;
import java.util.List;

/** The Play candidate does not include the local demonstration catalog. */
public final class FilmCatalog {
    private FilmCatalog() {}

    public static List<Film> all() {
        return Collections.emptyList();
    }
}
