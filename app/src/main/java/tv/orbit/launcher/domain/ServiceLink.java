package tv.orbit.launcher.domain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** One catalog page. Resolving a link does not establish a right to watch. */
public final class ServiceLink {
    public enum Provider {
        KINOPOISK("Кинопоиск", "ru.kinopoisk.tv", "hd.kinopoisk.ru/film/", "[0-9a-f]{32}"),
        IVI("Иви", "ru.ivi.client", "www.ivi.ru/watch/", "[0-9]+"),
        START("START", "ru.start.androidtv", "start.ru/watch/", "[a-z0-9-]+", "ru.start.androidmobile"),
        OKKO("Okko", "tv.okko.androidtv", "okko.tv/movie/", "[a-z0-9-]+", "ru.more.play"),
        RUTUBE("RUTUBE", "ru.rutube.app.tv", "rutube.ru/video/", "[0-9a-f]{32}/",
                "rtb.mobile.android", "ru.rutube.app"),
        WINK("Wink", "ru.rt.video.app.tv", "wink.ru/movies/", "[a-z0-9-]+"),
        KION("KION", "ru.mts.mtstv", "kion.ru/film/", "[a-z0-9-]+");

        public final String name;
        public final String packageName;
        public final List<String> packages;
        private final String base;
        private final String slug;

        Provider(String name, String packageName, String path, String slug, String... variants) {
            this.name = name;
            this.packageName = packageName;
            List<String> targets = new ArrayList<>();
            targets.add(packageName);
            Collections.addAll(targets, variants);
            packages = Collections.unmodifiableList(targets);
            this.base = "https://" + path;
            this.slug = slug;
        }

        public boolean matchesPackage(String candidate) { return packages.contains(candidate); }

        private boolean accepts(String url) {
            return url.startsWith(base) && url.substring(base.length()).matches(slug);
        }
    }

    public final Provider provider;
    public final String webUrl;

    public ServiceLink(String name, String webUrl) {
        for (Provider candidate : Provider.values()) {
            if (candidate.name.equals(name) && candidate.accepts(webUrl)) {
                this.provider = candidate;
                this.webUrl = webUrl;
                return;
            }
        }
        throw new IllegalArgumentException("Invalid title page");
    }

    public String appUrl() {
        return provider == Provider.RUTUBE
                ? "rutube://video/" + webUrl.substring(provider.base.length()) : webUrl;
    }
}
