package tv.orbit.launcher;

import android.os.SystemClock;
import android.widget.ImageView;

/** Move one bitmap only. Never lay out or rebind controls during an ambient frame. */
final class ScenicMotion implements Runnable {
    private ImageView image;
    private String key;
    private boolean strong,visible,active,scheduled;
    private long elapsed,last;
    void begin() {visible=false;}
    void end() {if(!visible)clear();}
    void bind(ImageView target,String path,boolean deep) {
        if(target!=image || !path.equals(key) || deep!=strong) {
            clear();
            image=target; key=path; strong=deep;
        }
        visible=true;
        paint();
        if(!scheduled) waitForIdle();
    }
    void active(boolean show) {
        if(active==show)return;
        active=show; waitForIdle();
    }
    void clear() {
        if(image==null)return;
        image.removeCallbacks(this);
        image.setScaleX(1);image.setScaleY(1);image.setTranslationX(0);
        image=null; key=null; scheduled=false; elapsed=last=0;
    }
    void waitForIdle() {
        if(image==null)return;
        image.removeCallbacks(this);
        last=0;
        scheduled=active && image.postDelayed(this,2300);
    }
    private void paint() {
        float z=Drift.zoom(elapsed,strong);
        image.setScaleX(z); image.setScaleY(z);
        image.setTranslationX(Drift.pan(elapsed,strong)*image.getWidth());
    }
    public void run() {
        scheduled=false;
        if(!active || image==null || !image.isShown() || !image.hasWindowFocus())return;
        if(android.os.Build.VERSION.SDK_INT>=26 && !android.animation.ValueAnimator.areAnimatorsEnabled())return;
        long now=SystemClock.uptimeMillis();
        if(last>0)elapsed+=Math.min(100,now-last);
        last=now; paint();
        scheduled=image.postDelayed(this,50);
    }
}
