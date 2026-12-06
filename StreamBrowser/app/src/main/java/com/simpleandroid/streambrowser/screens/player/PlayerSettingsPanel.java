package com.simpleandroid.streambrowser.screens.player;

import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.Player;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.TrackSelectionParameters;
import androidx.media3.common.Tracks;
import androidx.media3.common.util.UnstableApi;

import com.google.android.material.materialswitch.MaterialSwitch;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.simpleandroid.streambrowser.R;
import com.simpleandroid.streambrowser.screens.settings.SettingsManager;

/**
 * The settings of the player (speed, quality, audio, subtitles, background). It is a view inside the player
 * screen and not a popup window or dialog: a separate window would make Android show the status and navigation
 * bars again. The bars still appear when the user swipes in from the screen edge.
 */
@androidx.annotation.OptIn(markerClass = UnstableApi.class)
public class PlayerSettingsPanel {

    public interface Listener {
        /** The background setting was changed in the panel. */
        void onBackgroundChanged();

        /** The panel asks for the color picker. */
        void onPickBackgroundColor();

        void onResetZoom();
    }

    private static final float[] SPEEDS = {0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f};

    private final Context context;

    private final View panelRoot;

    private final TextView titleText;

    private final ImageButton backButton;

    private final LinearLayout content;

    private final SettingsManager settings;

    private final Listener listener;

    @Nullable
    private Player player;

    /** The page that is shown: null = main page. */
    private Runnable currentPage;

    public PlayerSettingsPanel(View panelRoot, SettingsManager settings, Listener listener) {
        this.panelRoot = panelRoot;
        this.context = panelRoot.getContext();
        this.settings = settings;
        this.listener = listener;

        titleText = panelRoot.findViewById(R.id.player_settings_text_title);
        backButton = panelRoot.findViewById(R.id.player_settings_button_back);
        content = panelRoot.findViewById(R.id.player_settings_content);
        ImageButton closeButton = panelRoot.findViewById(R.id.player_settings_button_close);

        closeButton.setOnClickListener(v -> hide());
        backButton.setOnClickListener(v -> showMain());
        //a tap on the dimmed area closes the panel; taps on the panel itself must not
        panelRoot.setOnClickListener(v -> hide());
        panelRoot.findViewById(R.id.player_settings_card).setOnClickListener(v -> {
        });
    }

    public void setPlayer(@Nullable Player player) {
        this.player = player;
    }

    public boolean isShowing() {
        return panelRoot.getVisibility() == View.VISIBLE;
    }

    public void show() {
        showMain();
        panelRoot.setVisibility(View.VISIBLE);
    }

    /** Opens the panel directly at the subtitle choice (the CC button of the player). */
    public void showSubtitlesPage() {
        showSubtitles();
        panelRoot.setVisibility(View.VISIBLE);
    }

    public void hide() {
        panelRoot.setVisibility(View.GONE);
    }

    /** Back button: one page back, or close. */
    public void onBack() {
        if (currentPage != null) showMain();
        else hide();
    }

    //pages

    private void beginPage(int titleRes, boolean main, Runnable page) {
        titleText.setText(titleRes);
        backButton.setVisibility(main ? View.INVISIBLE : View.VISIBLE);
        currentPage = main ? null : page;
        content.removeAllViews();
    }

    private void showMain() {
        beginPage(R.string.player_settings_title, true, null);

        addRow(context.getString(R.string.player_settings_speed), formatSpeed(getSpeed()), this::showSpeed);

        if (hasTracks(C.TRACK_TYPE_VIDEO)) {
            addRow(context.getString(R.string.player_settings_quality), getSelectedVideoLabel(), this::showQuality);
        }
        if (hasTracks(C.TRACK_TYPE_AUDIO)) {
            addRow(context.getString(R.string.player_settings_audio), getSelectedLabel(C.TRACK_TYPE_AUDIO), this::showAudio);
        }
        if (hasTracks(C.TRACK_TYPE_TEXT)) {
            addRow(context.getString(R.string.player_settings_subtitles), getSelectedSubtitleLabel(), this::showSubtitles);
        }

        addRow(context.getString(R.string.player_settings_background), getBackgroundLabel(), this::showBackground);

        addSwitch(context.getString(R.string.player_settings_scrub_preview), settings.isScrubPreview(), checked -> settings.setScrubPreview(checked));

        addRow(context.getString(R.string.player_settings_reset_zoom), "", () -> {
            listener.onResetZoom();
            hide();
        });
    }

    private void showSpeed() {
        beginPage(R.string.player_settings_speed, false, this::showSpeed);
        float current = getSpeed();
        for (float speed : SPEEDS) {
            addCheckRow(formatSpeed(speed), Math.abs(speed - current) < 0.01f, () -> {
                if (player != null) player.setPlaybackSpeed(speed);
                showMain();
            });
        }
    }

