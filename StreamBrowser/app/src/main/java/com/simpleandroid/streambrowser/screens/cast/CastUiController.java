package com.simpleandroid.streambrowser.screens.cast;

import android.app.Activity;
import android.content.Context;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.google.android.gms.cast.framework.media.uicontroller.UIMediaController;

import com.simpleandroid.streambrowser.R;
import com.simpleandroid.streambrowser.screens.settings.SettingsManager;

public class CastUiController extends UIMediaController {

    private final CastManager castManager;

    private final Drawable unMuteDrawable, muteDrawable;

    public CastUiController(Activity activity, CastManager castManager) {
        super(activity);

        this.castManager = castManager;

        this.unMuteDrawable = ContextCompat.getDrawable(activity, R.drawable.icon_control_unmute);
        this.muteDrawable = ContextCompat.getDrawable(activity, R.drawable.icon_control_mute);
    }

    public void bindViewToRewind(View view) {
        int skipTime = new SettingsManager(view.getContext()).getSkipTimeSeconds();
        bindViewToRewind(view, skipTime * 1000L);
    }

    public void bindViewToForward(View view) {
        int skipTime = new SettingsManager(view.getContext()).getSkipTimeSeconds();
        bindViewToForward(view, skipTime * 1000L);
    }

    @Override
    protected void onMuteToggleClicked(@NonNull ImageView imageView) {
        super.onMuteToggleClicked(imageView);

        if (castManager.isMute()) {
            imageView.setImageDrawable(unMuteDrawable);
        } else {
            imageView.setImageDrawable(muteDrawable);
        }
    }

    @Override
    protected void onForwardClicked(@NonNull View view, long skipStepMs) {
        super.onForwardClicked(view, skipStepMs);

        castManager.seekToLive();
    }

    public void bindImageViewToPlayPauseButton(ImageView imageView, View loadingIndicator) {
        Context context = imageView.getContext();
        Drawable playDrawable = ContextCompat.getDrawable(context, R.drawable.icon_control_play);
        Drawable pauseDrawable = ContextCompat.getDrawable(context, R.drawable.icon_control_pause);
        bindImageViewToPlayPauseToggle(imageView, playDrawable, pauseDrawable, null, loadingIndicator, true);
    }

    public void bindViewToStopButton(View view) {
        view.setOnClickListener(v -> castManager.stopStream());
    }

    public void bindViewToDisconnectButton(View view) {
        view.setOnClickListener(v -> castManager.disconnect());
    }
}
