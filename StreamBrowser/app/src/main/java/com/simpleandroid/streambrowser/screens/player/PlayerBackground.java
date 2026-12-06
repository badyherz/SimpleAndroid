package com.simpleandroid.streambrowser.screens.player;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.view.Choreographer;
import android.view.TextureView;
import android.view.View;
import android.widget.ImageView;

import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.ui.PlayerView;

import com.simpleandroid.streambrowser.screens.settings.SettingsManager;

/**
 * The area behind the video when the video does not fill the screen:
 * black, pure black (OLED pixels off), a blurred copy of the video, or a color.
 * <p>
 * The blurred copy does not decode the video a second time (that would cost data and battery, and would drift
 * out of sync). The player draws every frame into its texture anyway: a tiny copy of that texture is taken about
 * 30 times a second and shown enlarged and blurred. Same frame rate as the video, almost no extra work.
 */
@androidx.annotation.OptIn(markerClass = UnstableApi.class)
public class PlayerBackground {

    private static final int COLOR_BLACK = 0xFF101010;
    private static final int COLOR_OLED = 0xFF000000;

    /** Width in pixels of the copy. It is enlarged and blurred, so details do not matter. */
    private static final int BLUR_BITMAP_WIDTH = 48;

    /** A little less than 1/30 s: the screen refreshes every 1/60 s, so every second refresh is used. */
    private static final long PLAYING_INTERVAL_NANOS = 28_000_000L;

    /** While paused only a seek can change the picture: look rarely. */
    private static final long PAUSED_INTERVAL_NANOS = 250_000_000L;

    private final View root;

    private final ImageView blurView;

    private final PlayerView playerView;

    private final SettingsManager settings;

    private Player player;

    private boolean blur = false;

    private boolean running = false;

    private long lastUpdateNanos = 0L;

    /** Two bitmaps used alternately: the screen may still draw the previous one while the next is filled. */
    private final Bitmap[] bitmaps = new Bitmap[2];

    private int nextBitmap = 0;

    public PlayerBackground(View root, ImageView blurView, PlayerView playerView, SettingsManager settings) {
        this.root = root;
        this.blurView = blurView;
        this.playerView = playerView;
        this.settings = settings;
    }

    public void setPlayer(Player player) {
        this.player = player;
    }

    /** Reads the settings and shows the chosen background. Call again after the setting changed. */
    public void apply() {
        String mode = settings.getPlayerBackground();

        blur = SettingsManager.BACKGROUND_BLUR.equals(mode);
        blurView.setVisibility(blur ? View.VISIBLE : View.GONE);

        switch (mode) {
            case SettingsManager.BACKGROUND_COLOR:
                root.setBackgroundColor(settings.getPlayerBackgroundColor());
                break;
            case SettingsManager.BACKGROUND_BLACK:
                root.setBackgroundColor(COLOR_BLACK);
                break;
            default: //oled and blur (blur shows black until the first frame)
                root.setBackgroundColor(COLOR_OLED);
        }

        if (blur) {
            blurView.setRenderEffect(RenderEffect.createBlurEffect(30f, 30f, Shader.TileMode.CLAMP));
            blurView.setColorFilter(Color.argb(110, 0, 0, 0)); //a little darker than the video itself
        } else {
            blurView.setRenderEffect(null);
            blurView.setImageDrawable(null);
        }
        schedule();
    }

    public void start() {
        running = true;
        schedule();
    }

    public void stop() {
        running = false;
        Choreographer.getInstance().removeFrameCallback(frameCallback);
    }

    private void schedule() {
        Choreographer.getInstance().removeFrameCallback(frameCallback);
        if (running && blur) Choreographer.getInstance().postFrameCallback(frameCallback);
    }

    private final Choreographer.FrameCallback frameCallback = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            if (!running || !blur) return;

            boolean ready = player != null && player.getPlaybackState() == Player.STATE_READY;
            if (ready) {
                long interval = player.isPlaying() ? PLAYING_INTERVAL_NANOS : PAUSED_INTERVAL_NANOS;
                if (frameTimeNanos - lastUpdateNanos >= interval) {
                    lastUpdateNanos = frameTimeNanos;
                    updateBlur();
                }
            }
            Choreographer.getInstance().postFrameCallback(this);
        }
    };

    private void updateBlur() {
        View surface = playerView.getVideoSurfaceView();
        if (!(surface instanceof TextureView)) return;
        TextureView texture = (TextureView) surface;
        if (!texture.isAvailable() || texture.getWidth() <= 0 || texture.getHeight() <= 0) return;

        //nothing to show when the video covers the whole screen
        if (texture.getWidth() >= root.getWidth() - 2 && texture.getHeight() >= root.getHeight() - 2) return;

        int width = BLUR_BITMAP_WIDTH;
        int height = Math.max(1, Math.round(width * (float) texture.getHeight() / texture.getWidth()));

        Bitmap target = bitmaps[nextBitmap];
        if (target == null || target.getWidth() != width || target.getHeight() != height) {
            target = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            bitmaps[nextBitmap] = target;
        }

        Bitmap copy = texture.getBitmap(target); //fills the existing bitmap: no allocation per frame
        if (copy != null) {
            blurView.setImageBitmap(copy);
            nextBitmap = 1 - nextBitmap;
        }
    }

}
