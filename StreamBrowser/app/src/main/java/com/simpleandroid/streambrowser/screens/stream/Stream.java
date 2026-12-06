package com.simpleandroid.streambrowser.screens.stream;

import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.media3.common.MediaItem;
import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.PrimaryKey;

import com.google.android.gms.cast.MediaInfo;
import com.google.android.gms.cast.MediaLoadRequestData;
import com.google.android.gms.cast.MediaMetadata;
import com.google.android.gms.cast.MediaTrack;
import com.google.android.gms.common.images.WebImage;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.simpleandroid.streambrowser.utils.AppUtils;
import com.simpleandroid.streambrowser.utils.SubtitleUtils;
import com.simpleandroid.streambrowser.utils.UrlUtils;

/**
 * A video stream found in a web page or opened from a file. Also the row of the stream history:
 * {@link #getStartTime()} is where playback stopped last time, {@link #getLastPlayed()} orders the history.
 */
@Entity
public class Stream {

    /** Request headers a player must not copy from the browser: the player manages these itself. */
    private static final Set<String> IGNORED_HEADERS = Set.of(
            "range", "accept-encoding", "host", "connection", "content-length", "if-range",
            "if-modified-since", "if-none-match", "x-requested-with"
    );

    @PrimaryKey
    @NonNull
    private final String streamUrl;

    private final String sourceUrl;

    private final String title;

    private final Map<String, String> headers;

    private final List<String> thumbnailUrls;

    private final List<String> subtitleUrls;

    /** Playback position in milliseconds, -1 for live streams. */
    private long startTime;

    /** Length in milliseconds, 0 if unknown, -1 for live streams. */
    private long durationMs;

    /** When this stream was played last (System.currentTimeMillis). */
    private long lastPlayed;

    @Ignore
    private boolean useProxy = false;

    public Stream(@NonNull String streamUrl, String sourceUrl, String title, Map<String, String> headers,
                  List<String> thumbnailUrls, List<String> subtitleUrls, long startTime, long durationMs, long lastPlayed) {
        this.streamUrl = streamUrl;
        this.sourceUrl = sourceUrl != null ? sourceUrl : "";
        this.title = title;
        this.headers = headers != null ? headers : new HashMap<>();
        this.thumbnailUrls = thumbnailUrls != null ? thumbnailUrls : new ArrayList<>();
        this.subtitleUrls = subtitleUrls != null ? subtitleUrls : new ArrayList<>();
        this.startTime = startTime;
        this.durationMs = durationMs;
        this.lastPlayed = lastPlayed;
    }

    @Ignore
    public Stream(@NonNull String streamUrl, String sourceUrl, String title, Map<String, String> headers,
                  List<String> thumbnailUrls, List<String> subtitleUrls, long startTime) {
        this(streamUrl, sourceUrl, title, headers, thumbnailUrls, subtitleUrls, startTime, 0L, 0L);
    }

    @NonNull
    public String getStreamUrl() {
        return streamUrl;
    }

    public String getSourceUrl() {
        return sourceUrl;
    }

    public String getTitle() {
        return title;
    }

    /** The title, or the file name if the page had no title. */
    public String getDisplayTitle() {
        if (title != null && !title.trim().isEmpty()) return title.trim();
        String file = UrlUtils.getFileNameFromUrl(streamUrl);
        return file.isEmpty() ? streamUrl : file;
    }

    public Map<String, String> getHeaders() {
        return headers;
    }

