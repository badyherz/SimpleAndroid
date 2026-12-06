package com.simpleandroid.streambrowser.screens.player;

import android.os.Bundle;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.ui.PlayerView;
import androidx.media3.ui.SubtitleView;

import org.json.JSONObject;

import com.simpleandroid.streambrowser.R;
import com.simpleandroid.streambrowser.screens.settings.SettingsManager;
import com.simpleandroid.streambrowser.screens.stream.Stream;
import com.simpleandroid.streambrowser.utils.AppUtils;
import com.simpleandroid.streambrowser.utils.ColorPicker;
import com.simpleandroid.streambrowser.utils.ResumeRules;
import com.simpleandroid.streambrowser.utils.async.Async;

/**
 * The full screen player. The system bars stay hidden (swipe in from the screen edge to show them);
 * the player settings open inside this screen and do not bring the bars back.
 */
@androidx.annotation.OptIn(markerClass = UnstableApi.class)
public class PlayerActivity extends AppCompatActivity implements PlayerSettingsPanel.Listener {

    public static final String EXTRA_STREAM = "stream";

    private static final long BANNER_MS = 6000L;

    private PlayerViewModel playerViewModel;

    private SettingsManager settings;

    private Stream stream;

    private FrameLayout root;

    private PlayerView video;

    private PlayerGestureLayout gestureLayout;

    private PlayerBackground background;

    private PlayerSettingsPanel settingsPanel;

    private ScrubPreview scrubPreview;

    private TextView banner;

    private Player player;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_player);
        hideSystemBars();

        try {
            stream = Stream.fromJson(new JSONObject(getIntent().getStringExtra(EXTRA_STREAM)));
        } catch (Exception e) {
            AppUtils.log("PlayerActivity: no valid stream", e);
            finish();
            return;
        }

        settings = new SettingsManager(this);
        playerViewModel = new ViewModelProvider(this).get(PlayerViewModel.class);

        root = findViewById(R.id.activity_player_root);
        video = findViewById(R.id.activity_player_video);
        gestureLayout = findViewById(R.id.activity_player_gestures);
        banner = findViewById(R.id.activity_player_banner);

        setUpVideoView();

        gestureLayout.attach(video);

        background = new PlayerBackground(root, findViewById(R.id.activity_player_blur), video, settings);
        background.apply();

        settingsPanel = new PlayerSettingsPanel(findViewById(R.id.activity_player_settings), settings, this);

        scrubPreview = new ScrubPreview(this, root, video, settings);

        //the gear and CC buttons would open popup windows (which bring the system bars back): use the panel
        View gearButton = video.findViewById(androidx.media3.ui.R.id.exo_settings);
        if (gearButton != null) gearButton.setOnClickListener(v -> settingsPanel.show());
        View subtitleButton = video.findViewById(androidx.media3.ui.R.id.exo_subtitle);
        if (subtitleButton != null) subtitleButton.setOnClickListener(v -> settingsPanel.showSubtitlesPage());

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (settingsPanel.isShowing()) {
                    settingsPanel.onBack();
                } else {
                    finish();
                }
            }
        });
    }

    private void setUpVideoView() {
        video.setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS);
        video.setControllerShowTimeoutMs(settings.getControlsTimeoutSeconds() * 1000);
        video.setShowSubtitleButton(true);
        video.setFullscreenButtonClickListener(isFullScreen -> finish()); //back to the small view in the sheet
        PlayerUi.setFullscreenIcon(video, true);

        SubtitleView subtitleView = video.getSubtitleView();
        if (subtitleView != null) {
            subtitleView.setFractionalTextSize(settings.getSubtitleSizeFraction());
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (stream == null) return;

        player = playerViewModel.start(stream, true, this::showResumedBanner);
        player.addListener(playerListener);

        video.setPlayer(player);
        settingsPanel.setPlayer(player);
        background.setPlayer(player);
        background.start();
        scrubPreview.setPlayer(player, stream);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (playerViewModel != null) playerViewModel.saveProgressNow();
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (stream == null) return;

        scrubPreview.release();
        background.stop();
        settingsPanel.setPlayer(null);
        video.setPlayer(null);
        if (player != null) player.removeListener(playerListener);
        player = null;
        playerViewModel.stop();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemBars();
    }

    private void hideSystemBars() {
        WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        controller.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        controller.hide(WindowInsetsCompat.Type.systemBars());
    }

    //player events

    private final Player.Listener playerListener = new Player.Listener() {
        @Override
        public void onVideoSizeChanged(VideoSize videoSize) {
            gestureLayout.onVideoSizeChanged();
        }

        @Override
        public void onPlayerError(PlaybackException error) {
            AppUtils.log("onPlayerError", error);
            if (PlaybackErrors.isStreamGone(error)) {
                //retrying does not help: the address has expired
                showBanner(getString(R.string.player_error_gone), PlayerActivity.this::hideBanner);
                return;
            }
            boolean decoder = error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED
                    || error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED;
            String message = getString(decoder ? R.string.player_error_decoder : R.string.player_error, error.getErrorCodeName());
            showBanner(message, () -> {
                if (player != null) {
                    player.prepare();
                    player.play();
                }
                hideBanner();
            });
        }
    };

    //banner (resume info and errors)

    private final Runnable hideBannerRunnable = this::hideBanner;

    private void showResumedBanner(long positionMs) {
        showBanner(getString(R.string.player_resumed, ResumeRules.formatTime(positionMs)), () -> {
            if (player != null) player.seekTo(0);
            hideBanner();
        });
    }

    private void showBanner(String text, Runnable onClick) {
        banner.removeCallbacks(hideBannerRunnable);
        banner.setText(text);
        banner.setOnClickListener(v -> onClick.run());
        banner.setVisibility(View.VISIBLE);
        banner.postDelayed(hideBannerRunnable, BANNER_MS);
    }

    private void hideBanner() {
        banner.removeCallbacks(hideBannerRunnable);
        banner.setVisibility(View.GONE);
    }

    //settings panel callbacks

    @Override
    public void onBackgroundChanged() {
        background.apply();
    }

    @Override
    public void onPickBackgroundColor() {
        ColorPicker.show(this, settings.getPlayerBackgroundColor(), true, color -> {
            settings.setPlayerBackgroundColor(color);
            settings.setPlayerBackground(SettingsManager.BACKGROUND_COLOR);
            background.apply();
            Async.executeOnMainThread(this::hideSystemBars);
        });
    }

    @Override
    public void onResetZoom() {
        gestureLayout.resetZoom(true);
    }

}
