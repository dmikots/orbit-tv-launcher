package tv.orbit.launcher.domain;

public final class PublicCatalogTest {
    public static void main(String[] args) {
        assert FilmCatalog.all().isEmpty();
        reject("Иви", "https://www.ivi.ru.invalid/watch/123");
        reject("Иви", "https://www.ivi.ru@invalid.example/watch/123");
        reject("Иви", "http://www.ivi.ru/watch/123");
        reject("Иви", "https://www.ivi.ru/watch/123?extra=x");
        reject("Иви", "https://www.ivi.ru/watch/../123");
        reject("Иви", "https://www.ivi.ru/watch/123%2fother");
        reject("Иви", "https://start.ru/watch/sample");
        reject("Кинопоиск", "https://hd.kinopoisk.ru/film/short");
        String id = "00000000000000000000000000000000";
        ServiceLink movie = new ServiceLink("RUTUBE", "https://rutube.ru/video/" + id + "/");
        assert movie.appUrl().equals("rutube://video/" + id + "/");
        assert ServiceLink.Provider.OKKO.matchesPackage("ru.more.play");
        assert !ServiceLink.Provider.OKKO.matchesPackage("ru.more.play.example");
    }

    private static void reject(String provider, String url) {
        try {
            new ServiceLink(provider, url);
            throw new AssertionError(url);
        } catch (IllegalArgumentException expected) {
            // Invalid records must never be exposed as service intents or QR codes.
        }
    }
}
