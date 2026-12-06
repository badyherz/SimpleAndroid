package com.simpleandroid.streambrowser.screens.main;

import android.Manifest;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.fragment.app.Fragment;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.gms.cast.MediaStatus;
import com.google.android.gms.cast.framework.media.RemoteMediaClient;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.snackbar.Snackbar;

import org.json.JSONObject;

import java.util.List;

import com.simpleandroid.streambrowser.R;
import com.simpleandroid.streambrowser.screens.bookmark.BookmarksFragment;
import com.simpleandroid.streambrowser.screens.browser.BrowserViewModel;
import com.simpleandroid.streambrowser.screens.cast.CastFullControllerFragment;
import com.simpleandroid.streambrowser.screens.cast.CastManager;
import com.simpleandroid.streambrowser.screens.cast.CastViewModel;
import com.simpleandroid.streambrowser.screens.customize.CustomizeFragment;
import com.simpleandroid.streambrowser.screens.history.HistoryFragment;
import com.simpleandroid.streambrowser.screens.history.HistoryViewModel;
import com.simpleandroid.streambrowser.screens.settings.SettingsFragment;
import com.simpleandroid.streambrowser.screens.settings.SettingsManager;
import com.simpleandroid.streambrowser.screens.sheet.SheetManager;
import com.simpleandroid.streambrowser.screens.sheet.SheetRequest;
import com.simpleandroid.streambrowser.screens.stream.Stream;
import com.simpleandroid.streambrowser.screens.stream.StreamInfoFragment;
import com.simpleandroid.streambrowser.screens.stream.StreamViewModel;
import com.simpleandroid.streambrowser.screens.stream.StreamsFragment;
import com.simpleandroid.streambrowser.utils.AppUtils;

public class MainActivity extends AppCompatActivity {

    private static final long CAST_SAVE_INTERVAL_MS = 5000L;

    private BrowserViewModel browserViewModel;

    private HistoryViewModel historyViewModel;

    private MainViewModel mainViewModel;

    private CastViewModel castViewModel;

    private StreamViewModel streamViewModel;

    private SettingsManager settings;

    private SheetManager sheetManager;

    private BottomNavigationView bottomNavigation;

    private View rootView;

    private FloatingActionButton streamsButton;

