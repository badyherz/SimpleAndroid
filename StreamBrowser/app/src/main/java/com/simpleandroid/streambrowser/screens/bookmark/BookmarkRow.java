package com.simpleandroid.streambrowser.screens.bookmark;

import androidx.annotation.Nullable;

import java.util.Arrays;
import java.util.Objects;

/** One line of the bookmark list: the "back" row of an open folder, a folder, or a bookmark. */
public class BookmarkRow {

    public static final int TYPE_UP = 0;
    public static final int TYPE_FOLDER = 1;
    public static final int TYPE_BOOKMARK = 2;

    private final int type;

    @Nullable
    private final Bookmark bookmark;

    @Nullable
    private final BookmarkFolder folder;

    private final int bookmarkCount;

    private BookmarkRow(int type, @Nullable Bookmark bookmark, @Nullable BookmarkFolder folder, int bookmarkCount) {
        this.type = type;
        this.bookmark = bookmark;
        this.folder = folder;
        this.bookmarkCount = bookmarkCount;
    }

    /** The row at the top of an open folder. Dropping a bookmark on it moves the bookmark out of the folder. */
    public static BookmarkRow up(BookmarkFolder openFolder, int bookmarkCount) {
        return new BookmarkRow(TYPE_UP, null, openFolder, bookmarkCount);
    }

    public static BookmarkRow folder(BookmarkFolder folder, int bookmarkCount) {
        return new BookmarkRow(TYPE_FOLDER, null, folder, bookmarkCount);
    }

    public static BookmarkRow bookmark(Bookmark bookmark) {
        return new BookmarkRow(TYPE_BOOKMARK, bookmark, null, 0);
    }

    public int getType() {
        return type;
    }

    public Bookmark getBookmark() {
        return bookmark;
    }

    public BookmarkFolder getFolder() {
        return folder;
    }

    public int getBookmarkCount() {
        return bookmarkCount;
    }

    /** Identifies the item for list animations. */
    public String getKey() {
        switch (type) {
            case TYPE_UP:
                return "up";
            case TYPE_FOLDER:
                return "f" + folder.getId();
            default:
                return "b" + bookmark.getId();
        }
    }

    public boolean sameContent(BookmarkRow other) {
        if (type != other.type) return false;
        if (type == TYPE_BOOKMARK) {
            return Objects.equals(bookmark.getTitle(), other.bookmark.getTitle())
                    && Objects.equals(bookmark.getUrl(), other.bookmark.getUrl())
                    && Objects.equals(bookmark.getFolderId(), other.bookmark.getFolderId())
                    && bookmark.getSortOrder() == other.bookmark.getSortOrder()
                    && Arrays.equals(bookmark.getFavicon(), other.bookmark.getFavicon());
        }
        return Objects.equals(folder.getName(), other.folder.getName())
                && bookmarkCount == other.bookmarkCount;
    }

}