    /** The browser's request headers without those the player has to set itself (Range, Accept-Encoding, ...). */
    public Map<String, String> getPlaybackHeaders() {
        Map<String, String> filtered = new HashMap<>();
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) continue;
            if (IGNORED_HEADERS.contains(entry.getKey().toLowerCase(Locale.ROOT))) continue;
            filtered.put(entry.getKey(), entry.getValue());
        }
        return filtered;
    }

    public List<String> getThumbnailUrls() {
        return thumbnailUrls;
    }

    public List<String> getSubtitleUrls() {
        return subtitleUrls;
    }

    public long getStartTime() {
        return startTime;
    }

    public void setStartTime(long startTime) {
        this.startTime = startTime;
    }

    public long getDurationMs() {
        return durationMs;
    }

    public void setDurationMs(long durationMs) {
        this.durationMs = durationMs;
    }

    public long getLastPlayed() {
        return lastPlayed;
    }

    public void setLastPlayed(long lastPlayed) {
        this.lastPlayed = lastPlayed;
    }

    public boolean useProxy() {
        return useProxy;
    }

    public void setUseProxy(boolean useProxy) {
        this.useProxy = useProxy;
    }

    /** True for files chosen with the file picker. */
    public boolean isLocalFile() {
        return streamUrl.startsWith("content://") || streamUrl.startsWith("file://");
    }

    public MediaLoadRequestData createMediaLoadRequestData(String contentUrl) {
        MediaMetadata metadata = new MediaMetadata(MediaMetadata.MEDIA_TYPE_MOVIE);
        metadata.putString(MediaMetadata.KEY_TITLE, getDisplayTitle());
        metadata.putString(MediaMetadata.KEY_SUBTITLE, sourceUrl.replaceFirst("https?://", ""));

        for (String thumbnailUrl : thumbnailUrls) {
            metadata.addImage(new WebImage(Uri.parse(thumbnailUrl)));
        }

        List<MediaTrack> subtitles = new ArrayList<>();
        int i = 0;
        for (String subtitleUrl : subtitleUrls) {
            MediaTrack mediaTrack = new MediaTrack.Builder(i, MediaTrack.TYPE_TEXT)
                    .setName(UrlUtils.getFileNameFromUrl(subtitleUrl))
                    .setSubtype(MediaTrack.SUBTYPE_SUBTITLES)
                    .setContentId(subtitleUrl)
                    .build();
            subtitles.add(mediaTrack);
            i++;
        }

        MediaInfo mediaInfo = new MediaInfo.Builder(contentUrl)
                .setMetadata(metadata)
                .setMediaTracks(subtitles)
                .setCustomData(toJson())
                .build();

        return new MediaLoadRequestData.Builder()
                .setMediaInfo(mediaInfo)
                .setCurrentTime(Math.max(0, startTime))
                .build();
    }

    public MediaItem createMediaItem(String contentUrl) {
        androidx.media3.common.MediaMetadata metadata = new androidx.media3.common.MediaMetadata.Builder()
                .setTitle(getDisplayTitle())
                .setSubtitle(sourceUrl.replaceFirst("https?://", ""))
                .build();

        List<MediaItem.SubtitleConfiguration> subtitles = new ArrayList<>();
        for (String subtitleUrl : subtitleUrls) {
            String fileName = UrlUtils.getFileNameFromUrl(subtitleUrl);
            int dot = fileName.lastIndexOf('.');
            String label = dot > 0 ? fileName.substring(0, dot) : fileName;
            String extension = dot >= 0 ? fileName.substring(dot + 1) : "";
            String mime = SubtitleUtils.getSubtitleMimeTypeFromExtension(extension);
            if (mime == null) continue; //the player cannot load subtitles without knowing the format

            subtitles.add(new MediaItem.SubtitleConfiguration
                    .Builder(Uri.parse(subtitleUrl))
                    .setLabel(label)
                    .setMimeType(mime)
                    .build());
        }

        return new MediaItem.Builder()
                .setUri(contentUrl)
                .setMediaMetadata(metadata)
                .setSubtitleConfigurations(subtitles)
                .build();
    }

    @Override
    public boolean equals(Object object) {
        if (object instanceof Stream) {
            Stream stream = (Stream) object;
            return streamUrl.equalsIgnoreCase(stream.getStreamUrl());
        }
        return false;
    }

    @Override
    public int hashCode() {
        return streamUrl.toLowerCase(Locale.ROOT).hashCode();
    }

    public JSONObject toJson() {
        JSONObject json = new JSONObject();
        try {
            json.put("streamUrl", streamUrl);
            json.put("sourceUrl", sourceUrl);
            json.put("title", title != null ? title : "");
            json.put("headers", AppUtils.mapToJson(headers));
            json.put("thumbnailUrls", AppUtils.listToJson(thumbnailUrls));
            json.put("subtitleUrls", AppUtils.listToJson(subtitleUrls));
            json.put("startTime", startTime);
            json.put("durationMs", durationMs);
            json.put("lastPlayed", lastPlayed);
        } catch (JSONException e) {
            AppUtils.log("Stream.toJson()", e);
        }
        return json;
    }

    public static Stream fromJson(JSONObject json) throws JSONException {
        return new Stream(
                json.getString("streamUrl"),
                json.optString("sourceUrl", ""),
                json.optString("title", ""),
                AppUtils.jsonToMap(json.optJSONObject("headers")),
                AppUtils.jsonToList(json.optJSONArray("thumbnailUrls")),
                AppUtils.jsonToList(json.optJSONArray("subtitleUrls")),
                json.optLong("startTime", 0L),
                json.optLong("durationMs", 0L),
                json.optLong("lastPlayed", 0L)
        );
    }

}
