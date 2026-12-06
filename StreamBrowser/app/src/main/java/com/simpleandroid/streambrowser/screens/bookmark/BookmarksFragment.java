package com.simpleandroid.streambrowser.screens.bookmark;

import android.os.Bundle;
import android.view.Menu;
import android.view.View;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.floatingactionbutton.FloatingActionButton;

import java.util.ArrayList;
import java.util.List;

import com.simpleandroid.streambrowser.R;
import com.simpleandroid.streambrowser.screens.browser.BrowserDestination;
import com.simpleandroid.streambrowser.screens.browser.BrowserRequest;
import com.simpleandroid.streambrowser.screens.browser.BrowserViewModel;
import com.simpleandroid.streambrowser.screens.main.MainViewModel;
import com.simpleandroid.streambrowser.screens.main.SnackbarRequest;
import com.simpleandroid.streambrowser.screens.sheet.SheetFragment;
import com.simpleandroid.streambrowser.screens.sheet.SheetRequest;
import com.simpleandroid.streambrowser.utils.Dialogs;

public class BookmarksFragment extends SheetFragment {

    private static final int MENU_EDIT = 1;
    private static final int MENU_DELETE = 2;
    private static final int MENU_RENAME = 3;

    public BookmarksFragment() {
        super(R.layout.fragment_bookmarks, R.string.navigation_title_bookmarks);
    }

    private BookmarkViewModel bookmarkViewModel;

    private BrowserViewModel browserViewModel;

    private MainViewModel mainViewModel;

    private BookmarksAdapter adapter;

    private BookmarkTouchCallback touchCallback;

    private RecyclerView listView;

    private TextView emptyText;

    private FloatingActionButton folderButton;

    /** A list that arrived while the user was dragging; shown when the drag is over. */
    private List<BookmarkRow> pendingRows;

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        bookmarkViewModel = new ViewModelProvider(requireActivity()).get(BookmarkViewModel.class);
        browserViewModel = new ViewModelProvider(requireActivity()).get(BrowserViewModel.class);
        mainViewModel = new ViewModelProvider(requireActivity()).get(MainViewModel.class);

        listView = view.findViewById(R.id.fragment_bookmarks_list);
        emptyText = view.findViewById(R.id.fragment_bookmarks_text_empty);
        folderButton = view.findViewById(R.id.fragment_bookmarks_button_folder);
        FloatingActionButton addButton = view.findViewById(R.id.fragment_bookmarks_button_add);

        adapter = new BookmarksAdapter();
        adapter.setListener(adapterListener);

        touchCallback = new BookmarkTouchCallback(adapter, touchListener);
        new ItemTouchHelper(touchCallback).attachToRecyclerView(listView);

        listView.setLayoutManager(new LinearLayoutManager(requireContext()));
        listView.setAdapter(adapter);

        bookmarkViewModel.getRows().observe(getViewLifecycleOwner(), rows -> {
            if (touchCallback.isDragging()) {
                pendingRows = rows;
                return;
            }
            showRows(rows);
        });

