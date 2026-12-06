package com.simpleandroid.streambrowser.screens.player;

import android.app.Application;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.webkit.WebSettings;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.AndroidViewModel;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.datasource.ResolvingDataSource;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo;
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.simpleandroid.streambrowser.database.AppDatabase;
import com.simpleandroid.streambrowser.screens.history.HistoryRepository;
import com.simpleandroid.streambrowser.screens.settings.SettingsManager;
import com.simpleandroid.streambrowser.screens.stream.Stream;
import com.simpleandroid.streambrowser.utils.AppUtils;
import com.simpleandroid.streambrowser.utils.async.Async;

/**
 * Owns the ExoPlayer of the full screen player and of the small preview in the stream sheet.
 * While a stream plays, its position is saved regularly so playback can continue where the user stopped.
 */
@androidx.annotation.OptIn(markerClass = UnstableApi.class)
public class PlayerViewModel extends AndroidViewModel {

    private static final long SAVE_INTERVAL_MS = 5000L;

    private final SettingsManager settingsManager;

    private final HistoryRepository history;

    private final Handler handler = new Handler(Looper.getMainLooper());

    private ExoPlayer player;

    private Stream stream;

    /** True: the stream is put in the history and its position is saved (small player and full screen player). */
    private boolean record;

    /**
     * False until the saved position was looked up and applied. Nothing is saved before: the player
     * would still be at 0 and erase the position the user wants to continue from.
     */
    private boolean positionReady;

    public PlayerViewModel(@NonNull Application application) {
        super(application);
        settingsManager = new SettingsManager(application);
        history = new HistoryRepository(AppDatabase.getInstance(application).getStreamHistoryDao());
    }

    @Nullable
    public ExoPlayer getPlayer() {
        return player;
    }

    /**
     * Creates the player and starts playback. The player is returned immediately; playback begins when the
     * saved position is known.
     *
     * @param record     true: history entry and saved position (the small player in the sheet and the full screen
     *                   player both record: the user watches in both), false: nothing is saved
     * @param onResumed  called on the main thread with the position when playback continues from a saved position
     */
    public Player start(Stream stream, boolean record, @Nullable Consumer<Long> onResumed) {
        stop();

        this.stream = stream;
        this.record = record;
        this.positionReady = false;

        int skipMs = settingsManager.getSkipTimeSeconds() * 1000;

        ExoPlayer exoPlayer = new ExoPlayer.Builder(getApplication(), createRenderersFactory(getApplication()))
                .setMediaSourceFactory(createMediaSourceFactory(getApplication(), stream))
                .setSeekBackIncrementMs(skipMs)
                .setSeekForwardIncrementMs(skipMs)
                .setHandleAudioBecomingNoisy(true)
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                        .build(), true)
                .build();
        player = exoPlayer;

        exoPlayer.addListener(playerListener);
        exoPlayer.setMediaItem(stream.createMediaItem(stream.getStreamUrl()));
        exoPlayer.setPlayWhenReady(false);
        exoPlayer.prepare();

        boolean resume = settingsManager.isResumePlayback();
        Async.executeDb(
                () -> {
                    try {
                        if (record) return history.recordPlay(stream, resume);
                        return resume ? history.findResumePosition(stream) : 0L;
                    } catch (RuntimeException e) {
                        //Async never calls the callback below when this throws: the video would stay paused forever
                        AppUtils.log("start(): the history database failed, playing from the start", e);
                        return 0L;
                    }
                },
                position -> {
                    if (player != exoPlayer) return; //stopped in the meantime
                    if (position != null && position > 0) {
                        exoPlayer.seekTo(position);
                        if (onResumed != null) onResumed.accept(position);
                    }
                    positionReady = true;
                    exoPlayer.setPlayWhenReady(true);
                }
        );

