package com.simpleandroid.streambrowser.database;

import android.content.Context;

import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.TypeConverters;

import com.simpleandroid.streambrowser.screens.bookmark.Bookmark;
import com.simpleandroid.streambrowser.screens.bookmark.BookmarkFolder;
import com.simpleandroid.streambrowser.screens.browser.BrowserDestination;
import com.simpleandroid.streambrowser.screens.stream.Stream;

/**
 * Version 1 is the first version of this app. Add a Migration (and raise the version) for every schema change:
 * the database holds the user's bookmarks, so it is never dropped silently.
 */
@Database(
        entities = {Bookmark.class, BookmarkFolder.class, Stream.class, BrowserDestination.class},
        version = 1,
        exportSchema = false
)
@TypeConverters({Converters.class})
public abstract class AppDatabase extends RoomDatabase {

    private static final String NAME = "AppDatabase";

    private static volatile AppDatabase INSTANCE;

    public static AppDatabase getInstance(Context context) {
        if (INSTANCE == null) {
            synchronized (AppDatabase.class) {
                if (INSTANCE == null) {
                    INSTANCE = Room
                            .databaseBuilder(context.getApplicationContext(), AppDatabase.class, NAME)
                            .build();
                }
            }
        }
        return INSTANCE;
    }

    public abstract BookmarkDao getBookmarkDao();

    public abstract BookmarkFolderDao getBookmarkFolderDao();

    public abstract StreamHistoryDao getStreamHistoryDao();

    public abstract BrowserHistoryDao getBrowserHistoryDao();

}