    private void showQuality() {
        beginPage(R.string.player_settings_quality, false, this::showQuality);
        addCheckRow(context.getString(R.string.player_settings_auto), !hasOverride(C.TRACK_TYPE_VIDEO), () -> {
            clearOverride(C.TRACK_TYPE_VIDEO);
            showMain();
        });
        for (TrackChoice choice : getTrackChoices(C.TRACK_TYPE_VIDEO)) {
            addCheckRow(choice.label, choice.selected && hasOverride(C.TRACK_TYPE_VIDEO), () -> {
                setOverride(choice);
                showMain();
            });
        }
    }

    private void showAudio() {
        beginPage(R.string.player_settings_audio, false, this::showAudio);
        addCheckRow(context.getString(R.string.player_settings_auto), !hasOverride(C.TRACK_TYPE_AUDIO), () -> {
            clearOverride(C.TRACK_TYPE_AUDIO);
            showMain();
        });
        for (TrackChoice choice : getTrackChoices(C.TRACK_TYPE_AUDIO)) {
            addCheckRow(choice.label, choice.selected && hasOverride(C.TRACK_TYPE_AUDIO), () -> {
                setOverride(choice);
                showMain();
            });
        }
    }

    private void showSubtitles() {
        beginPage(R.string.player_settings_subtitles, false, this::showSubtitles);
        boolean disabled = player == null || player.getTrackSelectionParameters().disabledTrackTypes.contains(C.TRACK_TYPE_TEXT);
        addCheckRow(context.getString(R.string.player_settings_off), disabled, () -> {
            if (player != null) {
                player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                        .build());
            }
            showMain();
        });
        for (TrackChoice choice : getTrackChoices(C.TRACK_TYPE_TEXT)) {
            addCheckRow(choice.label, !disabled && choice.selected, () -> {
                if (player != null) {
                    player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                            .setOverrideForType(new TrackSelectionOverride(choice.group.getMediaTrackGroup(), choice.trackIndex))
                            .build());
                }
                showMain();
            });
        }
    }

    private void showBackground() {
        beginPage(R.string.player_settings_background, false, this::showBackground);
        String current = settings.getPlayerBackground();
        addBackgroundRow(R.string.background_black, SettingsManager.BACKGROUND_BLACK, current);
        addBackgroundRow(R.string.background_oled, SettingsManager.BACKGROUND_OLED, current);
        addBackgroundRow(R.string.background_blur, SettingsManager.BACKGROUND_BLUR, current);
        addCheckRow(context.getString(R.string.background_color), SettingsManager.BACKGROUND_COLOR.equals(current), () -> {
            settings.setPlayerBackground(SettingsManager.BACKGROUND_COLOR);
            listener.onBackgroundChanged();
            listener.onPickBackgroundColor();
            showBackground();
        });
    }

    private void addBackgroundRow(int labelRes, String value, String current) {
        addCheckRow(context.getString(labelRes), value.equals(current), () -> {
            settings.setPlayerBackground(value);
            listener.onBackgroundChanged();
            showBackground();
        });
    }

    //state helpers

    private float getSpeed() {
        return player != null ? player.getPlaybackParameters().speed : 1f;
    }

    private static String formatSpeed(float speed) {
        return (speed == (int) speed ? String.valueOf((int) speed) : String.format(Locale.ROOT, "%s", speed)) + "×";
    }

    private String getBackgroundLabel() {
        switch (settings.getPlayerBackground()) {
            case SettingsManager.BACKGROUND_BLACK:
                return context.getString(R.string.background_black);
            case SettingsManager.BACKGROUND_BLUR:
                return context.getString(R.string.background_blur);
            case SettingsManager.BACKGROUND_COLOR:
                return context.getString(R.string.background_color);
            default:
                return context.getString(R.string.background_oled);
        }
    }

    //tracks

    private static class TrackChoice {
        Tracks.Group group;
        int trackIndex;
        String label;
        boolean selected;
    }

    private boolean hasTracks(int type) {
        return !getTrackChoices(type).isEmpty();
    }

    private List<TrackChoice> getTrackChoices(int type) {
        List<TrackChoice> choices = new ArrayList<>();
        if (player == null) return choices;

        int counter = 1;
        for (Tracks.Group group : player.getCurrentTracks().getGroups()) {
            if (group.getType() != type) continue;
            for (int i = 0; i < group.length; i++) {
                if (!group.isTrackSupported(i)) continue;
                TrackChoice choice = new TrackChoice();
                choice.group = group;
                choice.trackIndex = i;
                choice.selected = group.isTrackSelected(i);
                choice.label = describe(group.getTrackFormat(i), type, counter++);
                choices.add(choice);
            }
        }

        if (type == C.TRACK_TYPE_VIDEO) { //best quality first
            choices.sort((a, b) -> Integer.compare(b.group.getTrackFormat(b.trackIndex).height, a.group.getTrackFormat(a.trackIndex).height));
        }
        return choices;
    }

    private String describe(Format format, int type, int number) {
        if (type == C.TRACK_TYPE_VIDEO) {
            if (format.height > 0) {
                String label = format.height + "p";
                if (format.bitrate > 0) label += String.format(Locale.ROOT, " (%.1f Mbps)", format.bitrate / 1_000_000.0);
                return label;
            }
            return format.bitrate > 0 ? String.format(Locale.ROOT, "%.1f Mbps", format.bitrate / 1_000_000.0) : "#" + number;
        }

        StringBuilder builder = new StringBuilder();
        if (format.label != null && !format.label.isEmpty()) {
            builder.append(format.label);
        } else if (format.language != null && !format.language.equals(C.LANGUAGE_UNDETERMINED)) {
            builder.append(new Locale(format.language).getDisplayLanguage());
        }
        if (builder.length() == 0) builder.append(context.getString(R.string.player_settings_track, number));
        if (type == C.TRACK_TYPE_AUDIO && format.channelCount > 2) builder.append(" (").append(format.channelCount).append(" ch)");
        return builder.toString();
    }

    private boolean hasOverride(int type) {
        if (player == null) return false;
        for (TrackSelectionOverride override : player.getTrackSelectionParameters().overrides.values()) {
            if (override.getType() == type) return true;
        }
        return false;
    }

    private void clearOverride(int type) {
        if (player == null) return;
        player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                .clearOverridesOfType(type)
                .build());
    }

    private void setOverride(TrackChoice choice) {
        if (player == null) return;
        TrackSelectionParameters.Builder builder = player.getTrackSelectionParameters().buildUpon();
        builder.setOverrideForType(new TrackSelectionOverride(choice.group.getMediaTrackGroup(), choice.trackIndex));
        player.setTrackSelectionParameters(builder.build());
    }

    private String getSelectedLabel(int type) {
        if (!hasOverride(type)) return context.getString(R.string.player_settings_auto);
        for (TrackChoice choice : getTrackChoices(type)) {
            if (choice.selected) return choice.label;
        }
        return context.getString(R.string.player_settings_auto);
    }

    private String getSelectedVideoLabel() {
        return getSelectedLabel(C.TRACK_TYPE_VIDEO);
    }

    private String getSelectedSubtitleLabel() {
        if (player == null || player.getTrackSelectionParameters().disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)) {
            return context.getString(R.string.player_settings_off);
        }
        for (TrackChoice choice : getTrackChoices(C.TRACK_TYPE_TEXT)) {
            if (choice.selected) return choice.label;
        }
        return context.getString(R.string.player_settings_off);
    }

    //row views

    private int dp(int value) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, context.getResources().getDisplayMetrics());
    }

    private int themeColor(int attr) {
        TypedValue typedValue = new TypedValue();
        context.getTheme().resolveAttribute(attr, typedValue, true);
        return typedValue.data;
    }

    private TextView createText(CharSequence text, int styleAttr) {
        TextView textView = new TextView(context);
        textView.setText(text);
        textView.setTextAppearance(styleAttr);
        return textView;
    }

    private LinearLayout createRow() {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(52));
        row.setPadding(dp(20), dp(8), dp(20), dp(8));

        TypedValue background = new TypedValue();
        context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, background, true);
        row.setBackgroundResource(background.resourceId);
        row.setClickable(true);
        row.setFocusable(true);
        content.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return row;
    }

    private void addRow(String title, String value, Runnable onClick) {
        LinearLayout row = createRow();
        TextView titleView = createText(title, com.google.android.material.R.style.TextAppearance_Material3_BodyLarge);
        titleView.setTextColor(themeColor(com.google.android.material.R.attr.colorOnSurface));
        row.addView(titleView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (!value.isEmpty()) {
            TextView valueView = createText(value, com.google.android.material.R.style.TextAppearance_Material3_BodyMedium);
            valueView.setTextColor(themeColor(com.google.android.material.R.attr.colorOnSurfaceVariant));
            row.addView(valueView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        row.setOnClickListener(v -> onClick.run());
    }

    private void addCheckRow(String title, boolean checked, Runnable onClick) {
        LinearLayout row = createRow();
        TextView titleView = createText(title, com.google.android.material.R.style.TextAppearance_Material3_BodyLarge);
        titleView.setTextColor(themeColor(checked ? androidx.appcompat.R.attr.colorPrimary : com.google.android.material.R.attr.colorOnSurface));
        row.addView(titleView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (checked) {
            TextView mark = createText("✓", com.google.android.material.R.style.TextAppearance_Material3_TitleMedium);
            mark.setTextColor(themeColor(androidx.appcompat.R.attr.colorPrimary));
            row.addView(mark, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        row.setOnClickListener(v -> onClick.run());
    }

    private void addSwitch(String title, boolean checked, java.util.function.Consumer<Boolean> onChange) {
        LinearLayout row = createRow();
        TextView titleView = createText(title, com.google.android.material.R.style.TextAppearance_Material3_BodyLarge);
        titleView.setTextColor(themeColor(com.google.android.material.R.attr.colorOnSurface));
        row.addView(titleView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        MaterialSwitch toggle = new MaterialSwitch(context);
        toggle.setChecked(checked);
        row.addView(toggle, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        toggle.setOnCheckedChangeListener((button, isChecked) -> onChange.accept(isChecked));
        row.setOnClickListener(v -> toggle.toggle());
    }

}
