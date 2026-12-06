package com.simpleandroid.streambrowser.screens.settings;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.appcompat.app.AppCompatDelegate;

/** Typed access to all user settings (one SharedPreferences file). */
public class SettingsManager {

    private static final String FILE = "settings";

    /** Things about this installation, not about the user's choices: not part of the backup (see data_extraction_rules.xml). */
    private static final String STATE_FILE = "state";

    //browser
    public static final String KEY_DESKTOP_MODE = "desktop_mode";
    public static final String KEY_BLOCK_ADS = "block_ads";
    public static final String KEY_BLOCK_REDIRECTS = "block_redirects";
    public static final String KEY_SHOW_REDIRECT_MESSAGES = "show_redirect_messages";
    public static final String KEY_SEARCH_ENGINE = "search_engine";

    //installation state (file "state")
    public static final String KEY_NOTIFICATION_PERMISSION_ASKED = "notification_permission_asked";

    //playback
    public static final String KEY_RESUME_PLAYBACK = "resume_playback";
    public static final String KEY_USE_PROXY = "use_proxy";

    //customization
    public static final String KEY_THEME = "theme";
    public static final String KEY_PLAYER_BACKGROUND = "player_background";
    public static final String KEY_PLAYER_BACKGROUND_COLOR = "player_background_color";
    public static final String KEY_SKIP_TIME = "skip_time";
    public static final String KEY_SCRUB_PREVIEW = "scrub_preview";
    public static final String KEY_CONTROLS_TIMEOUT = "controls_timeout";
    public static final String KEY_SUBTITLE_SIZE = "subtitle_size";

    public static final String THEME_SYSTEM = "system";
    public static final String THEME_LIGHT = "light";
    public static final String THEME_DARK = "dark";

    public static final String BACKGROUND_BLACK = "black";
    public static final String BACKGROUND_OLED = "oled";
    public static final String BACKGROUND_BLUR = "blur";
    public static final String BACKGROUND_COLOR = "color";

    public static final int DEFAULT_BACKGROUND_COLOR = 0xFF0F2A4A;

    private final SharedPreferences preferences;

    private final SharedPreferences state;

    public SettingsManager(Context context) {
        preferences = context.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
        state = context.getApplicationContext().getSharedPreferences(STATE_FILE, Context.MODE_PRIVATE);
    }

    public SharedPreferences getPreferences() {
        return preferences;
    }

    //browser

    public boolean isDesktopMode() {
        return preferences.getBoolean(KEY_DESKTOP_MODE, false);
    }

    public void setDesktopMode(boolean value) {
        preferences.edit().putBoolean(KEY_DESKTOP_MODE, value).apply();
    }

    /** On by default: requests to known ad and tracking servers are blocked (see AdBlocker). */
    public boolean isBlockAds() {
        return preferences.getBoolean(KEY_BLOCK_ADS, true);
    }

    public void setBlockAds(boolean value) {
        preferences.edit().putBoolean(KEY_BLOCK_ADS, value).apply();
    }

    public boolean isBlockRedirects() {
        return preferences.getBoolean(KEY_BLOCK_REDIRECTS, true);
    }

    public void setBlockRedirects(boolean value) {
        preferences.edit().putBoolean(KEY_BLOCK_REDIRECTS, value).apply();
    }

    /** Off by default: blocked redirects are dropped silently. */
    public boolean isShowRedirectMessages() {
        return preferences.getBoolean(KEY_SHOW_REDIRECT_MESSAGES, false);
    }

    public void setShowRedirectMessages(boolean value) {
        preferences.edit().putBoolean(KEY_SHOW_REDIRECT_MESSAGES, value).apply();
    }

    public SearchEngine getSearchEngine() {
        return SearchEngine.fromId(preferences.getString(KEY_SEARCH_ENGINE, SearchEngine.DEFAULT.getId()));
    }

    public void setSearchEngine(SearchEngine engine) {
        preferences.edit().putString(KEY_SEARCH_ENGINE, engine.getId()).apply();
    }

