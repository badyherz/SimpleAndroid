package com.simpleandroid.streambrowser.utils;

import android.content.Context;
import android.text.InputType;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.function.Consumer;

/** Small helpers for the dialogs used all over the app. */
public class Dialogs {

    /** A confirmation dialog with a Cancel button. */
    public static void confirm(Context context, int titleRes, CharSequence message, int positiveRes, Runnable onConfirm) {
        new MaterialAlertDialogBuilder(context)
                .setTitle(titleRes)
                .setMessage(message)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(positiveRes, (dialog, which) -> onConfirm.run())
                .show();
    }

    /** Asks for one line of text. Empty input is ignored. */
    public static void promptText(Context context, int titleRes, int hintRes, String initial, int positiveRes, Consumer<String> onText) {
        prompt(context, titleRes, hintRes, initial, positiveRes, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, onText);
    }

    /** Asks for a web address: no capital letters at the start, and the keyboard offers "/" and ".com". Empty input is ignored. */
    public static void promptUrl(Context context, int titleRes, int hintRes, String initial, int positiveRes, Consumer<String> onText) {
        prompt(context, titleRes, hintRes, initial, positiveRes, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI, onText);
    }

    private static void prompt(Context context, int titleRes, int hintRes, String initial, int positiveRes, int inputType, Consumer<String> onText) {
        float density = context.getResources().getDisplayMetrics().density;
        int margin = (int) (24 * density);

        TextInputLayout layout = new TextInputLayout(context);
        layout.setHint(context.getString(hintRes));
        TextInputEditText input = new TextInputEditText(layout.getContext());
        input.setInputType(inputType);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        input.setSingleLine(true);
        if (initial != null) {
            input.setText(initial);
            input.setSelection(initial.length());
        }
        layout.addView(input, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)); //TextInputLayout is a LinearLayout

        FrameLayout container = new FrameLayout(context);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMargins(margin, (int) (8 * density), margin, 0);
        container.addView(layout, params);

        new MaterialAlertDialogBuilder(context)
                .setTitle(titleRes)
                .setView(container)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(positiveRes, (dialog, which) -> {
                    String text = input.getText() != null ? input.getText().toString().trim() : "";
                    if (!text.isEmpty()) onText.accept(text);
                })
                .show();
    }

}
