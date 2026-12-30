package tv.orbit.launcher.data;

import java.util.concurrent.TimeUnit;

/** Orbit only filters its own shelf. The publisher owns the record and its timestamp. */
public enum WatchNextPeriod {
    NEVER(0, "Не скрывать"), DAY(1, "1 день"), THREE_DAYS(3, "3 дня"),
    WEEK(7, "7 дней"), TWO_WEEKS(14, "14 дней"), MONTH(30, "30 дней"), QUARTER(90, "90 дней");

    public final int days;
    public final String label;

    WatchNextPeriod(int days, String label) {
        this.days = days;
        this.label = label;
    }

    public static WatchNextPeriod fromDays(int days) {
        for (WatchNextPeriod value : values()) if (value.days == days) return value;
        return NEVER;
    }

    /** Zero means expired. Missing or invalid dates cannot prove that a card is old. */
    public long remaining(long lastEngagement, long now) {
        if (this == NEVER || lastEngagement <= 0 || lastEngagement > now) return Long.MAX_VALUE;
        return Math.max(0, TimeUnit.DAYS.toMillis(days) - (now - lastEngagement));
    }
}