    /** Without this permission (Android 13+) the notifications of the Cast proxy and of the Cast controls are not shown. */
    private final ActivityResultLauncher<String> notificationPermission =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);

        //After a restart of the screen (e.g. dark mode switch) the system restores the Cast mini controller without
        //its settings (they are only read when the layout is inflated) and it would crash: drop it, the layout adds a new one.
        if (savedInstanceState != null) {
            Fragment restoredMiniController = getSupportFragmentManager().findFragmentById(R.id.activity_main_container_minicontroller);
            if (restoredMiniController != null) {
                getSupportFragmentManager().beginTransaction().remove(restoredMiniController).commitNowAllowingStateLoss();
            }
        }

        setContentView(R.layout.activity_main);

        //the app draws behind the system bars: keep the content clear of them (and of the keyboard)
        View content = findViewById(R.id.activity_main_content);
        ViewCompat.setOnApplyWindowInsetsListener(content, (view, windowInsets) -> {
            Insets bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            Insets keyboard = windowInsets.getInsets(WindowInsetsCompat.Type.ime());
            view.setPadding(bars.left, bars.top, bars.right, Math.max(bars.bottom, keyboard.bottom));
            return WindowInsetsCompat.CONSUMED;
        });

        settings = new SettingsManager(this);

        browserViewModel = new ViewModelProvider(this).get(BrowserViewModel.class);
        browserViewModel.getStreams().observe(this, streams -> updateStreamsAvailable(streams.size()));

        historyViewModel = new ViewModelProvider(this).get(HistoryViewModel.class);

        rootView = findViewById(R.id.activity_main_layout_root);

        mainViewModel = new ViewModelProvider(this).get(MainViewModel.class);
        View sheetScrim = findViewById(R.id.activity_main_sheet_scrim);
        sheetScrim.setOnClickListener(view -> mainViewModel.closeSheet()); //a tap above the open sheet closes it
        mainViewModel.getCurrentSheet().observe(this, sheet -> {
            sheetScrim.setVisibility(sheet == null ? View.GONE : View.VISIBLE);
            if (sheet == null) {
                sheetManager.close();
            } else {
                sheetManager.open(sheet);
            }
        });
        mainViewModel.getSnackbarMessage().observe(this, request -> {
            if (request == null) return;
            mainViewModel.consumeSnackbar();

            Snackbar snackbar = Snackbar.make(rootView, request.getMessage(), Snackbar.LENGTH_LONG);
            if (request.getAction() != null) {
                snackbar.setAction(request.getAction().getMessage(), view -> request.getAction().getAction().run());
            }
            snackbar.show();
        });

        castViewModel = new ViewModelProvider(this).get(CastViewModel.class);
        castViewModel.getCastManager().setListener(castListener);

        streamViewModel = new ViewModelProvider(this).get(StreamViewModel.class);
        streamViewModel.getStreamRequest().observe(this, streamRequest -> {
            if (streamRequest != null) {
                streamViewModel.play(null);
                startStream(streamRequest.getStream());
            }
        });

        sheetManager = new SheetManager(this);
        sheetManager.setListener(new SheetManager.Listener() {
            @Override
            public void onOpen(SheetRequest sheetRequest) {
                if (sheetRequest.getFragmentClass() == StreamsFragment.class) {
                    clearNavigationSelection();
                }
            }

            @Override
            public void onRequestGoBack() {
                mainViewModel.goBackToPreviousSheet();
            }

            @Override
            public void onRequestClose() {
                mainViewModel.closeSheet();
            }

            @Override
            public void onClosed() {
                clearNavigationSelection();
                mainViewModel.closeSheet();
            }
        });

        streamsButton = findViewById(R.id.activity_main_button_streams);
        streamsButton.setOnClickListener(view -> onStreamsButtonClicked());
        updateStreamsAvailable(0);

        bottomNavigation = findViewById(R.id.activity_main_navigation_bottom);
        hideStreamsSlot();
        clearNavigationSelection();
        bottomNavigation.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            SheetRequest request;
            if (id == R.id.action_navigation_bookmarks) {
                request = new SheetRequest(BookmarksFragment.class);
            } else if (id == R.id.action_navigation_history) {
                request = new SheetRequest(HistoryFragment.class);
            } else if (id == R.id.action_navigation_customize) {
                request = new SheetRequest(CustomizeFragment.class);
            } else if (id == R.id.action_navigation_settings) {
                request = new SheetRequest(SettingsFragment.class);
            } else {
                return false;
            }
            mainViewModel.openSheet(request);
            return true;
        });

        //tapping the button of the open sheet closes it
        bottomNavigation.setOnItemReselectedListener(item -> {
            if (item.getItemId() != R.id.action_navigation_divider) mainViewModel.closeSheet();
        });

        getOnBackPressedDispatcher().addCallback(this, backPressedCallback);

        castViewModel.getCastManager().startSessionListener();

        if (savedInstanceState == null) askForNotificationPermissionOnce();
    }

    /** Asks once. If the user says no, the app does not ask again; the notifications are not needed to cast. */
    private void askForNotificationPermissionOnce() {
        if (settings.isNotificationPermissionAsked()) return;
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return;
        settings.setNotificationPermissionAsked(true);
        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS);
    }

    @Override
    protected void onDestroy() {
        if (castViewModel != null) castViewModel.getCastManager().stopSessionListener();
        super.onDestroy();
    }

    //navigation

    /**
     * The middle slot of the bar is only a gap for the streams button. It is also the item that is "selected"
     * when no other sheet is open, so its highlight would show up behind the streams button: hide it.
     */
    private void hideStreamsSlot() {
        View slot = bottomNavigation.findViewById(R.id.action_navigation_divider);
        if (slot == null && bottomNavigation.getChildCount() > 0 && bottomNavigation.getChildAt(0) instanceof ViewGroup) {
            ViewGroup items = (ViewGroup) bottomNavigation.getChildAt(0); //the item views, in the order of the menu
            if (items.getChildCount() > 2) slot = items.getChildAt(2);
        }
        if (slot != null) {
            //Fully transparent, not invisible: the bar sets the visibility of all its items again whenever the
            //selection changes, which would bring the highlight back. The gap stays, the streams button covers it.
            slot.setAlpha(0f);
            slot.setClickable(false);
        }
    }

    public void clearNavigationSelection() {
        bottomNavigation.setSelectedItemId(R.id.action_navigation_divider);
        hideStreamsSlot();
    }

    //streams button

    /** The stream that was shown in the small player when the streams button closed the sheet. */
    private Stream streamShownBeforeClosing;

    /**
     * The button that opened the streams sheet also closes it. Opening it again continues where the user was:
     * with the small player of the same stream, as long as that stream can still be reached (the page was not
     * changed). The back arrow of the small player leads to the list of streams, and closing from there
     * opens the list again.
     */
    private void onStreamsButtonClicked() {
        SheetRequest current = mainViewModel.getCurrentSheet().getValue();
        Class<?> currentClass = current != null ? current.getFragmentClass() : null;

        if (currentClass == StreamsFragment.class || currentClass == StreamInfoFragment.class) {
            streamShownBeforeClosing = currentClass == StreamInfoFragment.class ? streamViewModel.getInfoStream() : null;
            mainViewModel.closeSheet();
            return;
        }

        Stream stream = streamShownBeforeClosing;
        streamShownBeforeClosing = null;
        if (stream != null && isStreamReachable(stream)) {
            streamViewModel.setInfoStream(stream);
            mainViewModel.openSheet(new SheetRequest(StreamsFragment.class), new SheetRequest(StreamInfoFragment.class));
        } else {
            mainViewModel.openSheet(new SheetRequest(StreamsFragment.class));
        }
    }

    /** A stream of the page that is shown, or a local file. Streams of a page that was left are gone. */
    private boolean isStreamReachable(Stream stream) {
        if (stream.isLocalFile()) return true;
        List<Stream> found = browserViewModel.getStreams().getValue();
        return found != null && found.contains(stream);
    }

    //streams available

    private void updateStreamsAvailable(int count) {
        boolean available = count > 0;
        //green (the brand's second color, lighter in dark mode) when streams were found
        int background = available
                ? ContextCompat.getColor(this, R.color.md_secondary)
                : MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurfaceContainerHigh, 0);
        int icon = available
                ? ContextCompat.getColor(this, R.color.md_on_secondary)
                : MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, 0);
        streamsButton.setBackgroundTintList(ColorStateList.valueOf(background));
        streamsButton.setImageTintList(ColorStateList.valueOf(icon));
        streamsButton.setContentDescription(getResources().getQuantityString(R.plurals.streams_found, count, count));
    }

    //back button

    private long lastClickedBack = 0L;

    private final OnBackPressedCallback backPressedCallback = new OnBackPressedCallback(true) {
        @Override
        public void handleOnBackPressed() {

            if (mainViewModel.isSheetOpen()) {
                mainViewModel.goBackToPreviousSheet();
                return;
            }

            boolean success = browserViewModel.goBack();
            if (success) return;

            int delay = getResources().getInteger(R.integer.back_click_close_delay);

            long now = System.currentTimeMillis();
            if (now - lastClickedBack < delay) {
                finishAffinity();
                return;
            }

            lastClickedBack = now;
            mainViewModel.showSnackbar(new SnackbarRequest(getString(R.string.toast_close_app)));

        }
    };

    //cast

    /** Looks up where the user stopped (and puts the stream in the history), then casts it from there. */
    private void startStream(Stream stream) {
        browserViewModel.requestPauseMedia(); //the page's own video would play next to the cast one
        historyViewModel.recordPlay(stream, settings.isResumePlayback(), position -> {
            stream.setStartTime(position != null ? position : 0L);
            castViewModel.getCastManager().requestStream(this, stream);
        });
    }

    private String castingUrl;

    private long lastCastSave = 0L;

    private final CastManager.Listener castListener = new CastManager.Listener() {

        @Override
        public void onSessionUpdate(CastManager.SessionStatus sessionStatus, Object... data) {
            if (sessionStatus == CastManager.SessionStatus.STARTING) {
                mainViewModel.showSnackbar(new SnackbarRequest(getString(R.string.cast_session_starting)));
            }
        }

        @Override
        public void onPlaybackRequested(Stream stream) {
            mainViewModel.showSnackbar(new SnackbarRequest(getString(R.string.cast_playback_requested)));
        }

        @Override
        public void onPlaybackStarted(Stream stream, String error) {

            if (error != null) {
                mainViewModel.closeSheet(CastFullControllerFragment.class);

                mainViewModel.showSnackbar(new SnackbarRequest(getString(R.string.snackbar_play_error_message, error)));

                boolean proxyEnabled = settings.isUseProxy();
                if (!proxyEnabled || stream.useProxy() || !castViewModel.getCastManager().isAvailable()) {
                    return; //streaming through the proxy is off, or the stream already plays through it
                }

                //try again through the proxy
                stream.setUseProxy(true);
                startStream(stream);

                return;
            }

            castingUrl = stream.getStreamUrl();
            mainViewModel.openSheet(new SheetRequest(CastFullControllerFragment.class));
        }

        @Override
        public void onPlaybackUpdate(RemoteMediaClient remoteMediaClient, int stateId) {

            if (stateId == MediaStatus.PLAYER_STATE_IDLE) {
                mainViewModel.closeSheet(CastFullControllerFragment.class);

                if (castingUrl != null && remoteMediaClient.getIdleReason() == MediaStatus.IDLE_REASON_FINISHED) {
                    historyViewModel.savePosition(castingUrl, 0L, remoteMediaClient.getStreamDuration()); //finished: start over next time
                }
                castingUrl = null;
                return;
            }

            if (remoteMediaClient.getMediaInfo() == null) return;

            String url = castingUrl;
            if (url == null) {
                try {
                    JSONObject data = remoteMediaClient.getMediaInfo().getCustomData();
                    url = data != null ? data.optString("streamUrl", null) : null;
                } catch (Exception e) {
                    AppUtils.log("onPlaybackUpdate getCustomData()", e);
                }
            }
            if (url == null) return;

            long now = System.currentTimeMillis();
            boolean paused = stateId == MediaStatus.PLAYER_STATE_PAUSED;
            if (!paused && now - lastCastSave < CAST_SAVE_INTERVAL_MS) return;
            lastCastSave = now;

            boolean live = remoteMediaClient.isLiveStream();
            long position = live ? -1 : remoteMediaClient.getApproximateStreamPosition();
            long duration = live ? -1 : remoteMediaClient.getStreamDuration();
            historyViewModel.savePosition(url, position, duration);
        }
    };

}
