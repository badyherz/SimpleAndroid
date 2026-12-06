package com.simpleandroid.streambrowser.screens.bookmark;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.MutableLiveData;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

import com.simpleandroid.streambrowser.database.AppDatabase;
import com.simpleandroid.streambrowser.database.BookmarkDao;
import com.simpleandroid.streambrowser.database.BookmarkFolderDao;
import com.simpleandroid.streambrowser.screens.browser.BrowserDestination;
import com.simpleandroid.streambrowser.utils.UrlUtils;
import com.simpleandroid.streambrowser.utils.async.Async;

public class BookmarkViewModel extends AndroidViewModel {

    private final AppDatabase database;

    private final BookmarkDao bookmarkDao;

    private final BookmarkFolderDao folderDao;

    private final LiveData<List<Bookmark>> bookmarks;

    private final LiveData<List<BookmarkFolder>> folders;

    /** The folder that is open in the bookmark list, null for the main list. */
    private final MutableLiveData<Long> currentFolder = new MutableLiveData<>(null);

    private final MediatorLiveData<List<BookmarkRow>> rows = new MediatorLiveData<>();

    public BookmarkViewModel(@NonNull Application application) {
        super(application);

        database = AppDatabase.getInstance(application);
        bookmarkDao = database.getBookmarkDao();
        folderDao = database.getBookmarkFolderDao();
        bookmarks = bookmarkDao.getAll();
        folders = folderDao.getAll();

        rows.addSource(bookmarks, value -> rebuildRows());
        rows.addSource(folders, value -> rebuildRows());
        rows.addSource(currentFolder, value -> rebuildRows());
    }

    //list

    public LiveData<List<BookmarkRow>> getRows() {
        return rows;
    }

    @Nullable
    public Long getCurrentFolderId() {
        return currentFolder.getValue();
    }

    public void openFolder(long folderId) {
        currentFolder.setValue(folderId);
    }

    public void closeFolder() {
        currentFolder.setValue(null);
    }

    private void rebuildRows() {
        List<Bookmark> allBookmarks = bookmarks.getValue();
        List<BookmarkFolder> allFolders = folders.getValue();
        if (allBookmarks == null || allFolders == null) return;

        Long openId = currentFolder.getValue();
        List<BookmarkRow> result = new ArrayList<>();

        if (openId != null) {
            BookmarkFolder open = null;
            for (BookmarkFolder folder : allFolders) {
                if (folder.getId() == openId) open = folder;
            }
            if (open == null) { //the folder was deleted
                currentFolder.setValue(null);
                return;
            }
            List<BookmarkRow> inside = new ArrayList<>();
            for (Bookmark bookmark : allBookmarks) {
                if (Objects.equals(bookmark.getFolderId(), openId)) inside.add(BookmarkRow.bookmark(bookmark));
            }
            result.add(BookmarkRow.up(open, inside.size()));
            result.addAll(inside);
        } else {
            for (BookmarkFolder folder : allFolders) {
                int count = 0;
                for (Bookmark bookmark : allBookmarks) {
                    if (bookmark.getFolderId() != null && bookmark.getFolderId() == folder.getId()) count++;
                }
                result.add(BookmarkRow.folder(folder, count));
            }
            for (Bookmark bookmark : allBookmarks) {
                if (bookmark.getFolderId() == null) result.add(BookmarkRow.bookmark(bookmark));
            }
        }

        rows.setValue(result);
    }

    /** All folders in order, for the folder choice of the edit screen. */
    public List<BookmarkFolder> getFolders() {
        List<BookmarkFolder> value = folders.getValue();
        return value != null ? value : new ArrayList<>();
    }

    @Nullable
    public BookmarkFolder getFolder(@Nullable Long id) {
        if (id == null) return null;
        for (BookmarkFolder folder : getFolders()) {
            if (folder.getId() == id) return folder;
        }
        return null;
    }

    //edit

    private Bookmark editBookmark;

    public Bookmark getEditBookmark() {
        return editBookmark;
    }

    public void setEditBookmark(Bookmark bookmark) {
        this.editBookmark = bookmark;
    }

    //bookmarks (the objects shown in the list are shared with the UI: the database thread always works on copies)

    private static Bookmark copyOf(Bookmark bookmark) {
        Bookmark copy = new Bookmark(bookmark.getUrl(), bookmark.getTitle(), bookmark.getFavicon());
        copy.setId(bookmark.getId());
        copy.setFolderId(bookmark.getFolderId());
        copy.setSortOrder(bookmark.getSortOrder());
        return copy;
    }