        return exoPlayer;
    }

    /**
     * Saves the position now. Call it when the screen is paused: another screen (the full screen player) reads the
     * saved position while this one is still stopping.
     */
    public void saveProgressNow() {
        saveProgress(false);
    }

    /** Saves the position and releases the player. Safe to call more than once. */
    public void stop() {
        handler.removeCallbacks(saveRunnable);
        if (player == null) return;

        saveProgress(false);

        player.removeListener(playerListener);
        player.release();
        player = null;
        stream = null;
    }

    //saving the position

    private final Runnable saveRunnable = new Runnable() {
        @Override
        public void run() {
            saveProgress(false);
            handler.postDelayed(this, SAVE_INTERVAL_MS);
        }
    };

    private void saveProgress(boolean finished) {
        if (!record || !positionReady || player == null || stream == null) return;
        if (player.getPlaybackState() == Player.STATE_IDLE) return; //nothing loaded: do not erase the saved position

        long position;
        long duration;
        if (player.isCurrentMediaItemLive()) {
            position = -1;
            duration = -1;
        } else {
            duration = player.getDuration();
            if (duration == C.TIME_UNSET || duration <= 0) return; //not known yet
            position = finished ? 0 : Math.max(0, player.getCurrentPosition());
        }

        String url = stream.getStreamUrl();
        long savedPosition = position;
        long savedDuration = duration;
        Async.executeDb(() -> history.savePosition(url, savedPosition, savedDuration));
    }

    private final Player.Listener playerListener = new Player.Listener() {
        @Override
        public void onIsPlayingChanged(boolean isPlaying) {
            handler.removeCallbacks(saveRunnable);
            if (isPlaying) {
                handler.postDelayed(saveRunnable, SAVE_INTERVAL_MS);
            } else {
                saveProgress(false); //paused, buffering or ended
            }
        }

        @Override
        public void onPlaybackStateChanged(int state) {
            if (state == Player.STATE_ENDED) {
                saveProgress(true); //watched to the end: next time it starts from the beginning
            }
        }
    };

    //decoders

    /** Emulator decoders (c2.goldfish.*) often fail while playing: the other decoders are tried first. */
    private static final MediaCodecSelector DECODER_SELECTOR = (mimeType, requiresSecureDecoder, requiresTunnelingDecoder) -> {
        List<MediaCodecInfo> decoders = new ArrayList<>(
                MediaCodecSelector.DEFAULT.getDecoderInfos(mimeType, requiresSecureDecoder, requiresTunnelingDecoder));
        decoders.sort((a, b) -> Boolean.compare(a.name.startsWith("c2.goldfish"), b.name.startsWith("c2.goldfish")));
        return decoders;
    };

    public static DefaultRenderersFactory createRenderersFactory(Context context) {
        return new DefaultRenderersFactory(context)
                .setEnableDecoderFallback(true)
                .setMediaCodecSelector(DECODER_SELECTOR);
    }

    //media source

    /**
     * A web stream may only load web addresses (and data: addresses, which playlists use for small keys). The
     * player also understands content:// and file://, so without this a playlist of a website could make it open
     * local files or content providers of the phone.
     */
    private static final ResolvingDataSource.Resolver WEB_ADDRESSES_ONLY = dataSpec -> {
        String scheme = dataSpec.uri.getScheme();
        boolean allowed = scheme != null && (scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https")
                || scheme.equalsIgnoreCase("data"));
        if (!allowed) throw new IOException("address not allowed in a web stream: " + scheme);
        return dataSpec;
    };

    /**
     * Plays http(s) addresses with the headers of the browser (Referer, ...) and local files (content://).
     * A stream from a website can only load web addresses; only a file the user picked can load local ones.
     */
    public static DefaultMediaSourceFactory createMediaSourceFactory(Context context, Stream stream) {
        Map<String, String> headers = stream.getPlaybackHeaders();

        DefaultHttpDataSource.Factory httpFactory = new DefaultHttpDataSource.Factory()
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(15000)
                .setReadTimeoutMs(15000)
                .setDefaultRequestProperties(headers);

        boolean hasUserAgent = false;
        for (String name : headers.keySet()) {
            if (name.equalsIgnoreCase("User-Agent")) hasUserAgent = true;
        }
        if (!hasUserAgent) {
            try {
                httpFactory.setUserAgent(WebSettings.getDefaultUserAgent(context));
            } catch (Exception e) {
                AppUtils.log("getDefaultUserAgent()", e);
            }
        }

        //DefaultDataSource understands content:// and file:// and uses the http factory for web addresses
        DataSource.Factory dataSourceFactory = new DefaultDataSource.Factory(context, httpFactory);
        if (!stream.isLocalFile()) {
            dataSourceFactory = new ResolvingDataSource.Factory(dataSourceFactory, WEB_ADDRESSES_ONLY);
        }
        return new DefaultMediaSourceFactory(dataSourceFactory);
    }

    @Override
    protected void onCleared() {
        stop();
        super.onCleared();
    }

}
