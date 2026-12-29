package tv.orbit.launcher;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

final class WeatherCity {
    static final WeatherCity MOSCOW = new WeatherCity("Москва", "", 55.75, 37.62);
    static final List<WeatherCity> PRESETS = Collections.unmodifiableList(Arrays.asList(
        MOSCOW,
        new WeatherCity("Санкт-Петербург", "", 59.94, 30.31),
        new WeatherCity("Новосибирск", "", 55.03, 82.92),
        new WeatherCity("Екатеринбург", "", 56.84, 60.61),
        new WeatherCity("Казань", "", 55.79, 49.12),
        new WeatherCity("Нижний Новгород", "", 56.33, 44.00),
        new WeatherCity("Челябинск", "", 55.16, 61.40),
        new WeatherCity("Красноярск", "", 56.01, 92.87),
        new WeatherCity("Самара", "", 53.20, 50.15),
        new WeatherCity("Уфа", "", 54.74, 55.97),
        new WeatherCity("Ростов-на-Дону", "", 47.23, 39.72),
        new WeatherCity("Омск", "", 54.99, 73.37),
        new WeatherCity("Краснодар", "", 45.04, 38.98),
        new WeatherCity("Пермь", "", 58.01, 56.25),
        new WeatherCity("Калининград", "", 54.71, 20.51),
        new WeatherCity("Владивосток", "", 43.12, 131.89),
        new WeatherCity("Петропавловск-Камчатский", "", 53.04, 158.65)
    ));

    final String name, area, key;
    final double latitude, longitude;

    WeatherCity(String name, String area, double latitude, double longitude) {
        this.name = name.trim();
        this.area = area.trim();
        if (this.name.isEmpty() || this.name.length() > 120 || this.area.length() > 200
            || !(latitude >= -90 && latitude <= 90) || !(longitude >= -180 && longitude <= 180)) {
            throw new IllegalArgumentException("Invalid weather city");
        }
        this.latitude = latitude;
        this.longitude = longitude;
        key = latitude + ":" + longitude;
    }

    boolean sameLocation(WeatherCity other) {
        return other != null && key.equals(other.key);
    }

    boolean isPreset() {
        for (WeatherCity city : PRESETS) if (sameLocation(city)) return true;
        return false;
    }

    String label() {
        return area.isEmpty() ? name : name + "   ·   " + area;
    }
}
