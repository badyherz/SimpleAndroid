package com.simpleandroid.streambrowser.screens.main;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.MutableLiveData;

import java.util.ArrayList;

import com.simpleandroid.streambrowser.screens.sheet.SheetFragment;
import com.simpleandroid.streambrowser.screens.sheet.SheetRequest;

public class MainViewModel extends AndroidViewModel {

    public MainViewModel(@NonNull Application application) {
        super(application);
    }

    //sheet

    private final ArrayList<SheetRequest> sheetStack = new ArrayList<>();

    private final MutableLiveData<SheetRequest> currentSheet = new MutableLiveData<>();

    public MutableLiveData<SheetRequest> getCurrentSheet() {
        return currentSheet;
    }

    public boolean isSheetOpen() {
        return currentSheet.getValue() != null;
    }

    public void openSheet(SheetRequest sheet) {
        sheetStack.add(0, sheet);
        currentSheet.setValue(sheet);
    }

    /** Opens {@code child} on top of {@code parent}: the back arrow of the sheet leads to the parent. */
    public void openSheet(SheetRequest parent, SheetRequest child) {
        sheetStack.clear();
        sheetStack.add(parent);
        sheetStack.add(0, child);
        currentSheet.setValue(child);
    }

    public void goBackToPreviousSheet() {
        if (sheetStack.size() < 2) {
            closeSheet();
        } else {
            sheetStack.remove(0);
            SheetRequest lastSheet = sheetStack.get(0);
            currentSheet.setValue(lastSheet);
        }
    }

    public void closeSheet() {
        currentSheet.setValue(null);
        sheetStack.clear();
    }

    public void closeSheet(Class<? extends SheetFragment> sheetFragmentClass) {
        SheetRequest sheet = currentSheet.getValue();
        if (sheet == null) return;
        if (!sheetFragmentClass.equals(sheet.getFragmentClass())) return;
        closeSheet();
    }

    //snackbar

    private final MutableLiveData<SnackbarRequest> snackbarMessage = new MutableLiveData<>();

    public void showSnackbar(SnackbarRequest message) {
        snackbarMessage.setValue(message);
    }

    /** Called after the message was shown, so a new observer (after a rotation) does not show it again. */
    public void consumeSnackbar() {
        snackbarMessage.setValue(null);
    }

    public MutableLiveData<SnackbarRequest> getSnackbarMessage() {
        return snackbarMessage;
    }
}
