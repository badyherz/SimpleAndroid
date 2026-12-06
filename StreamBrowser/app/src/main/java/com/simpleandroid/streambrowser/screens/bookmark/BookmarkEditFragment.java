package com.simpleandroid.streambrowser.screens.bookmark;

import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;

import java.util.List;

import com.simpleandroid.streambrowser.R;
import com.simpleandroid.streambrowser.screens.main.MainViewModel;
import com.simpleandroid.streambrowser.screens.main.SnackbarRequest;
import com.simpleandroid.streambrowser.screens.sheet.SheetFragment;
import com.simpleandroid.streambrowser.utils.UrlUtils;

public class BookmarkEditFragment extends SheetFragment {

    public BookmarkEditFragment() {
        super(R.layout.fragment_bookmark_edit, R.string.fragment_bookmark_edit_title, true);
    }

    private BookmarkViewModel bookmarkViewModel;

    private MainViewModel mainViewModel;

    /** The folder chosen in the drop-down, null for the main list. */
    private Long selectedFolderId;

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        bookmarkViewModel = new ViewModelProvider(requireActivity()).get(BookmarkViewModel.class);
        mainViewModel = new ViewModelProvider(requireActivity()).get(MainViewModel.class);

        Bookmark bookmark = bookmarkViewModel.getEditBookmark();
        if (bookmark == null) { //e.g. after the app was restored by the system
            mainViewModel.goBackToPreviousSheet();
            return;
        }

        TextInputEditText titleInput = view.findViewById(R.id.fragment_bookmark_edit_input_title);
        titleInput.setText(bookmark.getTitle());

        TextInputEditText urlInput = view.findViewById(R.id.fragment_bookmark_edit_input_url);
        urlInput.setText(bookmark.getUrl());

        //folder drop-down: first entry is the main list
        List<BookmarkFolder> folders = bookmarkViewModel.getFolders();
        String[] names = new String[folders.size() + 1];
        names[0] = getString(R.string.bookmarks_main_list);
        for (int i = 0; i < folders.size(); i++) {
            names[i + 1] = folders.get(i).getName();
        }

        selectedFolderId = bookmark.getFolderId();
        BookmarkFolder currentFolder = bookmarkViewModel.getFolder(selectedFolderId);
        if (currentFolder == null) selectedFolderId = null;

        MaterialAutoCompleteTextView folderInput = view.findViewById(R.id.fragment_bookmark_edit_input_folder);
        folderInput.setSimpleItems(names);
        folderInput.setText(currentFolder != null ? currentFolder.getName() : names[0], false);
        folderInput.setOnItemClickListener((parent, v, position, id) ->
                selectedFolderId = position == 0 ? null : folders.get(position - 1).getId());

        MaterialButton removeButton = view.findViewById(R.id.fragment_bookmark_edit_button_remove);
        removeButton.setOnClickListener(v -> {
            bookmarkViewModel.removeBookmark(bookmark);
            mainViewModel.showSnackbar(new SnackbarRequest(
                    getString(R.string.snackbar_bookmark_removed),
                    new SnackbarRequest.SnackbarAction(getString(R.string.snackbar_undo), () -> bookmarkViewModel.restoreBookmark(bookmark))
            ));
            mainViewModel.goBackToPreviousSheet();
        });

        MaterialButton saveButton = view.findViewById(R.id.fragment_bookmark_edit_button_save);
        saveButton.setOnClickListener(v -> {
            String url = urlInput.getText() != null ? urlInput.getText().toString().trim() : "";
            if (url.isEmpty()) {
                urlInput.setError(getString(R.string.fragment_bookmark_edit_error_url));
                return;
            }
            url = BookmarkViewModel.normalizeUrl(url);

            String title = titleInput.getText() != null ? titleInput.getText().toString().trim() : "";
            if (title.isEmpty()) title = UrlUtils.getHostFromURL(url);

            bookmarkViewModel.updateBookmark(bookmark, title, url, selectedFolderId);
            mainViewModel.goBackToPreviousSheet();
        });
    }

}
