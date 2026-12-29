package tv.orbit.launcher;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.Surface;
import android.view.TextureView;

import java.io.IOException;

/** A single muted player for the decorative video layer. The poster stays underneath it. */
final class LoopVideo implements TextureView.SurfaceTextureListener {
    private static final long FIRST_FRAME_TIMEOUT_MS = 4_000;

    private final TextureView view;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final LoopPreviewTiming selection = new LoopPreviewTiming();
    private final Runnable start = this::prepare;
    private final Runnable timeout = () -> fail("first frame timeout");
    private boolean active, failed;
    private MediaPlayer player;
    private Surface surface;

    LoopVideo(Context context) {
        view = new TextureView(context);
        view.setOpaque(false);
        view.setAlpha(.001f);
        view.setFocusable(false);
        view.setSurfaceTextureListener(this);
    }

    TextureView view() { return view; }

    static int resource(Context context, String key) {
        return context.getResources().getIdentifier(key, "raw", context.getPackageName());
    }

    void show(int id, boolean preview) {
        if (selection.select(id, preview, SystemClock.uptimeMillis())) {
            release();
            failed = false;
        }
        prepare();
    }

    void hide() {
        selection.clear();
        failed = false;
        release();
    }

    void active(boolean value) {
        if (active == value) return;
        active = value;
        if (active) prepare();
        else release();
    }

    private void prepare() {
        handler.removeCallbacks(start);
        int scene = selection.scene();
        if (!active || scene < 0 || failed || player != null || !view.isAvailable()) return;
        long delay = selection.remaining(SystemClock.uptimeMillis());
        if (delay > 0) {
            handler.postDelayed(start, delay);
            return;
        }
        String key = LoopScenes.key(scene);
        int source = resource(view.getContext(), key);
        if (source == 0) {
            fail("resource unavailable");
            return;
        }
        try (AssetFileDescriptor file = view.getResources().openRawResourceFd(source)) {
            surface = new Surface(view.getSurfaceTexture());
            MediaPlayer next = new MediaPlayer();
            player = next;
            next.setSurface(surface);
            next.setDataSource(file.getFileDescriptor(), file.getStartOffset(), file.getLength());
            next.setVolume(0f, 0f);
            next.setLooping(true);
            next.setOnPreparedListener(prepared -> {
                if (prepared != player) return;
                try { prepared.start(); }
                catch (RuntimeException error) { fail("start failed"); }
            });
            next.setOnInfoListener((playing, info, extra) -> {
                if (playing == player && info == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) {
                    handler.removeCallbacks(timeout);
                    view.postOnAnimation(() -> {
                        if (playing == player) view.animate().alpha(1f).setDuration(180).start();
                    });
                }
                return false;
            });
            next.setOnErrorListener((playing, error, extra) -> {
                if (playing == player) fail("decoder error " + error + "/" + extra);
                return true;
            });
            next.prepareAsync();
            handler.postDelayed(timeout, FIRST_FRAME_TIMEOUT_MS);
        } catch (IOException | RuntimeException error) {
            fail("cannot open scene");
        }
    }

    private void fail(String reason) {
        int scene = selection.scene();
        if (scene >= 0) Log.w("OrbitLoopVideo", LoopScenes.key(scene) + ": " + reason);
        failed = true;
        release();
    }

    private void release() {
        handler.removeCallbacks(start);
        handler.removeCallbacks(timeout);
        view.animate().cancel();
        view.setAlpha(.001f);
        MediaPlayer previous = player;
        player = null;
        if (previous != null) previous.release();
        if (surface != null) {
            surface.release();
            surface = null;
        }
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture texture, int width, int height) { prepare(); }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture texture, int width, int height) { }
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture texture) { release(); return true; }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture texture) { }
}
