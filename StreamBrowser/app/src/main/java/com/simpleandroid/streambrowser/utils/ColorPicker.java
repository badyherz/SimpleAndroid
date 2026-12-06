package com.simpleandroid.streambrowser.utils;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.GridLayout;

import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.function.IntConsumer;

import com.simpleandroid.streambrowser.R;

/** A small palette of dark colors that look good behind a video. */
public class ColorPicker {

    public static final int[] COLORS = {
            0xFF0F2A4A, 0xFF123E73, 0xFF1B5FA8, 0xFF0C3B3B,
            0xFF0F3D2E, 0xFF2E7D32, 0xFF2F3A14, 0xFF3E2A1C,
            0xFF4A0F1E, 0xFFC62828, 0xFF5A1B38, 0xFF2A1646,
            0xFF1F2933, 0xFF2B2B2B, 0xFF4A4A4A, 0xFF6B6B6B
    };

    /**
     * @param keepSystemBarsHidden true in the player: the dialog window would otherwise bring the system bars back
     */
    public static void show(Activity activity, int current, boolean keepSystemBarsHidden, IntConsumer onPick) {
        float density = activity.getResources().getDisplayMetrics().density;
        int size = (int) (44 * density);
        int margin = (int) (6 * density);

        GridLayout grid = new GridLayout(activity);
        grid.setColumnCount(4);
        int padding = (int) (20 * density);
        grid.setPadding(padding, padding / 2, padding, 0);

        Dialog[] holder = new Dialog[1];

        for (int color : COLORS) {
            View swatch = new View(activity);
            GradientDrawable drawable = new GradientDrawable();
            drawable.setShape(GradientDrawable.OVAL);
            drawable.setColor(color);
            boolean selected = color == current;
            drawable.setStroke((int) ((selected ? 3 : 1) * density), selected ? Color.WHITE : Color.argb(90, 255, 255, 255));
            swatch.setBackground(drawable);
            swatch.setOnClickListener(v -> {
                onPick.accept(color);
                if (holder[0] != null) holder[0].dismiss();
            });

            GridLayout.LayoutParams params = new GridLayout.LayoutParams();
            params.width = size;
            params.height = size;
            params.setMargins(margin, margin, margin, margin);
            grid.addView(swatch, params);
        }

        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.dialog_color_title)
                .setView(grid)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        holder[0] = dialog;
        dialog.show();

        if (keepSystemBarsHidden && dialog.getWindow() != null) {
            View decor = dialog.getWindow().getDecorView();
            WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(dialog.getWindow(), decor);
            controller.hide(WindowInsetsCompat.Type.systemBars());
        }
    }

}
