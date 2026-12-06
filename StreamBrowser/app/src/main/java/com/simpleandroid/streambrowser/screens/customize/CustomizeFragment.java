package com.simpleandroid.streambrowser.screens.customize;

import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentActivity;

import java.util.Locale;

import com.simpleandroid.streambrowser.R;
import com.simpleandroid.streambrowser.screens.settings.SettingsManager;
import com.simpleandroid.streambrowser.screens.settings.SettingsUi;
import com.simpleandroid.streambrowser.screens.sheet.SheetFragment;
import com.simpleandroid.streambrowser.utils.ColorPicker;

/** How the app and the player look and feel. What the app does is in the settings page. */
public class CustomizeFragment extends SheetFragment {

    public CustomizeFragment() {
        super(R.layout.fragment_settings_page, R.string.navigation_title_customize);
    }

    private SettingsManager settings;

    private SettingsUi ui;

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        settings = new SettingsManager(requireContext());

        LinearLayout content = view.findViewById(R.id.settings_content);
        ui = new SettingsUi(requireContext(), content);

        render();
    }

    private void render() {
        ui.clear();

        //app
        ui.section(R.string.customize_section_app);
        ui.actionRow(R.string.customize_theme, themeLabel(settings.getTheme()), () -> {
            String[] values = {SettingsManager.THEME_SYSTEM, SettingsManager.THEME_LIGHT, SettingsManager.THEME_DARK};
            String[] labels = {getString(R.string.theme_system), getString(R.string.theme_light), getString(R.string.theme_dark)};
            ui.chooseOne(R.string.customize_theme, labels, indexOf(values, settings.getTheme()), which -> {
                settings.setTheme(values[which]); //recreates the screen
            });
        });

        //player: background
        ui.section(R.string.customize_section_player_background);
        String[] backgroundValues = {
                SettingsManager.BACKGROUND_BLACK, SettingsManager.BACKGROUND_OLED,
                SettingsManager.BACKGROUND_BLUR, SettingsManager.BACKGROUND_COLOR
        };
        String[] backgroundLabels = {
                getString(R.string.background_black), getString(R.string.background_oled),
                getString(R.string.background_blur), getString(R.string.background_color)
        };
        int backgroundIndex = indexOf(backgroundValues, settings.getPlayerBackground());
        ui.actionRow(R.string.customize_background, backgroundLabels[backgroundIndex], () ->
                ui.chooseOne(R.string.customize_background, backgroundLabels, backgroundIndex, which -> {
                    settings.setPlayerBackground(backgroundValues[which]);
                    render();
                }));
        if (SettingsManager.BACKGROUND_COLOR.equals(settings.getPlayerBackground())) {
            ui.actionRow(R.string.customize_background_color,
                    String.format(Locale.ROOT, "#%06X", settings.getPlayerBackgroundColor() & 0xFFFFFF),
                    () -> {
                        FragmentActivity activity = requireActivity();
                        ColorPicker.show(activity, settings.getPlayerBackgroundColor(), false, color -> {
                            settings.setPlayerBackgroundColor(color);
                            render();
                        });
                    });
        }
        ui.note(R.string.customize_background_note);

        //player: controls
        ui.section(R.string.customize_section_player_controls);
        ui.sliderRow(R.string.customize_skip_time, 5, 60, 5, settings.getSkipTimeSeconds(),
                value -> getString(R.string.unit_seconds, value),
                value -> settings.setSkipTimeSeconds(value));
        ui.sliderRow(R.string.customize_controls_timeout, 2, 10, 1, settings.getControlsTimeoutSeconds(),
                value -> getString(R.string.unit_seconds, value),
                value -> settings.setControlsTimeoutSeconds(value));
        ui.switchRow(R.string.customize_scrub_preview, settings.isScrubPreview(), true, checked -> settings.setScrubPreview(checked));
        ui.note(R.string.customize_scrub_preview_note);
        ui.note(R.string.customize_skip_note);

        //player: subtitles
        ui.section(R.string.customize_section_subtitles);
        String[] sizeValues = {"small", "medium", "large", "xlarge"};
        String[] sizeLabels = {
                getString(R.string.subtitle_size_small), getString(R.string.subtitle_size_medium),
                getString(R.string.subtitle_size_large), getString(R.string.subtitle_size_xlarge)
        };
        int sizeIndex = indexOf(sizeValues, settings.getSubtitleSize());
        ui.actionRow(R.string.customize_subtitle_size, sizeLabels[sizeIndex], () ->
                ui.chooseOne(R.string.customize_subtitle_size, sizeLabels, sizeIndex, which -> {
                    settings.setSubtitleSize(sizeValues[which]);
                    render();
                }));
    }

    private String themeLabel(String theme) {
        switch (theme) {
            case SettingsManager.THEME_LIGHT:
                return getString(R.string.theme_light);
            case SettingsManager.THEME_DARK:
                return getString(R.string.theme_dark);
            default:
                return getString(R.string.theme_system);
        }
    }

    private static int indexOf(String[] values, String value) {
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(value)) return i;
        }
        return 0;
    }

}
