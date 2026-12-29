package tv.orbit.launcher;

/** Stable wallpaper IDs and the local Orbit screensaver settings. */
final class LoopScenes {
    static final int FIRST = 5;
    // Order is persisted by Layout. Keep deployed IDs in their original positions.
    private static final String[][] SCENES = {
        {"winter", "Альпы в сумерках"},
        {"aurora", "Полярная ночь"},
        {"coast", "Свет маяка"},
        {"garden", "Багряный Киото"},
        {"tokyo", "После дождя"},
        {"tuscany", "Долина Тосканы"},
        {"venice", "Вечер в Венеции"},
        {"bay", "Бухта Халонг"},
        {"humming", "Колибри"},
        {"lynx", "Лесная рысь"},
        {"elephants", "Саванна"},
        {"whale", "Тихий океан"},
        {"lavender", "Прованс"},
        {"train", "Горный экспресс"},
        {"mars", "Синие сумерки Марса"},
        {"saturn", "Кольца Сатурна"},
        {"namib", "Пустыня Намиб"},
        {"volcano", "Огненная река"},
        {"falls", "Дыхание водопада"},
        {"fire", "У камина"}
    };
    static final int COUNT = SCENES.length;
    static final int LAST = FIRST + COUNT - 1;
    static final int[] IDLE_MINUTES = {0, 1, 3, 5, 10};

    private LoopScenes() {}

    static boolean isVideo(int id) { return id >= FIRST && id <= LAST; }
    static String key(int id) { return SCENES[id - FIRST][0]; }
    static String name(int id) { return SCENES[id - FIRST][1]; }
    static int number(int id) { return id - FIRST + 1; }
    static int firstFor(int wallpaper) { return isVideo(wallpaper) ? wallpaper : FIRST; }
    static int next(int current) { return current >= FIRST && current < LAST ? current + 1 : FIRST; }

    static int pickerPosition(int current, int last, int x, int y) {
        return Math.max(0, Math.min(last, current + 5*x + y));
    }

    static int idleIndex(int minutes) {
        for (int i = 0; i < IDLE_MINUTES.length; i++) if (IDLE_MINUTES[i] == minutes) return i;
        return 0;
    }

    static long remaining(int minutes, long since, long now) {
        int delay = IDLE_MINUTES[idleIndex(minutes)];
        return delay == 0 ? -1 : Math.max(0, delay * 60_000L - Math.max(0, now - since));
    }
}
