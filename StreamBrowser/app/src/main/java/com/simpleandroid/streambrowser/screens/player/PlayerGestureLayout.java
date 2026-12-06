package com.simpleandroid.streambrowser.screens.player;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Color;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.ui.PlayerView;

/**
 * Pinch gestures for the video:
 * <ul>
 *   <li>Spread two fingers: the video fills the screen (a little of it is cut off). Keep spreading to zoom further.</li>
 *   <li>Zoomed in: drag with one finger to look around.</li>
 *   <li>Pinch two fingers together: back to "fill the screen", pinch again: back to the normal view.</li>
 * </ul>
 * Only the video surface is scaled; the controls and subtitles stay where they are.
 */
@androidx.annotation.OptIn(markerClass = UnstableApi.class)
public class PlayerGestureLayout extends FrameLayout {

    private static final float MAX_ZOOM_FACTOR = 4f; //relative to the "fill" scale
    private static final float SNAP_TOLERANCE = 0.03f;
    private static final long ANIMATION_MS = 220L;

    private enum Mode {FIT, FILL, ZOOM}

    private PlayerView playerView;

    private View surface;

    private View contentFrame;

    private float scale = 1f;
    private float translateX = 0f;
    private float translateY = 0f;

    private final ScaleGestureDetector scaleDetector;
    private final int touchSlop;

    private boolean scaling = false;
    private float startScale = 1f;
    private float gestureFactor = 1f;
    private Mode startMode = Mode.FIT;

    private float downX, downY, lastX, lastY;
    private boolean panning = false;
    private boolean downInControlsZone = false;

    private ValueAnimator animator;

    public PlayerGestureLayout(@NonNull Context context) {
        this(context, null);
    }

    public PlayerGestureLayout(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        scaleDetector = new ScaleGestureDetector(context, new ScaleListener());
        scaleDetector.setQuickScaleEnabled(false);
        scaleDetector.setStylusScaleEnabled(false);
        setClipChildren(false);
    }

    /** Call once with the player view that is a child of this layout. */
    public void attach(PlayerView view) {
        this.playerView = view;
        this.surface = view.getVideoSurfaceView();
        this.contentFrame = view.findViewById(androidx.media3.ui.R.id.exo_content_frame);

        view.setClipChildren(false);
        if (contentFrame instanceof ViewGroup) ((ViewGroup) contentFrame).setClipChildren(false);

        //the shutter would show a black rectangle that does not follow the zoom
        view.setShutterBackgroundColor(Color.TRANSPARENT);
        view.setKeepContentOnPlayerReset(true);
    }

    /** Call when the size of the video changes: the zoom starts from the normal view again. */
    public void onVideoSizeChanged() {
        post(() -> resetZoom(false));
    }

