package com.simpleandroid.streambrowser.screens.player;

import androidx.media3.common.PlaybackException;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.HttpDataSource;

/** Tells what a playback error means for the user. */
@androidx.annotation.OptIn(markerClass = UnstableApi.class)
public final class PlaybackErrors {

    private PlaybackErrors() {
    }

    /**
     * True if the website refused the stream address or does not know it any more. Links of streams usually stop
     * working after a while (they contain a token that expires), so this is what happens when an old stream is
     * played again, for example from the history. The stream has to be found again on the web page.
     */
    public static boolean isStreamGone(PlaybackException error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof HttpDataSource.InvalidResponseCodeException) {
                return isGoneStatus(((HttpDataSource.InvalidResponseCodeException) cause).responseCode);
            }
        }
        return false;
    }

    /** Unauthorized, forbidden, not found, gone. Not 5xx: a server error says nothing about the address. */
    static boolean isGoneStatus(int status) {
        return status == 401 || status == 403 || status == 404 || status == 410;
    }
}
