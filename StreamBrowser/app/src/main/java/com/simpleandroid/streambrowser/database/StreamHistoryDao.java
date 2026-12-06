package com.simpleandroid.streambrowser.database;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

import com.simpleandroid.streambrowser.screens.stream.Stream;

@Dao
public interface StreamHistoryDao {

    @Query("SELECT * FROM Stream ORDER BY lastPlayed DESC")
    LiveData<List<Stream>> getAll();

    @Query("SELECT * FROM Stream WHERE streamUrl = :url LIMIT 1")
    Stream getByUrl(String url);

    /**
     * Finds the same video under a different address: stream links often carry a token in the query that changes
     * every visit. {@code prefix} is the address without query, {@code length} its length, {@code next} length + 1.
     * The video must come from the same web page: different videos can share one address. The page is compared
     * the same way (address without query; {@code sourcePrefix}, {@code sourceLength}, {@code sourceNext}).
     */
    @Query("SELECT * FROM Stream WHERE substr(streamUrl, 1, :length) = :prefix "
            + "AND (length(streamUrl) = :length OR substr(streamUrl, :next, 1) = '?') "
            + "AND substr(sourceUrl, 1, :sourceLength) = :sourcePrefix "
            + "AND (length(sourceUrl) = :sourceLength OR substr(sourceUrl, :sourceNext, 1) IN ('?', '#')) "
            + "ORDER BY lastPlayed DESC LIMIT 1")
    Stream getByAddress(String prefix, int length, int next, String sourcePrefix, int sourceLength, int sourceNext);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insert(Stream stream);

    @Query("UPDATE Stream SET startTime = :position, durationMs = :duration, lastPlayed = :time WHERE streamUrl = :url")
    int updatePosition(String url, long position, long duration, long time);

    @Query("DELETE FROM Stream WHERE streamUrl = :url")
    int deleteByUrl(String url);

    @Query("DELETE FROM Stream")
    int deleteAll();

}