    public void resetZoom(boolean animate) {
        setTransform(1f, 0f, 0f, animate);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w != oldw || h != oldh) post(() -> resetZoom(false));
    }

    //geometry

    /** The scale that makes the video cover the whole screen. */
    private float fillScale() {
        if (contentFrame == null) return 1f;
        float frameWidth = contentFrame.getWidth();
        float frameHeight = contentFrame.getHeight();
        if (frameWidth <= 0 || frameHeight <= 0 || getWidth() <= 0 || getHeight() <= 0) return 1f;
        return Math.max(getWidth() / frameWidth, getHeight() / frameHeight);
    }

    private float maxScale() {
        return Math.max(fillScale() * MAX_ZOOM_FACTOR, 2f);
    }

    private float maxTranslateX(float forScale) {
        if (contentFrame == null) return 0f;
        return Math.max(0f, (contentFrame.getWidth() * forScale - getWidth()) / 2f);
    }

    private float maxTranslateY(float forScale) {
        if (contentFrame == null) return 0f;
        return Math.max(0f, (contentFrame.getHeight() * forScale - getHeight()) / 2f);
    }

    private Mode modeOf(float value) {
        float fill = fillScale();
        if (value <= 1f + SNAP_TOLERANCE) return Mode.FIT;
        if (fill > 1f + SNAP_TOLERANCE && Math.abs(value - fill) <= fill * SNAP_TOLERANCE) return Mode.FILL;
        if (fill <= 1f + SNAP_TOLERANCE) return Mode.ZOOM;
        return value < fill ? Mode.FIT : Mode.ZOOM;
    }

    private boolean canPan() {
        return maxTranslateX(scale) > 1f || maxTranslateY(scale) > 1f;
    }

    //transform

    private void setTransform(float newScale, float newX, float newY, boolean animate) {
        if (surface == null) return;
        if (animator != null) animator.cancel();

        float targetScale = Math.max(1f, Math.min(newScale, maxScale()));
        float targetX = Math.max(-maxTranslateX(targetScale), Math.min(newX, maxTranslateX(targetScale)));
        float targetY = Math.max(-maxTranslateY(targetScale), Math.min(newY, maxTranslateY(targetScale)));

        if (!animate) {
            applyTransform(targetScale, targetX, targetY);
            return;
        }

        float fromScale = scale, fromX = translateX, fromY = translateY;
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(ANIMATION_MS);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(a -> {
            float t = (float) a.getAnimatedValue();
            applyTransform(
                    fromScale + (targetScale - fromScale) * t,
                    fromX + (targetX - fromX) * t,
                    fromY + (targetY - fromY) * t
            );
        });
        animator.start();
    }

    private void applyTransform(float newScale, float newX, float newY) {
        scale = newScale;
        translateX = newX;
        translateY = newY;
        surface.setScaleX(newScale);
        surface.setScaleY(newScale);
        surface.setTranslationX(newX);
        surface.setTranslationY(newY);
    }

    //touch

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        scaleDetector.onTouchEvent(event); //always watch: the detector needs every event from the first finger on
        return super.dispatchTouchEvent(event);
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = lastX = event.getX();
                downY = lastY = event.getY();
                panning = false;
                //do not steal drags that start on the seek bar area while the controls are visible
                downInControlsZone = playerView != null && playerView.isControllerFullyVisible()
                        && event.getY() > getHeight() * 0.65f;
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                return true; //two fingers: this is a pinch
            case MotionEvent.ACTION_MOVE:
                if (event.getPointerCount() == 1 && !downInControlsZone && canPan()) {
                    float dx = event.getX() - downX;
                    float dy = event.getY() - downY;
                    if (Math.hypot(dx, dy) > touchSlop) {
                        panning = true;
                        lastX = event.getX();
                        lastY = event.getY();
                        return true;
                    }
                }
                break;
            default:
                break;
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_MOVE:
                if (panning && event.getPointerCount() == 1 && !scaling) {
                    float dx = event.getX() - lastX;
                    float dy = event.getY() - lastY;
                    lastX = event.getX();
                    lastY = event.getY();
                    setTransform(scale, translateX + dx, translateY + dy, false);
                }
                break;
            case MotionEvent.ACTION_POINTER_UP:
                //the remaining finger must not make the picture jump: continue panning from where it is
                int remaining = event.getActionIndex() == 0 ? 1 : 0;
                if (remaining < event.getPointerCount()) {
                    lastX = event.getX(remaining);
                    lastY = event.getY(remaining);
                    downX = lastX;
                    downY = lastY;
                    panning = false;
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                panning = false;
                break;
            default:
                break;
        }
        return true;
    }

    private class ScaleListener extends ScaleGestureDetector.SimpleOnScaleGestureListener {

        @Override
        public boolean onScaleBegin(@NonNull ScaleGestureDetector detector) {
            if (surface == null) return false;
            if (animator != null) animator.cancel();
            scaling = true;
            startScale = scale;
            startMode = modeOf(scale);
            gestureFactor = 1f;
            return true;
        }

        @Override
        public boolean onScale(@NonNull ScaleGestureDetector detector) {
            gestureFactor *= detector.getScaleFactor();
            float live = Math.max(1f, Math.min(startScale * gestureFactor, maxScale()));
            setTransform(live, translateX * (live / Math.max(scale, 0.01f)), translateY * (live / Math.max(scale, 0.01f)), false);
            return true;
        }

        @Override
        public void onScaleEnd(@NonNull ScaleGestureDetector detector) {
            scaling = false;
            panning = false;

            float fill = fillScale();
            boolean hasFill = fill > 1f + SNAP_TOLERANCE;

            if (gestureFactor > 1.08f) { //spread
                if (scale >= fill * 1.12f || !hasFill && scale > 1f + SNAP_TOLERANCE) {
                    setTransform(scale, translateX, translateY, true); //free zoom: stay where the fingers left it
                } else {
                    setTransform(hasFill ? fill : 1f, 0f, 0f, true); //snap to "fill the screen"
                }
            } else if (gestureFactor < 0.92f) { //pinch
                if (startMode == Mode.ZOOM && hasFill) {
                    setTransform(fill, 0f, 0f, true); //first pinch: fill the screen
                } else {
                    setTransform(1f, 0f, 0f, true); //second pinch: normal view
                }
            } else { //too small to count: back to where it was
                setTransform(startScale, translateX, translateY, true);
            }
        }
    }

}
