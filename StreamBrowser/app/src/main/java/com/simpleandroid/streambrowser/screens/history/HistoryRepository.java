package com.simpleandroid.streambrowser.screens.history;

import com.simpleandroid.streambrowser.database.StreamHistoryDao;
import com.simpleandroid.streambrowser.screens.stream.Stream;
import com.simpleandroid.streambrowser.utils.ResumeRules;
import com.simpleandroid.streambrowser.utils.UrlUtils;

/**
 * Database logic of the stream history. Every method blocks: call them on the database thread
 * (see {@link com.simpleandroid.streambrowser.utils.async.Async#executeDb}).
 */
public class HistoryRepository {

    private final StreamHistoryDao dao;

    public HistoryRepository(StreamHistoryDao dao) {
        this.dao = dao;
    }

    /** The saved entry of this stream: the same link, or the same video under an older link. */
    private Stream findKnown(Stream stream, boolean[] exactOut) {
        Stream exact = dao.getByUrl(stream.getStreamUrl());
        if (exact != null) {
            exactOut[0] = true;
            return exact;
        }
        exactOut[0] = false;
        String url = stream.getStreamUrl();
        if (url.startsWith("content://") || stream.getSourceUrl().isEmpty()) return null;
        //stream links often contain a token in the query that changes every visit: compare the address without it
        String prefix = UrlUtils.stripQuery(url);
        String sourcePrefix = UrlUtils.stripQuery(stream.getSourceUrl());
        return dao.getByAddress(prefix, prefix.length(), prefix.length() + 1,
                sourcePrefix, sourcePrefix.length(), sourcePrefix.length() + 1);
    }

    /** Where playback should start: the saved position unless the video was (almost) finished. 0 = from the start. */
    public long findResumePosition(Stream stream) {
        Stream known = findKnown(stream, new boolean[1]);
        if (known == null) return 0L;
        return ResumeRules.resumePosition(known.getStartTime(), known.getDurationMs());
    }

    /** Puts the stream at the top of the history (keeping the saved position) and returns where to start. */
    public long recordPlay(Stream stream, boolean resume) {
        boolean[] exact = new boolean[1];
        Stream known = findKnown(stream, exact);

        long savedPosition = known != null ? known.getStartTime() : 0L;
        long savedDuration = known != null ? known.getDurationMs() : 0L;

        Stream entry = new Stream(
                stream.getStreamUrl(),
                stream.getSourceUrl(),
                stream.getTitle(),
                stream.getHeaders(),
                stream.getThumbnailUrls(),
                stream.getSubtitleUrls(),
                savedPosition,
                savedDuration,
                System.currentTimeMillis()
        );

        if (known != null && !exact[0]) {
            dao.deleteByUrl(known.getStreamUrl()); //the same video with an older link: keep one entry
        }
        dao.insert(entry);

        return resume ? ResumeRules.resumePosition(savedPosition, savedDuration) : 0L;
    }

    /** @param positionMs -1 for live streams, 0 for a finished video */
    public void savePosition(String streamUrl, long positionMs, long durationMs) {
        dao.updatePosition(streamUrl, positionMs, durationMs, System.currentTimeMillis());
    }

}
