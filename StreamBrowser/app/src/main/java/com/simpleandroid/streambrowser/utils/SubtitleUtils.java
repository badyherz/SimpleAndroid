package com.simpleandroid.streambrowser.utils;

import androidx.media3.common.MimeTypes;

import java.util.Locale;
import java.util.Map;

public class SubtitleUtils {

    public static final Map<String, String> SUBTITLE_MIME_TYPES = Map.of(
            "vtt", MimeTypes.TEXT_VTT,
            "srt", MimeTypes.APPLICATION_SUBRIP,
            "ttml", MimeTypes.APPLICATION_TTML,
            "ssa", MimeTypes.TEXT_SSA,
            "ass", MimeTypes.TEXT_SSA
    );

    //https://developer.android.com/media/media3/exoplayer/supported-formats#standalone-subtitle-formats
    /** @return the mime type for the file extension ("vtt", "srt", ...) or null if the format is not supported */
    public static String getSubtitleMimeTypeFromExtension(String extension) {
        if (extension == null) return null;
        return SUBTITLE_MIME_TYPES.get(extension.toLowerCase(Locale.ROOT));
    }

}
