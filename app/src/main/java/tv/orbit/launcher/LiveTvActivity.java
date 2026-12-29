package tv.orbit.launcher;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.ComponentName;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.PointerIcon;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import com.google.zxing.WriterException;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class LiveTvActivity extends Activity implements LiveStreamPlayer.Listener {
    static final String AIR_MOUSE = "airMouse";
    static final String LARGE_TEXT = "largeText";
    static final String CELL_TRANSPARENCY = "channelTransparency";
    private static final int LIGHT = CellAppearance.CHANNEL_TEXT, MUTED = CellAppearance.CHANNEL_NOTE, AQUA = CellAppearance.CHANNEL_ACCENT;
    private static final int SURFACE = CellAppearance.CHANNEL, INK = 0xff0c2123;
    private static final long OVERLAY_MS = 4500;
    private static final long GUIDE_TICK_MS = 10_000;
    private List<LiveChannels.Channel> channels;
    private final Map<String, Intent> websiteHandlers = new HashMap<>();
    private float scale, readable;
    private boolean airMouse, active, watching, started, error, waiting, revealGesture;
    private boolean countedAttempt, countedFirstFrame;
    private int returnChannel, playing, videoWidth, videoHeight;
    private boolean returningFromWebsite, confirmCard;
    private int channelTransparency;
    private RemoteCursor cursor;
    private FrameLayout root, video, websiteSheet;
    private LinearLayout controls, status;
    private LiveTvDirectory directory;
    private LiveGuide guide;
    private SurfaceView surface;
    private View shutter;
    private ProgressBar spinner;
    private Button retry;
    private TextView playingTitle, message;
    private LiveStreamPlayer stream;
    private final Runnable hideControls = () -> controls.setVisibility(View.GONE);
    private final Runnable guideTick = new Runnable() {
        @Override public void run() {
            updateGuide();
            if (active && !watching) root.postDelayed(this, GUIDE_TICK_MS);
        }
    };

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        channels = LiveChannels.read(this);
        airMouse = getIntent().getBooleanExtra(AIR_MOUSE, true);
        channelTransparency=CellAppearance.normalized(getIntent().getIntExtra(CELL_TRANSPARENCY,CellAppearance.DEFAULT));
        DisplayMetrics display = getResources().getDisplayMetrics();
        scale = Math.min(display.widthPixels / 960f, display.heightPixels / 540f);
        readable = getIntent().getBooleanExtra(LARGE_TEXT, false) ? 1.12f : 1f;
        if (saved != null) {
            returnChannel = saved.getInt("selected");
        }
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE |
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        root = new FrameLayout(this) {
            @Override public PointerIcon onResolvePointerIcon(MotionEvent event,int pointerIndex) {
                if(cursor!=null && event.isFromSource(InputDevice.SOURCE_MOUSE))return cursor.icon();
                return super.onResolvePointerIcon(event,pointerIndex);
            }
        };
        cursor = new RemoteCursor(root, () -> {
            if (directory != null) directory.clearHover();
        });
        stream = new LiveStreamPlayer(this, this);
        guide = new LiveGuide(this::runOnUiThread, this::updateGuide);
        directory = new LiveTvDirectory(this, channels, guide, scale, readable, channelTransparency,
            this::websiteLabel, this::openChannel, this::finish);
        root.addView(directory, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
        directory.select(returnChannel, true);
        if (saved != null) {
            if (saved.getBoolean("program")) directory.showProgram();
            else if (saved.getBoolean("websiteQr") && !channels.isEmpty()) {
                LiveChannels.Channel channel = channels.get(directory.selected());
                if (channel.website != null) showWebsiteQr(channel);
            }
        }
    }

    private void updateGuide() {
        if (active && !watching && directory != null && !isDestroyed()) directory.refresh();
    }

    private void createPlayer() {
        video = new FrameLayout(this);
        video.setBackgroundColor(Color.BLACK);
        video.setVisibility(View.GONE);
        video.setFocusableInTouchMode(true);
        root.addView(video, new FrameLayout.LayoutParams(-1, -1));
        surface = new SurfaceView(this);
        surface.getHolder().addCallback(new SurfaceHolder.Callback() {
            @Override public void surfaceCreated(SurfaceHolder holder) { connect(); }
            @Override public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {}
            @Override public void surfaceDestroyed(SurfaceHolder holder) {
                stream.stop();
                started = false;
                if (watching && !error) showLoading(true);
            }
        });
        video.addView(surface, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        video.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> sizeSurface());
        shutter = new View(this);
        shutter.setBackgroundColor(Color.BLACK);
        video.addView(shutter, new FrameLayout.LayoutParams(-1, -1));
        createControls();
        createStatus();
    }

    private void createControls() {
        controls = line();
        controls.setPadding(px(14), px(10), px(14), px(10));
        controls.setBackground(shape(0xf0121c28, 0xff33485a, 13));
        FrameLayout.LayoutParams bar = new FrameLayout.LayoutParams(-1, px(70), Gravity.BOTTOM);
        bar.setMargins(px(44), 0, px(44), px(36));
        video.addView(controls, bar);
        Button directoryButton = button("← К списку", 17, this::closeChannel);
        directoryButton.setFocusable(false);
        controls.addView(directoryButton, new LinearLayout.LayoutParams(px(136), -1));
        playingTitle = label("", 24, LIGHT, true);
        playingTitle.setSingleLine(true);
        playingTitle.setEllipsize(TextUtils.TruncateAt.END);
        playingTitle.setPadding(px(19), 0, px(15), 0);
        controls.addView(playingTitle, new LinearLayout.LayoutParams(0, -2, 1));
        Button previous = button("‹", 29, () -> switchChannel(-1));
        previous.setContentDescription("Предыдущий канал");
        Button next = button("›", 29, () -> switchChannel(1));
        next.setContentDescription("Следующий канал");
        addChannelButton(previous);
        addChannelButton(next);
    }

    private void addChannelButton(Button button) {
        button.setFocusable(false);
        int sources = 0;
        for (LiveChannels.Channel channel : channels) if (channel.stream != null && ++sources == 2) break;
        button.setVisibility(sources > 1 ? View.VISIBLE : View.GONE);
        LinearLayout.LayoutParams box = new LinearLayout.LayoutParams(px(60), -1);
        box.leftMargin = px(8);
        controls.addView(button, box);
    }

    private void createStatus() {
        status = column();
        status.setGravity(Gravity.CENTER_HORIZONTAL);
        status.setPadding(px(24), px(25), px(24), px(25));
        status.setBackground(shape(0xf0111d2b, 0xff34495d, 15));
        video.addView(status, new FrameLayout.LayoutParams(px(490), -2, Gravity.CENTER));
        spinner = new ProgressBar(this);
        LinearLayout.LayoutParams spinnerBox = new LinearLayout.LayoutParams(px(34), px(34));
        spinnerBox.bottomMargin = px(15);
        status.addView(spinner, spinnerBox);
        message = label("", 22, LIGHT, true);
        message.setGravity(Gravity.CENTER);
        message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        status.addView(message, new LinearLayout.LayoutParams(-1, -2));
        retry = button("Повторить", 19, this::retry);
        LinearLayout.LayoutParams retryBox = new LinearLayout.LayoutParams(px(176), px(46));
        retryBox.topMargin = px(17);
        status.addView(retry, retryBox);
    }

    private void openChannel(int index) {
        directory.select(index, true);
        returnChannel = index;
        LiveChannels.Channel channel = channels.get(index);
        if (channel.website != null) {
            openWebsite(channel);
            return;
        }
        if (video == null) createPlayer();
        watching = true;
        cursor.hide();
        root.removeCallbacks(guideTick);
        directory.setVisibility(View.GONE);
        selectChannel(index);
        video.setVisibility(View.VISIBLE);
        video.requestFocus();
    }

    private String websiteLabel(String website) {
        if (!websiteHandlers.containsKey(website)) websiteHandlers.put(website, findHandler(website));
        return websiteHandlers.get(website) == null ? "На телефоне · QR" : "Сайт вещателя ↗";
    }

    private Intent findHandler(String website) {
        Intent view = new Intent(Intent.ACTION_VIEW, Uri.parse(website)).addCategory(Intent.CATEGORY_BROWSABLE);
        PackageManager manager = getPackageManager();
        ResolveInfo resolved = manager.resolveActivity(view, PackageManager.MATCH_DEFAULT_ONLY);
        List<ResolveInfo> matches = manager.queryIntentActivities(view, PackageManager.MATCH_DEFAULT_ONLY);
        ActivityInfo first = null;
        for (ResolveInfo match : matches) {
            ActivityInfo candidate = match.activityInfo;
            // Android TV may route web links to a system activity that only shows an error.
            if (candidate == null || !candidate.exported || !candidate.enabled
                    || "com.android.tv.frameworkpackagestubs".equals(candidate.packageName)) continue;
            if (resolved != null && resolved.activityInfo != null
                    && candidate.name.equals(resolved.activityInfo.name)
                    && candidate.packageName.equals(resolved.activityInfo.packageName)) return view;
            if (first == null) first = candidate;
        }
        return first == null ? null : view.setComponent(new ComponentName(first.packageName, first.name));
    }

    private void openWebsite(LiveChannels.Channel channel) {
        Intent handler = findHandler(channel.website);
        if (handler == null) {
            websiteHandlers.put(channel.website, null);
            showWebsiteQr(channel);
            return;
        }
        try {
            returningFromWebsite = true;
            startActivity(handler);
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            returningFromWebsite = false;
            websiteHandlers.put(channel.website, null);
            showWebsiteQr(channel);
        }
    }

    private void showWebsiteQr(LiveChannels.Channel channel) {
        Bitmap code;
        try {
            code = QrImage.encode(channel.website, 384);
        } catch (WriterException unavailable) {
            Toast.makeText(this, "Не удалось показать QR-код", Toast.LENGTH_SHORT).show();
            return;
        }
        cursor.hide();
        directory.setVisibility(View.GONE);
        websiteSheet = new FrameLayout(this);
        websiteSheet.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{CellAppearance.CHANNEL_TOP, CellAppearance.CHANNEL_CENTER, CellAppearance.CHANNEL_BOTTOM}));
        root.addView(websiteSheet, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout content = line();
        content.setPadding(px(30), px(29), px(30), px(29));
        content.setBackground(shape(0xff172332, 0xff344a5d, 15));
        websiteSheet.addView(content, new FrameLayout.LayoutParams(px(796), -2, Gravity.CENTER));
        LinearLayout details = column();
        LinearLayout.LayoutParams detailsBox = new LinearLayout.LayoutParams(0, -2, 1);
        detailsBox.rightMargin = px(35);
        content.addView(details, detailsBox);
        TextView title = label(channel.title, 38, LIGHT, true);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        if (Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
        details.addView(title);
        TextView domain = label(Uri.parse(channel.website).getHost(), 22, AQUA, true);
        domain.setPadding(0, px(10), 0, px(17));
        details.addView(domain);
        details.addView(label("Наведите камеру телефона, чтобы открыть сайт вещателя", 22, MUTED, false));
        Button back = button("← Назад", 19, this::closeWebsiteQr);
        LinearLayout.LayoutParams backBox = new LinearLayout.LayoutParams(px(151), px(49));
        backBox.topMargin = px(27);
        details.addView(back, backBox);

        ImageView qr = new ImageView(this);
        BitmapDrawable bitmap = new BitmapDrawable(getResources(), code);
        bitmap.setFilterBitmap(false);
        qr.setImageDrawable(bitmap);
        qr.setScaleType(ImageView.ScaleType.FIT_CENTER);
        qr.setBackgroundColor(Color.WHITE);
        qr.setContentDescription("QR-код сайта «" + channel.title + "»");
        content.addView(qr, new LinearLayout.LayoutParams(px(248), px(248)));
        back.requestFocus();
    }

    private void closeWebsiteQr() {
        cursor.hide();
        root.removeView(websiteSheet);
        websiteSheet = null;
        directory.setVisibility(View.VISIBLE);
        directory.select(returnChannel, true);
    }

    private void closeChannel() {
        finishAttempt();
        watching = false;
        stream.stop();
        started = false;
        root.removeCallbacks(hideControls);
        video.setVisibility(View.GONE);
        directory.setVisibility(View.VISIBLE);
        directory.select(returnChannel, true);
        root.post(guideTick);
    }

    private void selectChannel(int index) {
        finishAttempt();
        stream.stop();
        playing = index;
        error = started = false;
        videoWidth = videoHeight = 0;
        playingTitle.setText(number(index) + "  " + channels.get(index).title);
        countedAttempt = true;
        countedFirstFrame = false;
        OrbitMetrics.report(this, OrbitMetrics.Event.LIVE_START);
        showLoading(true);
        connect();
    }

    private void retry() {
        video.requestFocus();
        selectChannel(playing);
    }

    private void switchChannel(int direction) {
        int count = channels.size();
        if (count < 2) return;
        for (int step = 1; step < count; step++) {
            int index = (playing + direction * step + count) % count;
            if (channels.get(index).stream == null) continue;
            video.requestFocus();
            selectChannel(index);
            return;
        }
    }

    private void connect() {
        if (!watching || !active || started || error || !surface.getHolder().getSurface().isValid()) return;
        started = true;
        stream.start(channels.get(playing), surface.getHolder());
    }

    @Override public void videoSize(int width, int height) {
        videoWidth = width;
        videoHeight = height;
        sizeSurface();
    }

    private void sizeSurface() {
        if (videoWidth == 0 || videoHeight == 0 || video.getWidth() == 0 || video.getHeight() == 0) return;
        float factor = Math.min((float) video.getWidth() / videoWidth, (float) video.getHeight() / videoHeight);
        int width = Math.round(videoWidth * factor), height = Math.round(videoHeight * factor);
        FrameLayout.LayoutParams size = (FrameLayout.LayoutParams) surface.getLayoutParams();
        if (size.width != width || size.height != height) {
            size.width = width;
            size.height = height;
            surface.setLayoutParams(size);
        }
    }

    @Override public void buffering(boolean buffering) {
        if (buffering) showLoading(false);
        else showPicture();
    }

    @Override public void rendered() {
        if (countedAttempt && !countedFirstFrame) {
            countedFirstFrame = true;
            OrbitMetrics.report(this, OrbitMetrics.Event.LIVE_FIRST_FRAME);
        }
        showPicture();
    }

    private void showPicture() {
        waiting = false;
        status.setVisibility(View.GONE);
        shutter.setVisibility(View.GONE);
        showControls();
    }

    private void showLoading(boolean initial) {
        waiting = true;
        if (initial) shutter.setVisibility(View.VISIBLE);
        spinner.setVisibility(View.VISIBLE);
        retry.setVisibility(View.GONE);
        message.setText(initial ? "Подключаем эфир…" : "Восстанавливаем эфир…");
        status.setVisibility(View.VISIBLE);
        showControls();
    }

    @Override public void failed(LiveStreamPlayer.Failure reason) {
        if (countedAttempt) {
            OrbitMetrics.Value outcome;
            switch (reason) {
                case TIMEOUT: outcome = OrbitMetrics.Value.OUTCOME_TIMEOUT; break;
                case SOURCE: outcome = OrbitMetrics.Value.OUTCOME_SOURCE; break;
                default: outcome = OrbitMetrics.Value.OUTCOME_PLAYER; break;
            }
            OrbitMetrics.report(this, OrbitMetrics.Event.LIVE_ERROR, outcome);
        }
        error = true;
        started = waiting = false;
        shutter.setVisibility(View.VISIBLE);
        spinner.setVisibility(View.GONE);
        message.setText("Не удалось открыть эфир");
        retry.setVisibility(View.VISIBLE);
        status.setVisibility(View.VISIBLE);
        retry.requestFocus();
        showControls();
    }

    private void showControls() {
        controls.setVisibility(View.VISIBLE);
        root.removeCallbacks(hideControls);
        if (!waiting && !error) root.postDelayed(hideControls, OVERLAY_MS);
    }

    @Override protected void onResume() {
        super.onResume();
        OrbitMetrics.resume(this);
        active = true;
        if (watching) connect();
        else {
            websiteHandlers.clear();
            directory.refreshWebsiteLabels();
            if (returningFromWebsite) {
                returningFromWebsite = false;
                directory.select(returnChannel, true);
            }
            root.post(guideTick);
        }
    }

    @Override protected void onPause() {
        confirmCard = false;
        finishAttempt();
        OrbitMetrics.pause(this);
        active = false;
        cursor.hide();
        stream.stop();
        started = false;
        if (watching && !error) showLoading(true);
        root.removeCallbacks(hideControls);
        root.removeCallbacks(guideTick);
        super.onPause();
    }

    @Override protected void onDestroy() {
        guide.close();
        directory.close();
        super.onDestroy();
    }

    private void finishAttempt() {
        if (!countedAttempt) return;
        countedAttempt = false;
        OrbitMetrics.report(this, OrbitMetrics.Event.LIVE_EXIT, countedFirstFrame
            ? OrbitMetrics.Value.OUTCOME_RENDERED : OrbitMetrics.Value.OUTCOME_NO_FRAME);
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("selected", directory.selected());
        out.putBoolean("program", directory.programIsOpen());
        out.putBoolean("websiteQr", websiteSheet != null);
    }

    @Override public void onBackPressed() {
        cursor.hide();
        if (websiteSheet != null) closeWebsiteQr();
        else if (watching) closeChannel();
        else if (directory.programIsOpen()) directory.closeProgram();
        else super.onBackPressed();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        int code = event.getKeyCode();
        boolean pressed = event.getAction() == KeyEvent.ACTION_DOWN;
        Remote action = Remote.action(code, false);
        if (code == KeyEvent.KEYCODE_ESCAPE || action == Remote.BACKSPACE) {
            if (!pressed && !event.isCanceled()) onBackPressed();
            return true;
        }
        if (websiteSheet != null) return super.dispatchKeyEvent(event);
        if(pressed && (action==Remote.UP || action==Remote.DOWN || action==Remote.LEFT || action==Remote.RIGHT)) {
            confirmCard = false;
            int hover = directory.hovered();
            cursor.hide();
            if (!watching && hover >= 0) directory.select(hover, true);
        }
        if (watching) {
            switch (action) {
                case UP: case LEFT:
                    if (pressed && event.getRepeatCount() == 0) switchChannel(-1);
                    return true;
                case DOWN: case RIGHT:
                    if (pressed && event.getRepeatCount() == 0) switchChannel(1);
                    return true;
                case OK:
                    if (!pressed && !event.isCanceled()) {
                        if (error) retry();
                        else showControls();
                    }
                    return true;
                default:
                    break;
            }
        }
        if (!watching) {
            switch (action) {
                case LEFT: case RIGHT:
                    if (pressed) directory.shift(action == Remote.LEFT ? -1 : 1);
                    return true;
                case UP:
                    if (pressed) {
                        if (directory.programIsOpen()) directory.scrollProgram(-1);
                        else directory.showProgram();
                    }
                    return true;
                case DOWN:
                    if (pressed && directory.programIsOpen()) directory.scrollProgram(1);
                    return true;
                case OK:
                    if (pressed && event.getRepeatCount() == 0) confirmCard = directory.canConfirmCard();
                    if (confirmCard) {
                        if (!pressed) {
                            confirmCard = false;
                            if (!event.isCanceled()) directory.confirmCard();
                        }
                        return true;
                    }
                    break;
                default:
                    break;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override public boolean dispatchGenericMotionEvent(MotionEvent event) {
        if (event.isFromSource(InputDevice.SOURCE_MOUSE)) {
            if (!airMouse) return true;
            int action=event.getActionMasked();
            if(action==MotionEvent.ACTION_HOVER_EXIT)cursor.hide();
            else if (action == MotionEvent.ACTION_SCROLL) {
                cursor.show(event.getX(), event.getY());
                if (websiteSheet != null) return true;
                if (!watching) {
                    float delta = -event.getAxisValue(MotionEvent.AXIS_VSCROLL);
                    if (directory.programIsOpen()) {
                        if (delta != 0) directory.scrollProgram(delta < 0 ? -1 : 1);
                    } else {
                        float horizontal = event.getAxisValue(MotionEvent.AXIS_HSCROLL);
                        if (horizontal != 0) delta = horizontal;
                        if (delta != 0) directory.shift(delta < 0 ? -1 : 1);
                    }
                    return true;
                }
            }
            else if(action==MotionEvent.ACTION_HOVER_ENTER || action==MotionEvent.ACTION_HOVER_MOVE) {
                if(!cursor.move(event.getX(),event.getY(),scale))return true;
                if (watching) showControls();
                else if (websiteSheet == null) directory.hoverAt((int) event.getRawX(), (int) event.getRawY());
            }
        }
        return super.dispatchGenericMotionEvent(event);
    }

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        if (!airMouse && event.isFromSource(InputDevice.SOURCE_MOUSE)) return true;
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            if(event.isFromSource(InputDevice.SOURCE_MOUSE))cursor.show(event.getX(),event.getY());
            revealGesture = watching && controls.getVisibility() != View.VISIBLE;
            if (watching) showControls();
        }
        if (revealGesture) {
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) revealGesture = false;
            return true;
        }
        return super.dispatchTouchEvent(event);
    }

    private String number(int index) {
        return String.format(Locale.ROOT, "%02d", index + 1);
    }

    private int px(float value) {
        return Math.round(scale * value);
    }

    private TextView label(String text, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(size * readable));
        view.setTextColor(color);
        view.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        view.setIncludeFontPadding(false);
        return view;
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private LinearLayout line() {
        LinearLayout layout = new LinearLayout(this);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    private Button button(String text, int size, Runnable run) {
        Button button = new Button(this);
        button.setText(text);
        button.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(size * readable));
        button.setAllCaps(false);
        button.setSingleLine(true);
        button.setPadding(px(8), 0, px(8), 0);
        button.setTextColor(new android.content.res.ColorStateList(
            new int[][]{{android.R.attr.state_focused}, {}}, new int[]{INK, LIGHT}));
        button.setStateListAnimator(null);
        action(button, run);
        button.setBackground(buttonBackground(true));
        return button;
    }

    private void action(View view, Runnable run) {
        view.setFocusable(true);
        view.setFocusableInTouchMode(true);
        if (Build.VERSION.SDK_INT >= 26) view.setDefaultFocusHighlightEnabled(false);
        view.setBackground(buttonBackground(false));
        view.setOnClickListener(v -> run.run());
    }

    private StateListDrawable buttonBackground(boolean filledFocus) {
        return buttonBackground(filledFocus,CellAppearance.DEFAULT);
    }
    private StateListDrawable buttonBackground(boolean filledFocus,int transparency) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused}, shape(filledFocus?AQUA:CellAppearance.fill(CellAppearance.CHANNEL_FOCUS,transparency), AQUA, 10));
        states.addState(new int[]{android.R.attr.state_hovered}, shape(CellAppearance.fill(CellAppearance.CHANNEL_HOVER,transparency), 0xff728a9f, 10));
        states.addState(new int[]{}, shape(CellAppearance.fill(SURFACE,transparency), 0xff304154, 10));
        return states;
    }

    private GradientDrawable shape(int color, int edge, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(px(radius));
        if (edge != 0) drawable.setStroke(Math.max(1, px(edge == AQUA ? 2 : 1)), edge);
        return drawable;
    }
}
