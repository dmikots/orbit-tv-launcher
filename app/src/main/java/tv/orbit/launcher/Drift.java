package tv.orbit.launcher;

/** Normalized crop. Both curves have zero velocity at each change of direction. */
final class Drift {
    static float zoom(long t,boolean strong) {
        return 1.0f+(strong?.042f:.022f)+(strong?.027f:.014f)*(float)(1-Math.cos(t*Math.PI/22500));
    }
    static float pan(long t,boolean strong) {
        return (strong?.017f:.008f)*(float)Math.sin(t*Math.PI/17400);
    }
}
