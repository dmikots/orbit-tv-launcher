package tv.orbit.launcher;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class WeatherApi {
    private static final int TIMEOUT = 3500;
    private static final int MAX_BYTES = 65536;

    static WeatherReading current(WeatherCity city) throws IOException, JSONException {
        return parseCurrent(get("https://api.open-meteo.com/v1/forecast?latitude=" + city.latitude
            + "&longitude=" + city.longitude
            + "&current=temperature_2m,weather_code,is_day&timeformat=unixtime&forecast_days=1"));
    }

    static List<WeatherCity> search(String query) throws IOException, JSONException {
        return parseCities(get("https://geocoding-api.open-meteo.com/v1/search?count=8&language=ru&name="
            + URLEncoder.encode(query, "UTF-8")));
    }

    static WeatherReading parseCurrent(String response) throws JSONException {
        JSONObject data = new JSONObject(response).getJSONObject("current");
        long seconds = data.getLong("time");
        int day = data.getInt("is_day");
        if (seconds <= 0 || seconds > Long.MAX_VALUE / 1000 || day < 0 || day > 1) {
            throw new JSONException("Invalid weather time");
        }
        return WeatherReading.create(data.getDouble("temperature_2m"), data.getInt("weather_code"),
            day == 1, seconds * 1000);
    }

    static List<WeatherCity> parseCities(String response) throws JSONException {
        JSONArray results = new JSONObject(response).optJSONArray("results");
        if (results == null) return Collections.emptyList();
        List<WeatherCity> cities = new ArrayList<>();
        for (int i = 0; i < Math.min(8, results.length()); i++) {
            JSONObject item = results.optJSONObject(i);
            if (item == null) continue;
            String name = item.optString("name", "");
            String region = item.optString("admin1", "");
            String country = item.optString("country", "");
            String area = region.isEmpty() || region.equals(name) ? country
                : country.isEmpty() ? region : region + ", " + country;
            try {
                cities.add(new WeatherCity(name, area, item.optDouble("latitude"), item.optDouble("longitude")));
            } catch (IllegalArgumentException ignored) {
                // Skip an individual result without a name or valid coordinates.
            }
        }
        return cities;
    }

    private static String get(String url) throws IOException {
        HttpsURLConnection connection = (HttpsURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(TIMEOUT);
        connection.setReadTimeout(TIMEOUT);
        connection.setInstanceFollowRedirects(false);
        try {
            if (connection.getResponseCode() != HttpsURLConnection.HTTP_OK) {
                throw new IOException("Weather service unavailable");
            }
            try (InputStream input = connection.getInputStream()) {
                ByteArrayOutputStream data = new ByteArrayOutputStream();
                byte[] buffer = new byte[4096];
                for (int count; (count = input.read(buffer)) != -1;) {
                    if (data.size() + count > MAX_BYTES) throw new IOException("Weather response is too large");
                    data.write(buffer, 0, count);
                }
                return new String(data.toByteArray(), StandardCharsets.UTF_8);
            }
        } finally {
            connection.disconnect();
        }
    }
}
