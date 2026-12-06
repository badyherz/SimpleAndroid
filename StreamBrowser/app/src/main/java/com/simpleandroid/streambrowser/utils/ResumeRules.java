package com.simpleandroid.streambrowser.utils;

/**
 * When a saved playback position is worth resuming. Plain Java so it can be unit tested on the JVM.
 */
public class ResumeRules {

    /** Positions below this are not worth resuming. */
    public static final long MIN_RESUME_MS = 5_000L;

    /** A video that was watched until this close to its end counts as finished. */
    public static final long FINISHED_MARGIN_MS = 10_000L;

    /**
     * @param positionMs saved position, -1 for live streams
     * @param durationMs saved duration, 0 or negative if unknown
     * @return the position to start at, 0 to start from the beginning
     */
    public static long resumePosition(long positionMs, long durationMs) {
        if (positionMs < MIN_RESUME_MS) return 0L;
        if (durationMs > 0 && positionMs > durationMs - FINISHED_MARGIN_MS) return 0L;
        return positionMs;
    }

    /** Formats milliseconds as m:ss or h:mm:ss. */
    public static String formatTime(long millis) {
        if (millis < 0) millis = 0;
        long totalSeconds = millis / 1000;
        long hours = totalSeconds / 3600;
        long minutes = (totalSeconds % 3600) / 60;
        long seconds = totalSeconds % 60;
        if (hours > 0) {
            return String.format(java.util.Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds);
        }
        return String.format(java.util.Locale.ROOT, "%d:%02d", minutes, seconds);
    }

}