        addButton.setOnClickListener(v -> addBookmark());
        folderButton.setOnClickListener(v -> Dialogs.promptText(
                requireContext(),
                R.string.dialog_folder_new_title,
                R.string.dialog_folder_hint,
                null,
                R.string.dialog_create,
                name -> bookmarkViewModel.addFolder(name)
        ));
    }

    private void showRows(List<BookmarkRow> rows) {
        boolean insideFolder = bookmarkViewModel.getCurrentFolderId() != null;
        boolean wasInsideFolder = !adapter.getRows().isEmpty() && adapter.getRow(0).getType() == BookmarkRow.TYPE_UP;

        adapter.setRows(rows);

        if (insideFolder != wasInsideFolder) listView.scrollToPosition(0);

        int minimum = insideFolder ? 1 : 0; //the "back" row is always there inside a folder
        emptyText.setVisibility(rows.size() <= minimum ? View.VISIBLE : View.GONE);
        emptyText.setText(insideFolder ? R.string.bookmarks_folder_empty : R.string.bookmarks_empty);

        folderButton.setVisibility(insideFolder ? View.GONE : View.VISIBLE); //folders are one level deep
    }

    private final BookmarksAdapter.Listener adapterListener = new BookmarksAdapter.Listener() {

        @Override
        public void onBookmarkClick(Bookmark bookmark) {
            browserViewModel.setRequestLoadUrl(new BrowserRequest(bookmark.getUrl()));
            mainViewModel.closeSheet();
        }

        @Override
        public void onBookmarkMore(View anchor, Bookmark bookmark) {
            PopupMenu popup = new PopupMenu(anchor.getContext(), anchor);
            popup.getMenu().add(Menu.NONE, MENU_EDIT, 0, R.string.bookmarks_menu_edit);
            popup.getMenu().add(Menu.NONE, MENU_DELETE, 1, R.string.bookmarks_menu_delete);
            popup.setOnMenuItemClickListener(item -> {
                if (item.getItemId() == MENU_EDIT) {
                    bookmarkViewModel.setEditBookmark(bookmark);
                    mainViewModel.openSheet(new SheetRequest(BookmarkEditFragment.class));
                } else if (item.getItemId() == MENU_DELETE) {
                    removeBookmark(bookmark);
                }
                return true;
            });
            popup.show();
        }

        @Override
        public void onFolderClick(BookmarkFolder folder) {
            bookmarkViewModel.openFolder(folder.getId());
        }

        @Override
        public void onFolderMore(View anchor, BookmarkFolder folder) {
            PopupMenu popup = new PopupMenu(anchor.getContext(), anchor);
            popup.getMenu().add(Menu.NONE, MENU_RENAME, 0, R.string.bookmarks_menu_rename);
            popup.getMenu().add(Menu.NONE, MENU_DELETE, 1, R.string.bookmarks_menu_delete_folder);
            popup.setOnMenuItemClickListener(item -> {
                if (item.getItemId() == MENU_RENAME) {
                    Dialogs.promptText(
                            requireContext(),
                            R.string.dialog_folder_rename_title,
                            R.string.dialog_folder_hint,
                            folder.getName(),
                            R.string.dialog_save,
                            name -> bookmarkViewModel.renameFolder(folder, name)
                    );
                } else if (item.getItemId() == MENU_DELETE) {
                    deleteFolder(folder);
                }
                return true;
            });
            popup.show();
        }

        @Override
        public void onUpClick() {
            bookmarkViewModel.closeFolder();
        }
    };

    private final BookmarkTouchCallback.Listener touchListener = new BookmarkTouchCallback.Listener() {

        @Override
        public void onDropOnFolder(BookmarkRow dragged, BookmarkRow target) {
            Bookmark bookmark = dragged.getBookmark();
            Long previousFolderId = bookmark.getFolderId();
            Long targetFolderId = target.getType() == BookmarkRow.TYPE_FOLDER ? target.getFolder().getId() : null;
            String targetName = target.getType() == BookmarkRow.TYPE_FOLDER
                    ? target.getFolder().getName()
                    : getString(R.string.bookmarks_main_list);

            bookmarkViewModel.moveBookmark(bookmark, targetFolderId);

            mainViewModel.showSnackbar(new SnackbarRequest(
                    getString(R.string.snackbar_bookmark_moved, targetName),
                    new SnackbarRequest.SnackbarAction(getString(R.string.snackbar_undo), () -> bookmarkViewModel.moveBookmark(bookmark, previousFolderId))
            ));
            flushPendingRows();
        }

        @Override
        public void onReordered() {
            List<Bookmark> bookmarks = new ArrayList<>();
            List<BookmarkFolder> folders = new ArrayList<>();
            for (BookmarkRow row : adapter.getRows()) {
                if (row.getType() == BookmarkRow.TYPE_BOOKMARK) bookmarks.add(row.getBookmark());
                if (row.getType() == BookmarkRow.TYPE_FOLDER) folders.add(row.getFolder());
            }
            bookmarkViewModel.saveBookmarkOrder(bookmarks);
            if (!folders.isEmpty()) bookmarkViewModel.saveFolderOrder(folders);
            flushPendingRows();
        }
    };

    private void flushPendingRows() {
        if (pendingRows != null) {
            List<BookmarkRow> rows = pendingRows;
            pendingRows = null;
            listView.post(() -> {
                if (isAdded() && !touchCallback.isDragging()) showRows(rows);
            });
        }
    }

    //actions

    private void addBookmark() {
        BrowserDestination page = browserViewModel.getCurrentPage();
        if (page == null) {
            mainViewModel.showSnackbar(new SnackbarRequest(getString(R.string.snackbar_no_website_loaded)));
            return;
        }
        bookmarkViewModel.addBookmark(page, bookmarkViewModel.getCurrentFolderId(), added -> {
            int message = added ? R.string.snackbar_bookmark_added : R.string.snackbar_bookmark_exists;
            mainViewModel.showSnackbar(new SnackbarRequest(getString(message)));
        });
    }

    private void removeBookmark(Bookmark bookmark) {
        bookmarkViewModel.removeBookmark(bookmark);
        mainViewModel.showSnackbar(new SnackbarRequest(
                getString(R.string.snackbar_bookmark_removed),
                new SnackbarRequest.SnackbarAction(getString(R.string.snackbar_undo), () -> bookmarkViewModel.restoreBookmark(bookmark))
        ));
    }

    private void deleteFolder(BookmarkFolder folder) {
        int count = 0;
        for (BookmarkRow row : adapter.getRows()) {
            if (row.getType() == BookmarkRow.TYPE_FOLDER && row.getFolder().getId() == folder.getId()) {
                count = row.getBookmarkCount();
            }
        }
        String message = getResources().getQuantityString(R.plurals.dialog_folder_delete_message, count, folder.getName(), count);
        Dialogs.confirm(requireContext(), R.string.dialog_folder_delete_title, message, R.string.bookmarks_menu_delete_folder,
                () -> bookmarkViewModel.deleteFolder(folder));
    }

}