    /**
     * True once the app asked for the notification permission on this phone (it asks only once). Kept apart from the
     * settings because the settings are restored from a backup, and the permission is not.
     */
    public boolean isNotificationPermissionAsked() {
        return state.getBoolean(KEY_NOTIFICATION_PERMISSION_ASKED, false);
    }

    public void setNotificationPermissionAsked(boolean value) {
        state.edit().putBoolean(KEY_NOTIFICATION_PERMISSION_ASKED, value).apply();
    }

    //playback

    public boolean isResumePlayback() {
        return preferences.getBoolean(KEY_RESUME_PLAYBACK, true);
    }

    public void setResumePlayback(boolean value) {
        preferences.edit().putBoolean(KEY_RESUME_PLAYBACK, value).apply();
    }

    public boolean isUseProxy() {
        return preferences.getBoolean(KEY_USE_PROXY, true);
    }

    public void setUseProxy(boolean value) {
        preferences.edit().putBoolean(KEY_USE_PROXY, value).apply();
    }

    //customization

    public String getTheme() {
        return preferences.getString(KEY_THEME, THEME_SYSTEM);
    }

    public void setTheme(String theme) {
        preferences.edit().putString(KEY_THEME, theme).apply();
        applyTheme();
    }

    public void applyTheme() {
        int mode;
        switch (getTheme()) {
            case THEME_LIGHT:
                mode = AppCompatDelegate.MODE_NIGHT_NO;
                break;
            case THEME_DARK:
                mode = AppCompatDelegate.MODE_NIGHT_YES;
                break;
            default:
                mode = AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
        }
        AppCompatDelegate.setDefaultNightMode(mode);
    }

    public String getPlayerBackground() {
        return preferences.getString(KEY_PLAYER_BACKGROUND, BACKGROUND_OLED);
    }

    public void setPlayerBackground(String value) {
        preferences.edit().putString(KEY_PLAYER_BACKGROUND, value).apply();
    }

    public int getPlayerBackgroundColor() {
        return preferences.getInt(KEY_PLAYER_BACKGROUND_COLOR, DEFAULT_BACKGROUND_COLOR);
    }

    public void setPlayerBackgroundColor(int color) {
        preferences.edit().putInt(KEY_PLAYER_BACKGROUND_COLOR, color).apply();
    }

    /** Seconds the rewind and forward buttons skip. */
    public int getSkipTimeSeconds() {
        return preferences.getInt(KEY_SKIP_TIME, 15);
    }

    public void setSkipTimeSeconds(int seconds) {
        preferences.edit().putInt(KEY_SKIP_TIME, seconds).apply();
    }

    public boolean isScrubPreview() {
        return preferences.getBoolean(KEY_SCRUB_PREVIEW, true);
    }

    public void setScrubPreview(boolean value) {
        preferences.edit().putBoolean(KEY_SCRUB_PREVIEW, value).apply();
    }

    /** Seconds until the player controls hide themselves. */
    public int getControlsTimeoutSeconds() {
        return preferences.getInt(KEY_CONTROLS_TIMEOUT, 4);
    }

    public void setControlsTimeoutSeconds(int seconds) {
        preferences.edit().putInt(KEY_CONTROLS_TIMEOUT, seconds).apply();
    }

    /** Text size of subtitles as fraction of the video height. */
    public float getSubtitleSizeFraction() {
        switch (preferences.getString(KEY_SUBTITLE_SIZE, "medium")) {
            case "small":
                return 0.04f;
            case "large":
                return 0.07f;
            case "xlarge":
                return 0.09f;
            default:
                return 0.0533f;
        }
    }

    public String getSubtitleSize() {
        return preferences.getString(KEY_SUBTITLE_SIZE, "medium");
    }

    public void setSubtitleSize(String value) {
        preferences.edit().putString(KEY_SUBTITLE_SIZE, value).apply();
    }

}
