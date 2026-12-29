package tv.orbit.launcher;

import android.os.Build;
import android.view.PointerIcon;
import android.view.View;

/** Uses Android's pointer icon for a single cursor inside the current Orbit window. */
final class RemoteCursor {
    private static final long IDLE_MS=4000;
    private static final float WAKE_DISTANCE=6f;
    private final View view;
    private final Runnable onHide;
    private final AirCursor cursor=new AirCursor();
    private final Runnable idle=this::hide;
    private PointerIcon pointerIcon;

    RemoteCursor(View view,Runnable onHide) {
        this.view=view;
        this.onHide=onHide;
        icon(false);
    }
    boolean move(float x,float y,float scale) {
        boolean wasVisible=cursor.visible();
        if(!cursor.move(x,y,Math.max(1f,WAKE_DISTANCE*scale)))return false;
        showIcon(wasVisible);
        return true;
    }
    void show(float x,float y) {
        boolean wasVisible=cursor.visible();
        cursor.show(x,y);
        showIcon(wasVisible);
    }
    private void showIcon(boolean wasVisible) {
        if(!wasVisible)icon(true);
        view.removeCallbacks(idle);
        view.postDelayed(idle,IDLE_MS);
    }
    void hide() {
        view.removeCallbacks(idle);
        if(!cursor.visible())return;
        cursor.hide();
        icon(false);
        onHide.run();
    }
    private void icon(boolean visible) {
        if(Build.VERSION.SDK_INT>=24) {
            pointerIcon=PointerIcon.getSystemIcon(view.getContext(),visible?PointerIcon.TYPE_ARROW:PointerIcon.TYPE_NULL);
            view.setPointerIcon(pointerIcon);
        }
    }
    PointerIcon icon() { return pointerIcon; }
}
