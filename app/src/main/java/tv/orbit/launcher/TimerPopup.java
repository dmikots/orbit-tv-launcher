package tv.orbit.launcher;

import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.hardware.display.DisplayManager;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Display;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** A short-lived window over the current screen. All lifecycle operations run on the main thread. */
final class TimerPopup {
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static final String WINDOW_TITLE="Orbit TV Timer";
    private static final int PANEL_WIDTH=590;
    private static final int RELEASE_GRACE_MS=500;
    private static AlertSound fallback;
    private static TimerPopup current;

    private final MainActivity host;
    private final long closesAt;
    private final long durationMillis;
    private final float scale;
    private final PopupView card;
    private final Button dismiss;
    private final TextView countdown;
    private final Runnable tick=this::update;
    private final Runnable finish=this::close;
    private final AlertSound alert=new AlertSound();
    private Dialog dialog;
    private WindowManager manager;
    private boolean closed, hadExternalFocus, added, timedOut;
    private int armedKey=KeyEvent.KEYCODE_UNKNOWN;

    private TimerPopup(Context context,MainActivity host,int minutes,int duration) {
        this.host=host;
        durationMillis=TimerState.popupSeconds(duration)*1000L;
        closesAt=SystemClock.elapsedRealtime()+durationMillis;
        DisplayMetrics display=context.getResources().getDisplayMetrics();
        scale=Math.min(display.widthPixels/960f,display.heightPixels/540f);
        card=new PopupView(context);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(px(28),px(14),px(17),px(14));
        card.setBackground(shape(0xff151b25,0xff242d39,14));
        card.setElevation(px(7));

        TimerRing ring=new TimerRing(context);
        LinearLayout.LayoutParams ringPosition=new LinearLayout.LayoutParams(px(73),px(73));
        ringPosition.rightMargin=px(28);
        card.addView(ring,ringPosition);

        LinearLayout labels=new LinearLayout(context);
        labels.setOrientation(LinearLayout.VERTICAL);
        TextView title=label(context,minutes>0?"Время вышло":"Проверка сигнала",minutes>0?32:28,Stage.FG,true);
        if(Build.VERSION.SDK_INT>=28)title.setAccessibilityHeading(true);
        if(minutes>0)title.setContentDescription("Время вышло. Таймер на "+minutes+" мин");
        labels.addView(title);
        countdown=label(context,"",20,Stage.SUB,false);
        LinearLayout.LayoutParams countdownPosition=new LinearLayout.LayoutParams(-2,-2);
        countdownPosition.topMargin=px(7);
        labels.addView(countdown,countdownPosition);
        card.addView(labels,new LinearLayout.LayoutParams(0,-2,1));

        dismiss=new Button(context);
        dismiss.setAllCaps(false);
        dismiss.setSingleLine(true);
        dismiss.setMinHeight(0);
        dismiss.setMinimumHeight(0);
        dismiss.setMinWidth(0);
        dismiss.setMinimumWidth(0);
        dismiss.setPadding(px(8),0,px(8),0);
        dismiss.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(22));
        dismiss.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
        dismiss.setStateListAnimator(null);
        if(Build.VERSION.SDK_INT>=26)dismiss.setDefaultFocusHighlightEnabled(false);
        StateListDrawable background=new StateListDrawable();
        background.addState(new int[]{android.R.attr.state_pressed},shape(0xffd0dbec,0xfff6f7fa,11));
        background.addState(new int[]{android.R.attr.state_focused},shape(0xfff6f7fa,0xfff6f7fa,11));
        background.addState(new int[0],shape(0xff253244,0xff506278,11));
        dismiss.setBackground(background);
        dismiss.setTextColor(new ColorStateList(new int[][]{{android.R.attr.state_pressed},
            {android.R.attr.state_focused},new int[0]},new int[]{Stage.BG,Stage.BG,Stage.FG}));
        dismiss.setOnClickListener(view->close());
        dismiss.setText("Закрыть");
        LinearLayout.LayoutParams dismissPosition=new LinearLayout.LayoutParams(px(143),px(50));
        dismissPosition.leftMargin=px(16);
        card.addView(dismiss,dismissPosition);
    }

    static void showInside(MainActivity activity,int minutes,int duration,boolean sound) {
        closeCurrent();
        activity.stopPress();
        TimerPopup popup=new TimerPopup(activity,activity,minutes,duration);
        Dialog dialog=new Dialog(activity);
        popup.dialog=dialog;
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(popup.card);
        dialog.setCanceledOnTouchOutside(false);
        dialog.setOnDismissListener(ignored->popup.close());
        dialog.setOnKeyListener((ignored,key,event)->popup.handle(event));
        Window window=dialog.getWindow();
        window.setTitle(WINDOW_TITLE);
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setDimAmount(.45f);
        window.setGravity(Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        WindowManager.LayoutParams params=window.getAttributes();
        params.y=popup.px(72);
        window.setAttributes(params);
        current=popup;
        dialog.show();
        window.setLayout(popup.px(PANEL_WIDTH),WindowManager.LayoutParams.WRAP_CONTENT);
        popup.start(sound);
    }

    static boolean showOutside(Context context,int minutes,int duration,boolean sound) {
        closeCurrent();
        int type=Build.VERSION.SDK_INT>=26?WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY:
            WindowManager.LayoutParams.TYPE_PHONE;
        try {
            Context windowContext=context.getApplicationContext();
            if(Build.VERSION.SDK_INT>=30) {
                DisplayManager displayManager=windowContext.getSystemService(DisplayManager.class);
                Display display=displayManager==null?null:displayManager.getDisplay(Display.DEFAULT_DISPLAY);
                if(display==null)return false;
                windowContext=windowContext.createDisplayContext(display).createWindowContext(type,null);
            }
            TimerPopup popup=new TimerPopup(windowContext,null,minutes,duration);
            popup.manager=windowContext.getSystemService(WindowManager.class);
            if(popup.manager==null)return false;
            WindowManager.LayoutParams params=new WindowManager.LayoutParams(popup.px(PANEL_WIDTH),
                WindowManager.LayoutParams.WRAP_CONTENT,type,WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
            params.setTitle(WINDOW_TITLE);
            params.gravity=Gravity.TOP|Gravity.CENTER_HORIZONTAL;
            params.y=popup.px(42);
            current=popup;
            popup.manager.addView(popup.card,params);
            popup.added=true;
            popup.start(sound);
            return true;
        } catch(RuntimeException denied) {
            android.util.Log.w("OrbitTimer","Overlay unavailable",denied);
            closeCurrent();
            return false;
        }
    }

    static void playWithoutWindow() {
        if(fallback!=null)fallback.stop();
        fallback=new AlertSound();
        fallback.start();
    }

    static void dismissInside(MainActivity activity) {
        if(current!=null && current.host==activity)current.close();
    }

    private static void closeCurrent() {
        if(current!=null)current.close();
        if(fallback!=null) {fallback.stop();fallback=null;}
    }

    private void start(boolean sound) {
        dismiss.requestFocus();
        update();
        if(sound && !closed)alert.start();
    }

    private void update() {
        MAIN.removeCallbacks(tick);
        if(closed)return;
        long now=SystemClock.elapsedRealtime();
        int seconds=TimerState.countdown(closesAt,now);
        if(seconds==0) {expire();return;}
        boolean interactive=host!=null || card.hasWindowFocus();
        dismiss.setVisibility(interactive?View.VISIBLE:View.INVISIBLE);
        if(interactive && !dismiss.isFocused())dismiss.requestFocus();
        countdown.setText("Закроется через "+seconds+" с");
        MAIN.postDelayed(tick,closesAt-now-(seconds-1)*1000L);
    }

    private boolean handle(KeyEvent event) {
        int key=event.getKeyCode();
        boolean escape=key==KeyEvent.KEYCODE_ESCAPE && (host==null || host.airMouseEnabled());
        if(!escape && key!=KeyEvent.KEYCODE_BACK && key!=KeyEvent.KEYCODE_DPAD_CENTER && key!=KeyEvent.KEYCODE_ENTER &&
            key!=KeyEvent.KEYCODE_NUMPAD_ENTER)return false;
        if(event.getAction()==KeyEvent.ACTION_DOWN && event.getRepeatCount()==0)armedKey=key;
        if(event.getAction()==KeyEvent.ACTION_UP) {
            boolean activate=armedKey==key && !event.isCanceled();
            armedKey=KeyEvent.KEYCODE_UNKNOWN;
            if(activate || timedOut)close();
        }
        return true;
    }

    private void expire() {
        if(timedOut)return;
        if(armedKey==KeyEvent.KEYCODE_UNKNOWN) {close();return;}
        timedOut=true;
        alert.stop();
        card.setAlpha(0f);
        card.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        MAIN.postDelayed(finish,RELEASE_GRACE_MS);
    }

    private void close() {
        if(closed)return;
        closed=true;
        MAIN.removeCallbacks(tick);
        MAIN.removeCallbacks(finish);
        alert.stop();
        if(current==this)current=null;
        if(dialog!=null)dialog.dismiss();
        if(added) {
            added=false;
            try {manager.removeViewImmediate(card);}
            catch(IllegalArgumentException alreadyRemoved) { }
        }
    }

    private int px(float units) {return Math.max(1,Math.round(units*scale));}

    private TextView label(Context context,String value,int size,int color,boolean bold) {
        TextView view=new TextView(context);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(size));
        view.setTextColor(color);
        view.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));
        view.setIncludeFontPadding(false);
        return view;
    }

    private GradientDrawable shape(int fill,int outline,int radius) {
        GradientDrawable background=new GradientDrawable();
        background.setColor(fill);
        background.setCornerRadius(px(radius));
        background.setStroke(px(1.2f),outline);
        return background;
    }

    private final class TimerRing extends View {
        private final Paint stroke=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF arc=new RectF();
        private final Drawable icon=new HomeRenderer.Mark("timer",Stage.FG);

        TimerRing(Context context) {
            super(context);
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(px(4.5f));
            stroke.setStrokeCap(Paint.Cap.ROUND);
        }

        @Override protected void onSizeChanged(int width,int height,int oldWidth,int oldHeight) {
            float inset=stroke.getStrokeWidth()/2+px(1);
            arc.set(inset,inset,width-inset,height-inset);
            int iconSize=px(31);
            int left=(width-iconSize)/2,top=(height-iconSize)/2;
            icon.setBounds(left,top,left+iconSize,top+iconSize);
        }

        @Override protected void onDraw(Canvas canvas) {
            long remaining=TimerState.remaining(closesAt,SystemClock.elapsedRealtime());
            stroke.setColor(0xff39414f);
            canvas.drawOval(arc,stroke);
            if(remaining>0) {
                stroke.setColor(0xffffb947);
                canvas.drawArc(arc,-90,360f*remaining/durationMillis,false,stroke);
            }
            icon.draw(canvas);
            if(remaining>0 && !timedOut && !closed && isShown())postInvalidateDelayed(33);
        }
    }

    private final class PopupView extends LinearLayout {
        private BackCallback back;

        PopupView(Context context) {super(context);}

        @Override public boolean dispatchKeyEvent(KeyEvent event) {
            return handle(event) || super.dispatchKeyEvent(event);
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if(host==null && Build.VERSION.SDK_INT>=33)back=BackCallback.register(this,TimerPopup.this::close);
        }

        @Override protected void onDetachedFromWindow() {
            if(back!=null) {back.unregister();back=null;}
            super.onDetachedFromWindow();
        }

        @Override public void onWindowFocusChanged(boolean focused) {
            super.onWindowFocusChanged(focused);
            if(host!=null)return;
            if(focused)hadExternalFocus=true;
            else if(hadExternalFocus) {MAIN.post(TimerPopup.this::close);return;}
            update();
        }
    }

    private static final class AlertSound {
        private ToneGenerator tone;
        private final Runnable secondTone=()->play(ToneGenerator.TONE_PROP_BEEP2,480);
        private final Runnable release=this::stop;

        void start() {
            try {
                tone=new ToneGenerator(AudioManager.STREAM_ALARM,80);
                play(ToneGenerator.TONE_PROP_ACK,220);
                MAIN.postDelayed(secondTone,440);
                MAIN.postDelayed(release,1100);
            } catch(RuntimeException unavailable) {stop();}
        }

        private void play(int pattern,int duration) {
            if(tone!=null)tone.startTone(pattern,duration);
        }

        void stop() {
            MAIN.removeCallbacks(secondTone);
            MAIN.removeCallbacks(release);
            if(tone!=null) {
                tone.stopTone();
                tone.release();
                tone=null;
            }
        }
    }

    @android.annotation.TargetApi(33)
    private static final class BackCallback {
        private final android.window.OnBackInvokedDispatcher dispatcher;
        private final android.window.OnBackInvokedCallback callback;

        private BackCallback(android.window.OnBackInvokedDispatcher dispatcher,Runnable dismiss) {
            this.dispatcher=dispatcher;
            callback=dismiss::run;
            dispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,callback);
        }

        static BackCallback register(View view,Runnable dismiss) {
            android.window.OnBackInvokedDispatcher dispatcher=view.findOnBackInvokedDispatcher();
            return dispatcher==null?null:new BackCallback(dispatcher,dismiss);
        }

        void unregister() {dispatcher.unregisterOnBackInvokedCallback(callback);}
    }
}
