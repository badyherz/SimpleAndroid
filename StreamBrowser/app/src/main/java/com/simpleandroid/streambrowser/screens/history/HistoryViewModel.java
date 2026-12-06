package com.simpleandroid.streambrowser.screens.history;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;

import java.util.List;
import java.util.function.Consumer;

import com.simpleandroid.streambrowser.database.AppDatabase;
import com.simpleandroid.streambrowser.database.StreamHistoryDao;
import com.simpleandroid.streambrowser.screens.stream.Stream;
import com.simpleandroid.streambrowser.utils.AppUtils;
import com.simpleandroid.streambrowser.utils.async.Async;

/** The stream history. It is also where playback positions are kept (for "continue where you stopped"). */
public class HistoryViewModel extends AndroidViewModel {

    private final StreamHistoryDao historyDao;

    private final HistoryRepository repository;

    private final LiveData<List<Stream>> historyList;

    public HistoryViewModel(@NonNull Application application) {
        super(application);

        AppDatabase database = AppDatabase.getInstance(application);
        historyDao = database.getStreamHistoryDao();
        repository = new HistoryRepository(historyDao);
        historyList = historyDao.getAll();
    }

    /** The history, most recently played first. */
    public LiveData<List<Stream>> getHistoryList() {
        return historyList;
    }

    /**
     * Puts the stream at the top of the history and looks up where the user stopped last time.
     *
     * @param resume   false: the position is not used (the callback gets 0)
     * @param callback gets the position to start at on the main thread (0 = from the beginning)
     */
    public void recordPlay(Stream stream, boolean resume, Consumer<Long> callback) {
        Async.executeDb(() -> {
            try {
                return repository.recordPlay(stream, resume);
            } catch (RuntimeException e) {
                //Async never calls the callback when this throws: casting would never start
                AppUtils.log("recordPlay(): the history database failed", e);
                return 0L;
            }
        }, callback);
    }

    /** @param positionMs -1 for live streams, 0 for a finished video */
    public void savePosition(String streamUrl, long positionMs, long durationMs) {
        Async.executeDb(() -> repository.savePosition(streamUrl, positionMs, durationMs));
    }

    public void remove(Stream stream) {
        Async.executeDb(() -> historyDao.deleteByUrl(stream.getStreamUrl()));
    }

    public void clearHistory() {
        Async.executeDb(historyDao::deleteAll);
    }

}
