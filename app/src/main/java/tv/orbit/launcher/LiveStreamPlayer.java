package tv.orbit.launcher;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.SurfaceHolder;
import java.io.IOException;

/** Owns one channel session. All transitions and callbacks run on the main looper. */
final class LiveStreamPlayer {
    enum Failure { TIMEOUT, SOURCE, PLAYER }

    interface Listener {
        void videoSize(int width, int height);
        void buffering(boolean buffering);
        void rendered();
        void failed(Failure reason);
    }

    private static final long START_TIMEOUT_MS = 18000;
    private static final long BUFFER_TIMEOUT_MS = 15000;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final AudioManager audio;
    private final Listener listener;
    private final AudioAttributes attributes = new AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
        .build();
    private final Runnable timeout = () -> fail(Failure.TIMEOUT);
    private MediaPlayer player;
    private boolean rendered, buffering, audioPaused;
    private AudioManager.OnAudioFocusChangeListener audioListener;
    private AudioFocusRequest audioRequest;

    LiveStreamPlayer(Context context, Listener listener) {
        this.listener = listener;
        audio = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
    }

    void start(LiveChannels.Channel channel, SurfaceHolder surface) {
        stop();
        try {
            player = new MediaPlayer();
            player.setAudioAttributes(attributes);
            player.setDisplay(surface);
            player.setScreenOnWhilePlaying(true);
            player.setOnPreparedListener(this::prepared);
            player.setOnInfoListener(this::info);
            player.setOnErrorListener((session, code, extra) -> {
                if (session == player) fail(mediaFailure(code, extra));
                return true;
            });
            player.setOnCompletionListener(session -> {
                if (session == player) fail(Failure.SOURCE);
            });
            player.setOnVideoSizeChangedListener((session, width, height) -> {
                if (session == player && width > 0 && height > 0) listener.videoSize(width, height);
            });
            player.setDataSource(channel.stream);
            player.prepareAsync();
            main.postDelayed(timeout, START_TIMEOUT_MS);
        } catch (IOException | SecurityException error) {
            fail(Failure.SOURCE);
        } catch (RuntimeException error) {
            fail(Failure.PLAYER);
        }
    }

    private void prepared(MediaPlayer session) {
        if (session != player) return;
        try {
            if (requestAudio(session)) session.start();
            else fail(Failure.PLAYER);
        } catch (RuntimeException error) {
            fail(Failure.PLAYER);
        }
    }

    private boolean info(MediaPlayer session, int what, int extra) {
        if (session != player) return true;
        switch (what) {
            case MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START:
                rendered = true;
                buffering = false;
                main.removeCallbacks(timeout);
                listener.rendered();
                return true;
            case MediaPlayer.MEDIA_INFO_BUFFERING_START:
                if (rendered && !buffering) {
                    buffering = true;
                    if (!audioPaused) main.postDelayed(timeout, BUFFER_TIMEOUT_MS);
                    listener.buffering(true);
                }
                return true;
            case MediaPlayer.MEDIA_INFO_BUFFERING_END:
                if (buffering) {
                    buffering = false;
                    main.removeCallbacks(timeout);
                    listener.buffering(false);
                }
                return true;
            default:
                return false;
        }
    }

    @SuppressWarnings("deprecation")
    private boolean requestAudio(MediaPlayer session) {
        if (audio == null) return false;
        audioListener = change -> main.post(() -> {
            if (player == session) focusChanged(change);
        });
        if (Build.VERSION.SDK_INT >= 26) {
            audioRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(attributes)
                .setWillPauseWhenDucked(true)
                .setOnAudioFocusChangeListener(audioListener, main)
                .build();
            return audio.requestAudioFocus(audioRequest) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        }
        return audio.requestAudioFocus(audioListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
            == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
    }

    private void focusChanged(int change) {
        try {
            if (change == AudioManager.AUDIOFOCUS_LOSS) {
                fail(Failure.PLAYER);
            } else if (change == AudioManager.AUDIOFOCUS_GAIN && audioPaused) {
                audioPaused = false;
                player.start();
                if (!rendered || buffering)
                    main.postDelayed(timeout, rendered ? BUFFER_TIMEOUT_MS : START_TIMEOUT_MS);
            } else if ((change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT ||
                change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) && !audioPaused) {
                audioPaused = true;
                player.pause();
                main.removeCallbacks(timeout);
            }
        } catch (RuntimeException error) {
            fail(Failure.PLAYER);
        }
    }

    private static Failure mediaFailure(int code, int extra) {
        int detail = extra == 0 ? code : extra;
        switch (detail) {
            case MediaPlayer.MEDIA_ERROR_TIMED_OUT:
                return Failure.TIMEOUT;
            case MediaPlayer.MEDIA_ERROR_IO:
            case MediaPlayer.MEDIA_ERROR_MALFORMED:
            case MediaPlayer.MEDIA_ERROR_UNSUPPORTED:
                return Failure.SOURCE;
            default:
                return Failure.PLAYER;
        }
    }

    private void fail(Failure reason) {
        stop();
        listener.failed(reason);
    }

    @SuppressWarnings("deprecation")
    void stop() {
        main.removeCallbacks(timeout);
        MediaPlayer session = player;
        player = null;
        rendered = buffering = audioPaused = false;
        if (session != null) session.release();
        if (audioListener != null) {
            if (Build.VERSION.SDK_INT >= 26 && audioRequest != null) audio.abandonAudioFocusRequest(audioRequest);
            else audio.abandonAudioFocus(audioListener);
        }
        audioRequest = null;
        audioListener = null;
    }
}
