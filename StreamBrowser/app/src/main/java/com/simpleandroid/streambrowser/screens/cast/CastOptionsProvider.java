package com.simpleandroid.streambrowser.screens.cast;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.gms.cast.CastMediaControlIntent;
import com.google.android.gms.cast.framework.CastOptions;
import com.google.android.gms.cast.framework.OptionsProvider;
import com.google.android.gms.cast.framework.SessionProvider;
import com.google.android.gms.cast.framework.media.CastMediaOptions;
import com.google.android.gms.cast.framework.media.MediaIntentReceiver;
import com.google.android.gms.cast.framework.media.NotificationOptions;

import java.util.Arrays;
import java.util.List;

import com.simpleandroid.streambrowser.R;
import com.simpleandroid.streambrowser.screens.main.MainActivity;
import com.simpleandroid.streambrowser.screens.settings.SettingsManager;

/** Referenced by name in the manifest. The Cast framework reads these options once, when it starts. */
public class CastOptionsProvider implements OptionsProvider {

    @NonNull
    @Override
    public CastOptions getCastOptions(@NonNull Context context) {
        SettingsManager settingsManager = new SettingsManager(context);

        //Google's Default Media Receiver: plays standard streams without a receiver app of our own
        String receiverApplicationId = CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID;

        int skipTime = settingsManager.getSkipTimeSeconds() * 1000;

        CastMediaOptions mediaOptions = new CastMediaOptions.Builder()
                .setNotificationOptions(createNotificationOptions(skipTime))
                .build();

        return new CastOptions.Builder()
                .setReceiverApplicationId(receiverApplicationId)
                .setCastMediaOptions(mediaOptions)
                .build();
    }

    @Nullable
    @Override
    public List<SessionProvider> getAdditionalSessionProviders(@NonNull Context context) {
        return null;
    }

    private NotificationOptions createNotificationOptions(int skipTime) {

        List<String> actions = Arrays.asList(
                MediaIntentReceiver.ACTION_REWIND,
                MediaIntentReceiver.ACTION_TOGGLE_PLAYBACK,
                MediaIntentReceiver.ACTION_FORWARD,
                MediaIntentReceiver.ACTION_STOP_CASTING
        );

        int[] compactActions = {0, 1, 2};

        return new NotificationOptions.Builder()
                .setActions(actions, compactActions)
                .setTargetActivityClassName(MainActivity.class.getName())
                .setSkipStepMs(skipTime)
                .setSmallIconDrawableResId(R.drawable.ic_notification)
                .build();
    }
}
