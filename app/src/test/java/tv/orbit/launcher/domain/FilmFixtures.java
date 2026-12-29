package tv.orbit.launcher.domain;

import java.util.Arrays;
import java.util.List;

public final class FilmFixtures {
    private FilmFixtures() {}

    public static List<Film> all() {
        return Arrays.asList(
            new Film("fixture-hero", "Проверка выделенной карточки", 2020, "Документальный", 60, 0,
                "Тестовая запись", new ServiceLink("START", "https://start.ru/watch/orbit-test-hero")),
            new Film("fixture-series-a", "Тестовый сериал A", 2020, "Комедия", 0, 0,
                "Тестовая запись", new ServiceLink("START", "https://start.ru/watch/orbit-test-series-a")),
            new Film("fixture-series-b", "Тестовый сериал B", 2020, "Комедия", 0, 0,
                "Тестовая запись", new ServiceLink("Иви", "https://www.ivi.ru/watch/100001")),
            new Film("fixture-saved", "Проверка избранного", 2020, "Документальный", 60, 0,
                "Тестовая запись", new ServiceLink("Иви", "https://www.ivi.ru/watch/100002"))
        );
    }
}
