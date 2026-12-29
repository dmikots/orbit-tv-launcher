package tv.orbit.launcher;

/** Accessed only from the UI thread, including callbacks dispatched by the network worker. */
final class WeatherState {
    private static final long REFRESH = 30 * 60_000L;
    private static final long RETRY = 5 * 60_000L;
    private static final long MAX_AGE = 2 * 60 * 60_000L;
    private static final long FUTURE_TOLERANCE = 15 * 60_000L;

    private WeatherCity selected, pending;
    private long nextAttempt;
    private WeatherReading reading;
    private String cacheKey = "";
    private long fetchedAt;

    WeatherState(String saved) {
        String[] parts = saved.split(",", -1);
        if (parts.length == 6) {
            try {
                reading = WeatherReading.create(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]),
                    parts[3].equals("true"), Long.parseLong(parts[4]));
                fetchedAt = Long.parseLong(parts[5]);
                cacheKey = parts[0];
            } catch (NumberFormatException ignored) {
                reading = null;
            }
        }
    }

    void select(WeatherCity city) {
        if (selected == city || selected != null && selected.sameLocation(city)) return;
        selected = city;
        nextAttempt = 0;
    }

    WeatherCity begin(long now, long elapsed) {
        if (selected == null || pending != null || elapsed < nextAttempt) return null;
        if (current(selected, now) != null && fetchedAt <= now && now - fetchedAt < REFRESH) {
            return null;
        }
        pending = selected;
        return pending;
    }

    boolean finish(WeatherCity city, WeatherReading result, long now, long elapsed) {
        if (city == null || city != pending) return false;
        pending = null;
        if (!city.sameLocation(selected)) return false;
        boolean valid = usable(result, now);
        nextAttempt = elapsed + (valid ? REFRESH : RETRY);
        if (!valid) return false;
        reading = result;
        cacheKey = city.key;
        fetchedAt = now;
        return true;
    }

    boolean loading(WeatherCity city) {
        return city.sameLocation(pending);
    }

    WeatherReading current(WeatherCity city, long now) {
        return city.key.equals(cacheKey) && usable(reading, now) ? reading : null;
    }

    private static boolean usable(WeatherReading reading, long now) {
        return reading != null && reading.observedAt >= now - MAX_AGE
            && reading.observedAt <= now + FUTURE_TOLERANCE;
    }

    String encode() {
        if (reading == null) return "";
        return cacheKey + "," + reading.degrees + "," + reading.code + "," + reading.day
            + "," + reading.observedAt + "," + fetchedAt;
    }
}