    private static BookmarkFolder copyOf(BookmarkFolder folder) {
        BookmarkFolder copy = new BookmarkFolder(folder.getName());
        copy.setId(folder.getId());
        copy.setSortOrder(folder.getSortOrder());
        return copy;
    }

    /** Adds the page at the end of the given folder. The callback gets false if it was already bookmarked. */
    public void addBookmark(BrowserDestination page, @Nullable Long folderId, Consumer<Boolean> added) {
        Async.executeDb(() -> {
            if (bookmarkDao.countByUrl(page.getUrl()) > 0) return false;
            Bookmark bookmark = new Bookmark(page.getUrl(), page.getTitle(), page.getFavicon());
            bookmark.setFolderId(folderId);
            bookmark.setSortOrder(bookmarkDao.nextSortOrder(folderId));
            bookmarkDao.insert(bookmark);
            return true;
        }, added);
    }

    public void updateBookmark(Bookmark bookmark, String title, String url, @Nullable Long folderId) {
        Bookmark copy = copyOf(bookmark);
        copy.setTitle(title);
        copy.setUrl(url);
        Async.executeDb(() -> {
            if (!Objects.equals(copy.getFolderId(), folderId)) {
                copy.setFolderId(folderId);
                copy.setSortOrder(bookmarkDao.nextSortOrder(folderId));
            }
            bookmarkDao.update(copy);
        });
    }

    public void moveBookmark(Bookmark bookmark, @Nullable Long folderId) {
        Bookmark copy = copyOf(bookmark);
        Async.executeDb(() -> {
            copy.setFolderId(folderId);
            copy.setSortOrder(bookmarkDao.nextSortOrder(folderId));
            bookmarkDao.update(copy);
        });
    }

    public void removeBookmark(Bookmark bookmark) {
        Bookmark copy = copyOf(bookmark);
        Async.executeDb(() -> bookmarkDao.delete(copy));
    }

    /** Puts a removed bookmark back (same id, same place). */
    public void restoreBookmark(Bookmark bookmark) {
        Bookmark copy = copyOf(bookmark);
        Async.executeDb(() -> {
            if (copy.getFolderId() != null && getFolderSync(copy.getFolderId()) == null) {
                copy.setFolderId(null); //its folder was deleted in the meantime
            }
            bookmarkDao.insert(copy);
        });
    }

    private BookmarkFolder getFolderSync(long id) {
        //called on the database thread: the LiveData value is a snapshot, good enough to check existence
        return getFolder(id);
    }

    /** Saves the new order of the bookmarks of one list. */
    public void saveBookmarkOrder(List<Bookmark> ordered) {
        List<Bookmark> copies = new ArrayList<>();
        for (int i = 0; i < ordered.size(); i++) {
            Bookmark copy = copyOf(ordered.get(i));
            copy.setSortOrder(i);
            copies.add(copy);
        }
        Async.executeDb(() -> bookmarkDao.updateAll(copies));
    }

    //folders

    public void addFolder(String name) {
        Async.executeDb(() -> {
            BookmarkFolder folder = new BookmarkFolder(name);
            folder.setSortOrder(folderDao.nextSortOrder());
            folderDao.insert(folder);
        });
    }

    public void renameFolder(BookmarkFolder folder, String name) {
        BookmarkFolder copy = copyOf(folder);
        copy.setName(name);
        Async.executeDb(() -> folderDao.update(copy));
    }

    /** Deletes the folder. Its bookmarks are moved to the main list, they are not deleted. */
    public void deleteFolder(BookmarkFolder folder) {
        BookmarkFolder copy = copyOf(folder);
        Async.executeDb(() -> database.runInTransaction(() -> {
            int next = bookmarkDao.nextSortOrder(null);
            bookmarkDao.moveFolderContentToMainList(copy.getId(), next);
            folderDao.delete(copy);
        }));
    }

    public void saveFolderOrder(List<BookmarkFolder> ordered) {
        List<BookmarkFolder> copies = new ArrayList<>();
        for (int i = 0; i < ordered.size(); i++) {
            BookmarkFolder copy = copyOf(ordered.get(i));
            copy.setSortOrder(i);
            copies.add(copy);
        }
        Async.executeDb(() -> folderDao.updateAll(copies));
    }

    /** Makes sure a bookmark address is a web address. */
    public static String normalizeUrl(String url) {
        String trimmed = url.trim();
        return UrlUtils.isWebUrl(trimmed) ? trimmed : "https://" + trimmed;
    }

}
