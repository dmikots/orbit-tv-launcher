package tv.orbit.launcher;

final class WeatherReading {
    enum Type {
        SUN("Ясно"), NIGHT("Ясно"), PARTLY("Переменная облачность"),
        PARTLY_NIGHT("Переменная облачность"), CLOUD("Пасмурно"),
        FOG("Туман"), DRIZZLE("Морось"), RAIN("Дождь"), SHOWERS("Ливень"),
        ICE("Ледяные осадки"), SNOW("Снег"), STORM("Гроза"), UNKNOWN("");

        final String label;
        Type(String label) { this.label = label; }
    }

    final int degrees, code;
    final boolean day;
    final long observedAt;
    final Type type;

    private WeatherReading(int degrees, int code, boolean day, long observedAt) {
        this.degrees = degrees;
        this.code = code;
        this.day = day;
        this.observedAt = observedAt;
        type = type(code, day);
    }

    static WeatherReading create(double degrees, int code, boolean day, long observedAt) {
        if (!(degrees >= -100 && degrees <= 70) || observedAt <= 0) return null;
        return new WeatherReading((int) Math.round(degrees), code, day, observedAt);
    }

    String temperature() {
        if (degrees < 0) return "−" + (-degrees) + "°";
        return degrees == 0 ? "0°" : "+" + degrees + "°";
    }

    private static Type type(int code, boolean day) {
        switch (code) {
            case 0: return day ? Type.SUN : Type.NIGHT;
            case 1: case 2: return day ? Type.PARTLY : Type.PARTLY_NIGHT;
            case 3: return Type.CLOUD;
            case 45: case 48: return Type.FOG;
            case 51: case 53: case 55: return Type.DRIZZLE;
            case 56: case 57: case 66: case 67: return Type.ICE;
            case 61: case 63: case 65: return Type.RAIN;
            case 80: case 81: case 82: return Type.SHOWERS;
            case 71: case 73: case 75: case 77: case 85: case 86: return Type.SNOW;
            case 95: case 96: case 97: case 99: return Type.STORM;
            default: return Type.UNKNOWN;
        }
    }
}
