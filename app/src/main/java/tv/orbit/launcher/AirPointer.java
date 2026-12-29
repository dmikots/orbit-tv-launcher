package tv.orbit.launcher;

import java.util.Objects;

/** Input state uses logical targets so relayout cannot retarget an armed click. */
final class AirPointer {
    private String hovered, pressed;
    private float lastX = Float.NaN, lastY = Float.NaN, wheelDelta;
    private boolean held, horizontal;

    String hovered() { return hovered; }
    float x() { return lastX; }
    float y() { return lastY; }
    boolean hover(String target, float x, float y) {
        if (x==lastX && y==lastY) return false;
        lastX=x;
        lastY=y;
        if (Objects.equals(target,hovered)) return false;
        hovered=target;
        return true;
    }
    boolean clearHover() {
        boolean changed=hovered!=null;
        hovered=null;
        return changed;
    }
    void resetWheel() { wheelDelta=0; }
    void press(String target) { pressed=target; held=false; }
    void movePress(String target) { if (!Objects.equals(pressed,target)) pressed=null; }
    boolean hold(String target) {
        movePress(target);
        if (pressed==null || held) return false;
        held=true;
        return true;
    }
    boolean release(String target) {
        boolean click=pressed!=null && pressed.equals(target) && !held;
        press(null);
        return click;
    }
    int wheel(float delta, boolean across) {
        if (horizontal!=across || Math.signum(wheelDelta)!=Math.signum(delta)) wheelDelta=0;
        horizontal=across;
        wheelDelta+=delta;
        int steps=(int)wheelDelta;
        wheelDelta-=steps;
        return Math.max(-3,Math.min(3,steps));
    }
}
