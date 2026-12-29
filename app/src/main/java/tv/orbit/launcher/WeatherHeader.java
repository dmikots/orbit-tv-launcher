package tv.orbit.launcher;

/** Coordinates on the 960 × 540 stage, shared by every layout and preview. */
final class WeatherHeader {
    static final int NAV_START = 46, NAV_GAP = 9, MAX_TABS = 5, MORE_WIDTH = 20;
    static final int TIMER_RIGHT = 857, ICON = 20, GAP = 6;

    private static final int RIGHT_GAP = 12;

    final int left, cityWidth, conditionWidth;

    private WeatherHeader(int left, int cityWidth, int conditionWidth) {
        this.left = left;
        this.cityWidth = cityWidth;
        this.conditionWidth = conditionWidth;
    }

    static void fitTabs(int tabs, int[] widths, int[] readableWidths) {
        if (tabs <= 3) return;
        int visible = widths.length;
        int more = tabs > MAX_TABS ? MORE_WIDTH : 0;
        int timerMinLeft = TIMER_RIGHT - 34 - 72 - 92;
        int budget = timerMinLeft - NAV_START - visible * NAV_GAP - more - RIGHT_GAP - 116;
        int total = 0;
        for (int width : widths) total += width;
        while (total > budget) {
            int widest=0, spare=0, mostSpare=0;
            for (int i=0;i<visible;i++) {
                if (widths[i]>widths[widest]) widest=i;
                int extra=widths[i]-readableWidths[i];
                if (extra>spare) {
                    spare=extra;
                    mostSpare=i;
                }
            }
            if (spare>0) widths[mostSpare]--;
            else widths[widest]--;
            total--;
        }
    }

    static WeatherHeader fit(int left, int right, int temperature, int city, int condition) {
        int temperatureWidth = ICON + GAP + temperature;
        int available = right - RIGHT_GAP - left - temperatureWidth;
        if (available < 0) return null;
        int cityWidth = available >= GAP + 26 ? Math.min(city, available - GAP) : 0;
        int cityExtent = cityWidth > 0 ? GAP + cityWidth : 0;
        int conditionWidth = cityWidth > 0 && available - cityExtent >= GAP + condition ? condition : 0;
        int conditionExtent = conditionWidth > 0 ? GAP + conditionWidth : 0;
        return new WeatherHeader(right - RIGHT_GAP - temperatureWidth - cityExtent - conditionExtent,
            cityWidth, conditionWidth);
    }
}
