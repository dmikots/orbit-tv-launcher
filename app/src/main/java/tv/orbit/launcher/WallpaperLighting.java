package tv.orbit.launcher;

/** Wallpaper dimming and the short fade around screensaver captions. */
final class WallpaperLighting {
    static final long CAPTION_FADE_MS=320;
    private static final int[] HOME_ALPHA={10,54,97};

    private WallpaperLighting() {}

    static int homeDim(int level) { return HOME_ALPHA[level]<<24; }

    static float captionOpacity(long remainingMs) {
        return smooth(Math.max(0,Math.min(1,remainingMs/(float)CAPTION_FADE_MS)));
    }

    static float leftShadeOpacity(float x,float y) {
        float distanceFromCenter=2*y-1;
        float radius=(float)Math.sqrt(x*x+distanceFromCenter*distanceFromCenter);
        return 1f-smooth(Math.min(1,radius));
    }

    private static float smooth(float fraction) {
        return fraction*fraction*(3-2*fraction);
    }
}
