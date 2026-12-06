package com.simpleandroid.streambrowser.screens.player;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.collection.LruCache;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.SeekParameters;
import androidx.media3.ui.PlayerView;
import androidx.media3.ui.TimeBar;

import com.simpleandroid.streambrowser.screens.settings.SettingsManager;
import com.simpleandroid.streambrowser.screens.stream.Stream;
import com.simpleandroid.streambrowser.utils.AppUtils;
import com.simpleandroid.streambrowser.utils.ResumeRules;

/**
 * Shows a small preview frame above the seek bar while the user drags it, so a scene is easier to find.
 * <p>
 * A second, muted and paused player with the lowest video quality loads the frame at the touched position.
 * It is created when scrubbing starts and released again a few seconds after it ended.
 * <p>
 * Streams (HLS) are slow to seek: every position needs a download. To keep the preview usable:
 * <ul>
 *   <li>the lowest quality is used, with small buffers,</li>
 *   <li>the player seeks when the finger slows down, not for every pixel (a seek in progress would be cancelled
 *       again and again and no picture would ever arrive),</li>
 *   <li>every loaded frame is kept (one per 2 seconds); going back to a place shows its picture at once and
 *       needs no download,</li>
 *   <li>while a new picture loads the old one stays visible, dimmed.</li>
 * </ul>
 */
@androidx.annotation.OptIn(markerClass = UnstableApi.class)
public class ScrubPreview implements TimeBar.OnScrubListener {

    private static final long RELEASE_DELAY_MS = 15_000L;

    /** One kept frame per this many milliseconds of video. */
    private static final int BUCKET_MS = 2000;

    /** Streams: wait this long without movement before seeking. */
    private static final long STREAM_DEBOUNCE_MS = 120L;

    /** While the finger keeps moving, seek at least this often (so pictures appear during the move). */
    private static final long MAX_WAIT_MS = 350L;

    /** Delay between "first frame rendered" and the copy of the texture (the frame needs a moment to arrive). */
    private static final long CAPTURE_DELAY_MS = 70L;

    private static final int CAPTURE_WIDTH = 240;

    private final Context context;

    private final FrameLayout overlay;

    private final SettingsManager settings;

    private final Handler handler = new Handler(Looper.getMainLooper());

    private final FrameLayout card;

    private final TextureView texture;

    private final ImageView cachedImage;

    private final View dim;

    private final TextView timeText;

    private final int cardWidth;

    private int cardHeight;

    private final int margin;

    /** Kept frames by position bucket. Cleared when a new video is set. */
    private final LruCache<Integer, Bitmap> frames = new LruCache<>(60);

    @Nullable
    private Player mainPlayer;

    @Nullable
    private Stream stream;

    @Nullable
    private ExoPlayer previewPlayer;

    private boolean active = false;

    /** Where the user wants to look. */
    private long pendingPosition = 0L;

    /** The bucket of the seek that is loading (its frame is kept when it arrives). */
    private int loadingBucket = -1;

    private int shownBucket = -1;

    private long lastSeekTime = 0L;

    private float aspect = 16f / 9f;

    public ScrubPreview(Context context, FrameLayout overlay, PlayerView playerView, SettingsManager settings) {
        this(context, overlay, playerView, settings, 176);
    }

