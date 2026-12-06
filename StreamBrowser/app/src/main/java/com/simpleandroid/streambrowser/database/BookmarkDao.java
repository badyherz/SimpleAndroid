package com.simpleandroid.streambrowser.database;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import java.util.List;

import com.simpleandroid.streambrowser.screens.bookmark.Bookmark;

@Dao
public interface BookmarkDao {

    @Query("SELECT * FROM Bookmark ORDER BY sortOrder ASC, id ASC")
    LiveData<List<Bookmark>> getAll();

    @Query("SELECT COUNT(*) FROM Bookmark WHERE url = :url")
    int countByUrl(String url);

    /** The sort order that puts a bookmark at the end of the given folder (null = main list). */
    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM Bookmark WHERE folderId IS :folderId")
    int nextSortOrder(Long folderId);

    @Insert
    long insert(Bookmark bookmark);

    @Update
    int update(Bookmark bookmark);

    @Update
    int updateAll(List<Bookmark> bookmarks);

    @Delete
    int delete(Bookmark bookmark);

    @Query("UPDATE Bookmark SET folderId = NULL, sortOrder = sortOrder + :offset WHERE folderId = :folderId")
    int moveFolderContentToMainList(long folderId, int offset);

}
