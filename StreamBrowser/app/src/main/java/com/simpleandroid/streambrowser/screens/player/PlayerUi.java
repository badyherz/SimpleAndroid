package com.simpleandroid.streambrowser.screens.player;

import android.content.Context;
import android.widget.ImageView;

import androidx.media3.common.util.UnstableApi;
import androidx.media3.ui.PlayerView;

/** Small helpers for the Media3 player view. */
@androidx.annotation.OptIn(markerClass = UnstableApi.class)
public class PlayerUi {

    /**
     * Shows the "exit fullscreen" icon (fullscreen = true) or the "enter fullscreen" icon on the fullscreen
     * button of the player view.
     * <p>
     * Only the picture is changed. The state of the player view is not touched on purpose: changing it calls the
     * fullscreen listener, which would immediately open or close the full screen player.
     */
    public static void setFullscreenIcon(PlayerView view, boolean fullscreen) {
        ImageView button = view.findViewById(androidx.media3.ui.R.id.exo_fullscreen);
        if (button == null) return;

        Context context = view.getContext();
        String name = fullscreen ? "exo_icon_fullscreen_exit" : "exo_icon_fullscreen_enter";
        int id = context.getResources().getIdentifier(name, "drawable", context.getPackageName());
        if (id != 0) button.setImageResource(id);
    }

}
