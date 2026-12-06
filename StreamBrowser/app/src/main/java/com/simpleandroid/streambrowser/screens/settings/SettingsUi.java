package com.simpleandroid.streambrowser.screens.settings;

import android.content.Context;
import android.graphics.Paint;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.divider.MaterialDivider;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.slider.Slider;

import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;

/**
 * Builds the rows of the settings and customization pages in the style of the other SimpleAndroid apps:
 * bold primary section titles, plain rows with a title and a small grey summary, switches, notes.
 */
public class SettingsUi {

    private final Context context;

    private final LinearLayout container;

    private final float density;

    private boolean first = true;

    public SettingsUi(Context context, LinearLayout container) {
        this.context = context;
        this.container = container;
        this.density = context.getResources().getDisplayMetrics().density;
    }

    public void clear() {
        container.removeAllViews();
        first = true;
    }

    private int dp(int value) {
        return Math.round(value * density);
    }

    private int color(int attr) {
        TypedValue value = new TypedValue();
        context.getTheme().resolveAttribute(attr, value, true);
        return value.data;
    }

    private TextView text(CharSequence text, int appearance, int colorAttr) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextAppearance(appearance);
        view.setTextColor(color(colorAttr));
        return view;
    }

    private LinearLayout row(boolean clickable) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(16), dp(12), dp(16), dp(12));
        if (clickable) {
            TypedValue background = new TypedValue();
            context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, background, true);
            row.setBackgroundResource(background.resourceId);
            row.setClickable(true);
            row.setFocusable(true);
        }
        container.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return row;
    }

    //structure

    public void section(@StringRes int title) {
        if (!first) {
            MaterialDivider divider = new MaterialDivider(context);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.setMargins(dp(16), dp(8), dp(16), 0);
            container.addView(divider, params);
        }
        first = false;

        TextView view = text(context.getString(title), com.google.android.material.R.style.TextAppearance_Material3_LabelLarge, androidx.appcompat.R.attr.colorPrimary);
        view.setTypeface(view.getTypeface(), android.graphics.Typeface.BOLD);
        view.setPadding(dp(16), dp(20), dp(16), dp(4));
        container.addView(view, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    public void note(@StringRes int text) {
        TextView view = text(context.getString(text), com.google.android.material.R.style.TextAppearance_Material3_BodySmall, com.google.android.material.R.attr.colorOnSurfaceVariant);
        view.setPadding(dp(16), dp(8), dp(16), dp(8));
        container.addView(view, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    //rows

    /** A row with a title and an optional grey summary. */
    public void actionRow(@StringRes int title, @Nullable String summary, Runnable onClick) {
        actionRow(context.getString(title), summary, onClick);
    }

    /** A row with a title that is not a fixed text of the app (for example the name of a block list). */
    public void actionRow(CharSequence title, @Nullable String summary, Runnable onClick) {
        LinearLayout row = row(true);
        row.addView(text(title, com.google.android.material.R.style.TextAppearance_Material3_BodyLarge, com.google.android.material.R.attr.colorOnSurface));
        if (summary != null && !summary.isEmpty()) {
            row.addView(text(summary, com.google.android.material.R.style.TextAppearance_Material3_BodySmall, com.google.android.material.R.attr.colorOnSurfaceVariant));
        }
        row.setOnClickListener(v -> onClick.run());
    }

    public void switchRow(@StringRes int title, boolean checked, boolean enabled, Consumer<Boolean> onChange) {
        LinearLayout row = row(true);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(8), dp(16), dp(8));

        TextView titleView = text(context.getString(title), com.google.android.material.R.style.TextAppearance_Material3_BodyLarge, com.google.android.material.R.attr.colorOnSurface);
        row.addView(titleView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        MaterialSwitch toggle = new MaterialSwitch(context);
        toggle.setChecked(checked);
        row.addView(toggle, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        row.setEnabled(enabled);
        toggle.setEnabled(enabled);
        titleView.setAlpha(enabled ? 1f : 0.38f);
        if (enabled) {
            toggle.setOnCheckedChangeListener((button, isChecked) -> onChange.accept(isChecked));
            row.setOnClickListener(v -> toggle.toggle());
        }
    }

    /** A slider with a title and the current value as text on the right. */
    public void sliderRow(@StringRes int title, float from, float to, float step, float value,
                          IntFunction<String> formatValue, IntConsumer onChange) {
        LinearLayout row = row(false);

        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        TextView titleView = text(context.getString(title), com.google.android.material.R.style.TextAppearance_Material3_BodyLarge, com.google.android.material.R.attr.colorOnSurface);
        header.addView(titleView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView valueView = text(formatValue.apply((int) value), com.google.android.material.R.style.TextAppearance_Material3_BodyMedium, com.google.android.material.R.attr.colorOnSurfaceVariant);
        header.addView(valueView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        row.addView(header);

        Slider slider = new Slider(context);
        slider.setValueFrom(from);
        slider.setValueTo(to);
        slider.setStepSize(step);
        float snapped = from + Math.round((value - from) / step) * step; //a value off the step grid would crash the slider
        slider.setValue(Math.max(from, Math.min(to, snapped)));
        slider.addOnChangeListener((s, newValue, fromUser) -> {
            valueView.setText(formatValue.apply((int) newValue));
            if (fromUser) onChange.accept((int) newValue);
        });
        row.addView(slider, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    /** Title, then a link-like address that opens when tapped. */
    public void linkBlock(@Nullable CharSequence title, @Nullable CharSequence summary, String address, Runnable open) {
        LinearLayout block = row(false);
        if (title != null) {
            block.addView(text(title, com.google.android.material.R.style.TextAppearance_Material3_BodyLarge, com.google.android.material.R.attr.colorOnSurface));
        }
        if (summary != null) {
            block.addView(text(summary, com.google.android.material.R.style.TextAppearance_Material3_BodySmall, com.google.android.material.R.attr.colorOnSurfaceVariant));
        }
        TextView link = text(address, com.google.android.material.R.style.TextAppearance_Material3_BodySmall, com.google.android.material.R.attr.colorOnSurfaceVariant);
        link.setPaintFlags(link.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);
        link.setPadding(0, dp(8), 0, dp(8));
        link.setClickable(true);
        link.setOnClickListener(v -> open.run());
        block.addView(link);
    }

    public void textBlock(CharSequence title, @Nullable CharSequence summary) {
        LinearLayout block = row(false);
        block.addView(text(title, com.google.android.material.R.style.TextAppearance_Material3_BodyLarge, com.google.android.material.R.attr.colorOnSurface));
        if (summary != null) {
            block.addView(text(summary, com.google.android.material.R.style.TextAppearance_Material3_BodySmall, com.google.android.material.R.attr.colorOnSurfaceVariant));
        }
    }

    //dialogs

    public void chooseOne(@StringRes int title, String[] labels, int selected, IntConsumer onChoose) {
        new MaterialAlertDialogBuilder(context)
                .setTitle(title)
                .setSingleChoiceItems(labels, selected, (dialog, which) -> {
                    onChoose.accept(which);
                    dialog.dismiss();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

}
