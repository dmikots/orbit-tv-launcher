package tv.orbit.launcher;

public final class WeatherTest {
    private static final long NOW = 1_798_500_000_000L;
    private static final WeatherCity OMSK = new WeatherCity("Омск", "", 54.99, 73.37);
    private static final WeatherCity LONG_NAME = new WeatherCity(
        "Петропавловск-Камчатский", "Камчатский край", 53.04, 158.65);

    public static void main(String[] args) {
        olderLayoutKeepsItsSettings();
        layoutRoundTripsCityAndSwitches();
        onlyTheCurrentCityCanPublishWeather();
        refreshKeepsValidCacheWhenOffline();
        staleOrInvalidReadingsAreHidden();
        codesAndTemperaturesStayRecognizable();
        longCityLeavesSpaceForTheClockAndTimer();
        System.out.println("WeatherTest passed");
    }

    private static void olderLayoutKeepsItsSettings() {
        String old = "v2:1:14:true5:false4:true5:false1:01:11:11:11:11:01:01:01:01:01:01:04:true4:true5:false4:true4:true5:false0:"
            + "1:54:home6:search3:all5:timer8:settings1:34:apps6:inputs3:mix1:40:0:0:3:all1:01:01:01:00:0:4:true4:true1:01:01:01:0"
            + "1:34:apps6:inputs3:mix1:40:6:search0:3:all1:01:01:01:00:0:4:true4:true1:01:01:01:01:33:mix4:apps6:inputs1:40:0:0:"
            + "3:all1:01:01:01:00:0:4:true4:true1:01:01:01:01:01:01:01:3";
        Layout restored = Layout.decode(old);
        assert restored.mode == 1;
        assert restored.here().slots.get(1).equals("search");
        assert restored.screensaverMinutes == 3;
        assert !restored.clock;
        assert restored.weatherEnabled && restored.airMouse;
        assert restored.weatherCity.name.equals("Москва");
    }

    private static void layoutRoundTripsCityAndSwitches() {
        Layout layout = new Layout();
        layout.airMouse = false;
        layout.weatherEnabled = false;
        layout.weatherCity = LONG_NAME;
        Layout restored = layout.copy();
        assert !restored.airMouse && !restored.weatherEnabled;
        assert restored.weatherCity.name.equals("Петропавловск-Камчатский");
        assert restored.weatherCity.area.equals("Камчатский край");
        assert restored.weatherCity.latitude == 53.04;
        assert restored.weatherCity.longitude == 158.65;
    }

    private static void onlyTheCurrentCityCanPublishWeather() {
        WeatherState state = new WeatherState("");
        state.select(WeatherCity.MOSCOW);
        WeatherCity initial = state.begin(NOW, 0);
        assert initial == WeatherCity.MOSCOW;
        state.select(OMSK);
        assert state.begin(NOW, 1) == null;
        assert !state.finish(initial, sample(NOW), NOW, 2);
        assert state.current(OMSK, NOW) == null;
        WeatherCity request = state.begin(NOW, 3);
        assert request == OMSK;
        assert state.finish(request, sample(NOW), NOW, 4);
        assert state.current(OMSK, NOW).temperature().equals("−6°");
        assert state.current(WeatherCity.MOSCOW, NOW) == null;
        state.select(null);
        assert state.begin(NOW, 4_000_000) == null;
    }

    private static void refreshKeepsValidCacheWhenOffline() {
        WeatherState state = new WeatherState("");
        state.select(OMSK);
        assert state.finish(state.begin(NOW, 0), sample(NOW), NOW, 0);
        assert state.begin(NOW + 1_799_999, 1_799_999) == null;
        WeatherState restored = new WeatherState(state.encode());
        restored.select(OMSK);
        assert restored.current(OMSK, NOW + 100).temperature().equals("−6°");
        assert restored.begin(NOW + 100, 0) == null;
        WeatherCity refresh = restored.begin(NOW + 1_800_000, 1_800_000);
        assert refresh == OMSK;
        assert !restored.finish(refresh, null, NOW + 1_800_100, 1_800_100);
        assert restored.current(OMSK, NOW + 1_800_100) != null;
        assert restored.begin(NOW + 1_900_000, 1_900_000) == null;
        assert restored.begin(NOW + 2_100_100, 2_100_100) == OMSK;
    }

    private static void staleOrInvalidReadingsAreHidden() {
        WeatherState state = new WeatherState("");
        state.select(OMSK);
        assert !state.finish(state.begin(NOW, 0), sample(NOW - 7_200_001), NOW, 0);
        assert state.current(OMSK, NOW) == null;
        assert state.finish(state.begin(NOW, 300_000), sample(NOW), NOW, 300_000);
        assert state.current(OMSK, NOW + 7_200_001) == null;
        assert state.current(OMSK, NOW - 3_600_000) == null;
        assert new WeatherState("corrupt").current(OMSK, NOW) == null;
        assert WeatherReading.create(Double.NaN, 0, true, NOW) == null;
        assert WeatherReading.create(0, 0, true, 0) == null;
    }

    private static void codesAndTemperaturesStayRecognizable() {
        assert sample(NOW).type == WeatherReading.Type.CLOUD;
        assert sample(NOW).type.label.equals("Пасмурно");
        assert WeatherReading.create(1.7, 0, false, NOW).temperature().equals("+2°");
        assert WeatherReading.create(0, 0, false, NOW).type == WeatherReading.Type.NIGHT;
        assert WeatherReading.create(0, 66, true, NOW).type == WeatherReading.Type.ICE;
        assert WeatherReading.create(0, 86, true, NOW).type == WeatherReading.Type.SNOW;
        assert WeatherReading.create(0, 97, true, NOW).type == WeatherReading.Type.STORM;
        assert WeatherReading.create(0, 183, true, NOW).temperature().equals("0°");
    }

    private static void longCityLeavesSpaceForTheClockAndTimer() {
        int[] tabs = {109, 84, 138, 128};
        WeatherHeader.fitTabs(4,tabs,new int[]{89,71,120,107});
        assert tabs[2] >= 120;
        int navEnd = 46 + 4 * 9 + tabs[0] + tabs[1] + tabs[2] + tabs[3];
        WeatherHeader full = WeatherHeader.fit(navEnd, 823, 43, 210, 140);
        assert full != null && full.cityWidth >= 100;
        WeatherHeader tight = WeatherHeader.fit(navEnd, 659, 55, 210, 140);
        assert tight != null && tight.cityWidth >= 26 && tight.cityWidth < 210;
        assert tight.conditionWidth == 0;
        assert tight.left >= navEnd;
        WeatherHeader straightforward = WeatherHeader.fit(463, 659, 31, 43, 72);
        assert straightforward != null && straightforward.cityWidth == 43;
        assert straightforward.conditionWidth == 72;
        assert WeatherHeader.fit(620, 659, 43, 100, 40) == null;
        int[] five = {115,83,147,142,120};
        WeatherHeader.fitTabs(5,five,new int[]{90,68,109,98,68});
        int fiveEnd = 46 + 5 * 9 + five[0] + five[1] + five[2] + five[3] + five[4];
        assert five[2] >= 109 && five[3] >= 98;
        assert WeatherHeader.fit(fiveEnd,659,43,210,140) != null;
    }

    private static WeatherReading sample(long time) {
        return WeatherReading.create(-5.9, 3, true, time);
    }
}
