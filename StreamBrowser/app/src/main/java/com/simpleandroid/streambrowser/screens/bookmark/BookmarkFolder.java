package com.simpleandroid.streambrowser.screens.bookmark;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

/** A named folder for bookmarks. Folders are one level deep. */
@Entity
public class BookmarkFolder {

    @PrimaryKey(autoGenerate = true)
    private long id;

    private String name;

    private int sortOrder;

    public BookmarkFolder(String name) {
        this.name = name;
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }

}