    /** @param cardWidthDp width of the preview picture; the height follows the video's shape */
    public ScrubPreview(Context context, FrameLayout overlay, PlayerView playerView, SettingsManager settings, int cardWidthDp) {
        this.context = context;
        this.overlay = overlay;
        this.settings = settings;

        float density = context.getResources().getDisplayMetrics().density;
        cardWidth = (int) (cardWidthDp * density);
        cardHeight = cardWidth * 9 / 16;
        margin = (int) (12 * density);

        card = new FrameLayout(context);
        GradientDrawable background = new GradientDrawable();
        background.setColor(Color.BLACK);
        background.setCornerRadius(14 * density);
        background.setStroke((int) (2 * density), Color.argb(200, 255, 255, 255));
        card.setBackground(background);
        card.setClipToOutline(true);
        card.setVisibility(View.GONE);
        card.setElevation(8 * density);

        texture = new TextureView(context);
        card.addView(texture, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        //a kept frame is shown on top of the live texture
        cachedImage = new ImageView(context);
        cachedImage.setScaleType(ImageView.ScaleType.FIT_XY);
        cachedImage.setVisibility(View.GONE);
        card.addView(cachedImage, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        //shown while a new picture is loading
        dim = new View(context);
        dim.setBackgroundColor(Color.argb(120, 0, 0, 0));
        dim.setVisibility(View.GONE);
        card.addView(dim, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        timeText = new TextView(context);
        timeText.setTextColor(Color.WHITE);
        timeText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        timeText.setTypeface(Typeface.DEFAULT_BOLD);
        timeText.setGravity(Gravity.CENTER);
        timeText.setBackgroundColor(Color.argb(150, 0, 0, 0));
        timeText.setPadding(0, (int) (2 * density), 0, (int) (2 * density));
        FrameLayout.LayoutParams timeParams = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        card.addView(timeText, timeParams);

        overlay.addView(card, new FrameLayout.LayoutParams(cardWidth, cardHeight));

        View bar = playerView.findViewById(androidx.media3.ui.R.id.exo_progress);
        if (bar instanceof TimeBar) {
            ((TimeBar) bar).addListener(this);
        }
    }

    /** Tells the preview which video is playing. Call whenever a new player was created. */
    public void setPlayer(@Nullable Player player, @Nullable Stream stream) {
        release();
        frames.evictAll(); //the kept frames belong to the previous video
        this.mainPlayer = player;
        this.stream = stream;
    }

    public void release() {
        handler.removeCallbacks(releaseRunnable);
        handler.removeCallbacks(seekRunnable);
        active = false;
        loadingBucket = -1;
        shownBucket = -1;
        card.setVisibility(View.GONE);
        cachedImage.setVisibility(View.GONE);
        dim.setVisibility(View.GONE);
        if (previewPlayer != null) {
            previewPlayer.removeListener(previewListener);
            previewPlayer.release();
            previewPlayer = null;
        }
    }

    private final Runnable releaseRunnable = this::release;

    //scrubbing

    @Override
    public void onScrubStart(TimeBar timeBar, long position) {
        handler.removeCallbacks(releaseRunnable);
        if (!settings.isScrubPreview() || mainPlayer == null || stream == null) return;
        if (mainPlayer.isCurrentMediaItemLive()) return;
        long duration = mainPlayer.getDuration();
        if (duration == C.TIME_UNSET || duration <= 0) return;

        ensurePreviewPlayer();
        active = previewPlayer != null;
        if (active) {
            card.setVisibility(View.VISIBLE);
            show(timeBar, position, duration, true);
        }
    }

    @Override
    public void onScrubMove(TimeBar timeBar, long position) {
        if (!active || mainPlayer == null) return;
        long duration = mainPlayer.getDuration();
        if (duration == C.TIME_UNSET || duration <= 0) return;
        show(timeBar, position, duration, false);
    }

    @Override
    public void onScrubStop(TimeBar timeBar, long position, boolean canceled) {
        active = false;
        handler.removeCallbacks(seekRunnable);
        card.setVisibility(View.GONE);
        handler.postDelayed(releaseRunnable, RELEASE_DELAY_MS);
    }

    private void show(TimeBar timeBar, long position, long duration, boolean first) {
        timeText.setText(ResumeRules.formatTime(position));
        pendingPosition = position;

        int bucket = bucketOf(position);
        Bitmap kept = frames.get(bucket);
        if (kept != null) {
            //seen before: show it at once, nothing to download
            if (shownBucket != bucket) cachedImage.setImageBitmap(kept);
            cachedImage.setVisibility(View.VISIBLE);
            dim.setVisibility(View.GONE);
            shownBucket = bucket;
            handler.removeCallbacks(seekRunnable);
        } else {
            //not loaded yet: the last picture stays (dimmed) until the new one arrives
            dim.setVisibility(View.VISIBLE);
            requestSeek(first);
        }

        placeCard(timeBar, position, duration);
    }

    private void placeCard(TimeBar timeBar, long position, long duration) {
        if (!(timeBar instanceof View)) return;
        View bar = (View) timeBar;

        int[] barLocation = new int[2];
        int[] overlayLocation = new int[2];
        bar.getLocationInWindow(barLocation);
        overlay.getLocationInWindow(overlayLocation);

        float fraction = Math.max(0f, Math.min(1f, position / (float) duration));
        float centerX = barLocation[0] - overlayLocation[0] + bar.getWidth() * fraction;
        float x = Math.max(margin, Math.min(centerX - cardWidth / 2f, overlay.getWidth() - cardWidth - margin));
        float y = Math.max(margin, barLocation[1] - overlayLocation[1] - cardHeight - margin);

        card.setX(x);
        card.setY(y);
    }

    private static int bucketOf(long position) {
        return (int) (Math.max(0L, position) / BUCKET_MS);
    }

    //seeking

    /**
     * Local files seek at once. Streams seek when the finger slows down (or at least every MAX_WAIT_MS):
     * a download that is cancelled by the next seek never ends.
     */
    private void requestSeek(boolean immediately) {
        handler.removeCallbacks(seekRunnable);

        boolean local = stream != null && stream.isLocalFile();
        long now = SystemClock.uptimeMillis();
        if (immediately || local || now - lastSeekTime >= MAX_WAIT_MS) {
            seekNow();
        } else {
            handler.postDelayed(seekRunnable, STREAM_DEBOUNCE_MS);
        }
    }

    private final Runnable seekRunnable = this::seekNow;

    private void seekNow() {
        if (previewPlayer == null) return;
        lastSeekTime = SystemClock.uptimeMillis();
        loadingBucket = bucketOf(pendingPosition);
        previewPlayer.seekTo(pendingPosition);
    }

    //the preview player

    private final Player.Listener previewListener = new Player.Listener() {
        @Override
        public void onRenderedFirstFrame() {
            //first frame after the seek: keep it for later (the picture needs a moment to reach the texture)
            int bucket = loadingBucket;
            if (bucket == bucketOf(pendingPosition)) { //the user is still there (not already somewhere else)
                dim.setVisibility(View.GONE);
                cachedImage.setVisibility(View.GONE); //show the live texture, it has the new picture
                shownBucket = -1;
            }
            if (bucket >= 0) handler.postDelayed(() -> capture(bucket), CAPTURE_DELAY_MS);
        }

        @Override
        public void onPlaybackStateChanged(int state) {
            if (state == Player.STATE_READY) dim.setVisibility(View.GONE);
        }

        @Override
        public void onVideoSizeChanged(VideoSize size) {
            if (size.width <= 0 || size.height <= 0) return;
            float newAspect = size.width * size.pixelWidthHeightRatio / size.height;
            aspect = Math.max(0.5f, Math.min(2.4f, newAspect));

            //the card has the shape of the video, so the picture is not stretched
            cardHeight = Math.round(cardWidth / aspect);
            ViewGroup.LayoutParams params = card.getLayoutParams();
            params.height = cardHeight;
            card.setLayoutParams(params);
        }
    };

    private void capture(int bucket) {
        if (previewPlayer == null || !texture.isAvailable()) return;
        int width = CAPTURE_WIDTH;
        int height = Math.max(1, Math.round(width / aspect));
        Bitmap frame = texture.getBitmap(width, height);
        if (frame != null) frames.put(bucket, frame);
    }

    private void ensurePreviewPlayer() {
        if (previewPlayer != null || stream == null) return;
        try {
            ExoPlayer preview = new ExoPlayer.Builder(context, PlayerViewModel.createRenderersFactory(context))
                    .setMediaSourceFactory(PlayerViewModel.createMediaSourceFactory(context, stream))
                    .setLoadControl(new DefaultLoadControl.Builder()
                            //a frame is enough: do not download the video, and show it as soon as there is data
                            .setBufferDurationsMs(500, 2000, 100, 100)
                            .build())
                    .build();
            preview.setVolume(0f);
            preview.setSeekParameters(SeekParameters.CLOSEST_SYNC); //nearest key frame: fast
            preview.setTrackSelectionParameters(preview.getTrackSelectionParameters().buildUpon()
                    .setForceLowestBitrate(true) //the smallest download
                    .setMaxVideoSize(480, 270)
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    .build());
            preview.addListener(previewListener);
            preview.setVideoTextureView(texture);
            preview.setMediaItem(MediaItem.fromUri(stream.getStreamUrl()));
            preview.setPlayWhenReady(false);
            preview.prepare();
            previewPlayer = preview;
        } catch (Exception e) {
            AppUtils.log("ensurePreviewPlayer()", e);
        }
    }

}
