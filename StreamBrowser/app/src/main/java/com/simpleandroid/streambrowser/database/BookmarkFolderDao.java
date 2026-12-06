package com.simpleandroid.streambrowser.database;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import java.util.List;

import com.simpleandroid.streambrowser.screens.bookmark.BookmarkFolder;

@Dao
public interface BookmarkFolderDao {

    @Query("SELECT * FROM BookmarkFolder ORDER BY sortOrder ASC, id ASC")
    LiveData<List<BookmarkFolder>> getAll();

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM BookmarkFolder")
    int nextSortOrder();

    @Insert
    long insert(BookmarkFolder folder);

    @Update
    int update(BookmarkFolder folder);

    @Update
    int updateAll(List<BookmarkFolder> folders);

    @Delete
    int delete(BookmarkFolder folder);

}
