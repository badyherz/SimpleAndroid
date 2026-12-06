package com.simpleandroid.streambrowser.screens.cast;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.gms.cast.framework.media.widget.MiniControllerFragment;

import com.simpleandroid.streambrowser.screens.main.MainViewModel;
import com.simpleandroid.streambrowser.screens.sheet.SheetRequest;
import com.simpleandroid.streambrowser.utils.AppUtils;

/**
 * The Cast framework's mini controller; a tap on it opens the full controller sheet.
 * It is declared in activity_main.xml (the framework reads its attributes in onInflate).
 */
public class CastMiniControllerFragment extends MiniControllerFragment {

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle bundle) {
        View view;
        try {
            view = super.onCreateView(inflater, container, bundle);
        } catch (RuntimeException e) {
            //no Google Play services (or an unusable Cast framework): the app works without the mini controller
            AppUtils.log("mini controller is not available", e);
            View empty = new View(inflater.getContext());
            empty.setVisibility(View.GONE);
            return empty;
        }

        if (view instanceof ViewGroup && ((ViewGroup) view).getChildCount() > 1) {
            View contentView = ((ViewGroup) view).getChildAt(1); //layout has 2 views, 0: seekbar (probably) and 1: the controls
            contentView.setOnClickListener(v -> {
                MainViewModel mainViewModel = new ViewModelProvider(requireActivity()).get(MainViewModel.class);
                mainViewModel.openSheet(new SheetRequest(CastFullControllerFragment.class));
            });
        }
        return view;
    }
}
