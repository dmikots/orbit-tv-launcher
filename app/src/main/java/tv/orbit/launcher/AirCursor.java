package tv.orbit.launcher;

/** A hidden cursor wakes only after meaningful movement from its last visible position. */
final class AirCursor {
    private float x=Float.NaN,y=Float.NaN;
    private boolean visible;

    boolean visible() { return visible; }
    boolean move(float x,float y,float threshold) {
        float dx=x-this.x, dy=y-this.y;
        if(!visible && dx*dx+dy*dy<threshold*threshold)return false;
        show(x,y);
        return true;
    }
    void show(float x,float y) { this.x=x;this.y=y;visible=true; }
    void hide() { visible=false; }
}
