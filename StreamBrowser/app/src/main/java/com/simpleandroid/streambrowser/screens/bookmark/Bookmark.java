package com.simpleandroid.streambrowser.screens.bookmark;

import androidx.annotation.Nullable;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(
        indices = {@Index("folderId")},
        foreignKeys = @ForeignKey(
                entity = BookmarkFolder.class,
                parentColumns = "id",
                childColumns = "folderId",
                onDelete = ForeignKey.SET_NULL
        )
)
public class Bookmark {

    @PrimaryKey(autoGenerate = true)
    private long id;

    private String url;

    private String title;

    private final byte[] favicon;

    /** The folder this bookmark is in, null for the main list. */
    @Nullable
    private Long folderId;

    /** Position inside its folder (or inside the main list). */
    private int sortOrder;

    public Bookmark(String url, String title, byte[] favicon) {
        this.url = url;
        this.title = title;
        this.favicon = favicon;
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public byte[] getFavicon() {
        return favicon;
    }

    @Nullable
    public Long getFolderId() {
        return folderId;
    }

    public void setFolderId(@Nullable Long folderId) {
        this.folderId = folderId;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }

}
