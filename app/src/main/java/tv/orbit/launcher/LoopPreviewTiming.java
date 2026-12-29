package tv.orbit.launcher;

/** Delays decoder startup during picker navigation without delaying the selected poster. */
final class LoopPreviewTiming {
    private static final long PREVIEW_WAIT_MS = 240;
    private int scene = -1;
    private long readyAt;

    int scene() { return scene; }

    boolean select(int id, boolean picker, long now) {
        boolean changed = scene != id;
        if (changed || !picker) readyAt = now + (picker ? PREVIEW_WAIT_MS : 0);
        scene = id;
        return changed;
    }

    long remaining(long now) { return Math.max(0, readyAt - now); }

    void clear() {
        scene = -1;
        readyAt = 0;
    }
}
