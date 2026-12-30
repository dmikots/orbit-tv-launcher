package tv.orbit.launcher;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.LruCache;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javax.net.ssl.SSLException;
import tv.orbit.launcher.data.ContinueWatching;
import tv.orbit.launcher.data.CoverReference;

/** Asynchronous, in-memory artwork for visible Watch Next cards. Called on the main thread. */
final class CoverLoader {
    private static final long FRESH_MS = 30 * 60_000L, RETRY_MS = 60_000L;
    private final Context context;
    private final Runnable render;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ThreadPoolExecutor local = worker(), network = worker();
    private final ExecutorService canceller = Executors.newFixedThreadPool(2);
    private final Map<String, Job> queued = new HashMap<>();
    private final LruCache<String, Cached> images = new LruCache<String, Cached>(4 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Cached value) { return value.bitmap.getAllocationByteCount(); }
    };
    private final Map<String, Failed> failures = new LinkedHashMap<String, Failed>(24, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Failed> eldest) { return size() > 64; }
    };
    private boolean closed;

    CoverLoader(Context context, Runnable render) {
        this.context = context.getApplicationContext();
        this.render = render;
    }

    private static ThreadPoolExecutor worker() {
        return new ThreadPoolExecutor(2, 2, 0, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(2));
    }

    Bitmap get(ContinueWatching item) {
        if (closed) return null;
        long now = SystemClock.elapsedRealtime();
        boolean waiting = false;
        for (CoverReference cover : item.covers()) {
            if (cover.uri == null) continue;
            Cached cached = images.get(cover.uri);
            Failed failed = failures.get(cover.uri);
            boolean retry = failed == null || failed.until <= now;
            if (cached != null) {
                if (!waiting && retry && cached.until <= now) enqueue(cover);
                return cached.bitmap;
            }
            if (!waiting && retry) waiting = enqueue(cover);
        }
        return null;
    }

    private boolean enqueue(CoverReference cover) {
        if (queued.containsKey(cover.uri)) return true;
        Job job = new Job(cover);
        queued.put(cover.uri, job);
        try {
            job.future = job.worker.submit(job::load);
            main.postAtTime(job.timeout, job.deadline);
            return true;
        }
        catch (RejectedExecutionException busy) {
            queued.remove(cover.uri);
            return false;
        }
    }

    void trim() {
        List<Job> jobs = new ArrayList<>(queued.values());
        queued.clear();
        for (Job job : jobs) job.cancel();
        local.purge();
        network.purge();
        images.evictAll();
        failures.clear();
        main.removeCallbacks(render);
    }

    void close() {
        closed = true;
        trim();
        local.shutdownNow();
        network.shutdownNow();
        canceller.shutdown();
    }

    void dump(PrintWriter writer, List<ContinueWatching> visible) {
        writer.println("OrbitCover visible=" + visible.size());
        for (ContinueWatching item : visible)
            writer.println("OrbitCover thumbnail " + status(item.thumbnail) + " | poster " + status(item.poster));
    }

    private String status(CoverReference candidate) {
        String result;
        if (candidate.uri == null) result = candidate.scheme.equals("none") ? "absent" : "blocked";
        else if (queued.containsKey(candidate.uri)) result = "pending";
        else {
            Failed failed = failures.get(candidate.uri);
            result = failed != null ? failed.category : images.get(candidate.uri) != null ? "loaded" : "idle";
        }
        return candidate.scheme + (candidate.host == null ? "" : " " + candidate.host) + " " + result;
    }

    private final class Job {
        final CoverReference cover;
        final ThreadPoolExecutor worker;
        final Socket socket;
        final CancellationSignal signal;
        private final AtomicReference<InputStream> localInput = new AtomicReference<>();
        final long deadline = SystemClock.uptimeMillis() + CoverHttp.TIMEOUT;
        Future<?> future;
        private final Runnable timeout = this::timeout;
        volatile boolean cancelled, running;

        Job(CoverReference cover) {
            this.cover = cover;
            boolean provider = "content".equals(cover.scheme);
            worker = provider ? local : network;
            socket = provider ? null : new Socket();
            signal = provider ? new CancellationSignal() : null;
        }

        void load() {
            running = true;
            if (cancelled) {
                running = false;
                return;
            }
            if (SystemClock.uptimeMillis() >= deadline) {
                running = false;
                main.post(this::timeout);
                return;
            }
            Bitmap bitmap = null;
            String failure = "unreadable";
            try {
                byte[] bytes = socket == null ? readLocal() : CoverHttp.read(cover.uri, socket);
                if (bytes != null && !cancelled) {
                    bitmap = decode(bytes);
                    if (bitmap == null) failure = "invalid_image";
                }
            } catch (CoverHttp.Failure known) {
                failure = known.category;
            } catch (SocketTimeoutException timeout) {
                failure = "timeout";
            } catch (SSLException certificate) {
                failure = "tls";
            } catch (IOException | RuntimeException | OutOfMemoryError unavailable) {
                // Provider details and URLs are deliberately excluded from diagnostics.
            } finally {
                closeQuietly(socket);
                running = false;
            }
            Bitmap loaded = bitmap;
            String category = failure;
            main.post(() -> finish(loaded, category));
        }

        private byte[] readLocal() throws IOException {
            AssetFileDescriptor asset = context.getContentResolver()
                .openAssetFileDescriptor(Uri.parse(cover.uri), "r", signal);
            if (asset == null) return null;
            InputStream input;
            try {
                input = asset.createInputStream();
            } catch (IOException | RuntimeException | Error failed) {
                closeQuietly(asset);
                throw failed;
            }
            localInput.set(input);
            try {
                return cancelled ? null : CoverHttp.body(input, -1);
            } finally {
                closeQuietly(localInput.getAndSet(null));
            }
        }

        private void timeout() {
            if (queued.get(cover.uri) != this) return;
            cancel();
            worker.purge();
            finish(null, "timeout");
        }

        private void finish(Bitmap bitmap, String failure) {
            main.removeCallbacks(timeout);
            if (queued.get(cover.uri) != this) {
                if (bitmap != null) bitmap.recycle();
                return;
            }
            queued.remove(cover.uri);
            if (bitmap == null) failures.put(cover.uri, new Failed(failure));
            else {
                images.put(cover.uri, new Cached(bitmap));
                failures.remove(cover.uri);
            }
            main.removeCallbacks(render);
            main.post(render);
        }

        void cancel() {
            cancelled = true;
            main.removeCallbacks(timeout);
            future.cancel(true);
            if (!running) return;
            // Closing a provider stream or cancelling its remote signal may cross Binder.
            canceller.execute(() -> {
                closeQuietly(socket);
                closeQuietly(localInput.getAndSet(null));
                if (signal != null) try { signal.cancel(); } catch (RuntimeException ignored) {}
            });
        }
    }

    private static void closeQuietly(Closeable resource) {
        if (resource != null) try { resource.close(); } catch (IOException | RuntimeException ignored) {}
    }

    private static Bitmap decode(byte[] bytes) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
        int side = Math.max(options.outWidth, options.outHeight);
        if (options.outWidth <= 0 || options.outHeight <= 0 || side > 16_384
                || (long) options.outWidth * options.outHeight > 48_000_000L
                || !("image/jpeg".equals(options.outMimeType) || "image/png".equals(options.outMimeType)
                    || "image/webp".equals(options.outMimeType))) return null;
        options.inJustDecodeBounds = false;
        options.inPreferredConfig = Bitmap.Config.RGB_565;
        options.inSampleSize = 1;
        while ((side - 1) / options.inSampleSize + 1 > 512) options.inSampleSize *= 2;
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
    }

    private static final class Cached {
        final Bitmap bitmap;
        final long until = SystemClock.elapsedRealtime() + FRESH_MS;
        Cached(Bitmap bitmap) { this.bitmap = bitmap; }
    }

    private static final class Failed {
        final String category;
        final long until = SystemClock.elapsedRealtime() + RETRY_MS;
        Failed(String category) { this.category = category; }
    }
}
