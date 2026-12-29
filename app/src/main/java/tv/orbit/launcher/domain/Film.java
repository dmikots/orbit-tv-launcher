package tv.orbit.launcher.domain;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class Film {
    enum Art { WEBP_WITH_PREVIEW, WEBP, JPEG }
    public final String id, title, genre, description, metadata, poster, backdrop;
    public final int year;
    public final boolean series;
    public final List<ServiceLink> services;

    Film(String id, String title, int year, String genre, int minutes, int age,
         String description, ServiceLink... services) {
        this(id, title, year, genre, minutes, age, description, Art.WEBP_WITH_PREVIEW, services);
    }

    Film(String id, String title, int year, String genre, int minutes, int age,
         String description, Art art, ServiceLink... services) {
        this.id = id;
        this.title = title;
        this.year = year;
        this.genre = genre;
        this.description = description;
        this.services = Collections.unmodifiableList(Arrays.asList(services.clone()));
        this.series = minutes == 0;
        String length = series ? "Сериал" : minutes / 60 + " ч " + minutes % 60 + " мин";
        metadata = year + "  ·  " + length + "  ·  " + age + "+  ·  " + genre;
        backdrop = "art/" + id + (art == Art.JPEG ? ".jpg" : ".webp");
        poster = art == Art.WEBP_WITH_PREVIEW ? "art/" + id + ".jpg" : backdrop;
    }
}
