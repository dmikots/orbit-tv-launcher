package tv.orbit.launcher;

import android.os.SystemClock;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONException;

final class WeatherController {
    interface SearchResult { void show(List<WeatherCity> cities); }

    private static final String CACHE = "weather.current";
    private final MainActivity host;
    private final WeatherState state;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private WeatherCity selected;
    private Boolean availabilityReported;
    private boolean closed;

    WeatherController(MainActivity host) {
        this.host = host;
        state = new WeatherState(host.prefs.getString(CACHE, ""));
    }

    void update(Layout layout) {
        if (closed) return;
        WeatherCity visible=layout.weatherEnabled?layout.weatherCity:null;
        if(visible!=selected && (visible==null || !visible.sameLocation(selected)))availabilityReported=null;
        selected=visible;
        state.select(visible);
        WeatherCity city = state.begin(System.currentTimeMillis(), SystemClock.elapsedRealtime());
        if (city != null) worker.execute(() -> {
            WeatherReading reading = null;
            try {
                reading = WeatherApi.current(city);
            } catch (IOException | JSONException ignored) {
                // The current reading stays visible until it expires.
            }
            WeatherReading result = reading;
            host.runOnUiThread(() -> {
                if (closed) return;
                boolean saved=state.finish(city,result,System.currentTimeMillis(),SystemClock.elapsedRealtime());
                if (saved) {
                    host.prefs.edit().putString(CACHE, state.encode()).apply();
                }
                if(city.sameLocation(selected) && OrbitMetrics.enabled(host)
                    && (availabilityReported==null || availabilityReported!=saved)) {
                    availabilityReported=saved;
                    OrbitMetrics.report(host,OrbitMetrics.Event.WEATHER_REFRESH,
                        saved?OrbitMetrics.Value.OUTCOME_AVAILABLE:OrbitMetrics.Value.OUTCOME_UNAVAILABLE);
                }
                host.draw();
            });
        });
    }

    WeatherReading current(WeatherCity city) {
        return state.current(city, System.currentTimeMillis());
    }

    boolean loading(WeatherCity city) {
        return state.loading(city);
    }

    void search(String query, SearchResult result) {
        if (closed) return;
        worker.execute(() -> {
            List<WeatherCity> cities = null;
            try {
                cities = WeatherApi.search(query);
            } catch (IOException | JSONException ignored) {
                // A failed request and an empty result have distinct messages.
            }
            List<WeatherCity> answer = cities;
            host.runOnUiThread(() -> {
                if (!closed) result.show(answer);
            });
        });
    }

    void close() {
        closed = true;
        worker.shutdownNow();
    }
}
