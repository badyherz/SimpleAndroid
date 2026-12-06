package com.simpleandroid.streambrowser.screens.cast;

import static com.google.android.gms.cast.MediaStatus.PLAYER_STATE_IDLE;

import android.app.Activity;
import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.mediarouter.app.MediaRouteChooserDialog;

import com.google.android.gms.cast.MediaError;
import com.google.android.gms.cast.MediaSeekOptions;
import com.google.android.gms.cast.framework.CastContext;
import com.google.android.gms.cast.framework.CastSession;
import com.google.android.gms.cast.framework.SessionManager;
import com.google.android.gms.cast.framework.SessionManagerListener;
import com.google.android.gms.cast.framework.media.RemoteMediaClient;
import com.google.android.gms.common.api.ResultCallback;
import com.google.android.gms.common.api.Status;

import java.util.concurrent.TimeUnit;

import com.simpleandroid.streambrowser.R;
import com.simpleandroid.streambrowser.proxy.ProxyServiceConnector;
import com.simpleandroid.streambrowser.screens.stream.Stream;
import com.simpleandroid.streambrowser.utils.AppUtils;
import com.simpleandroid.streambrowser.utils.async.Async;

/**
 * Wraps the Google Cast framework. Devices without Google Play services have no Cast framework:
 * {@link #isAvailable()} is false there and every method is safe to call.
 */
public class CastManager {

    private static final int REQUEST_TIMEOUT_SECONDS = 10;

    private final Context context;

    @Nullable
    private final CastContext castContext;

    private Stream streamQueue;

    public CastManager(Context context) {
        AppUtils.log("init CastManager");
        this.context = context.getApplicationContext();

        CastContext castContext = null;
        try {
            castContext = CastContext.getSharedInstance(this.context);
        } catch (Exception e) {
            AppUtils.log("Cast is not available on this device", e);
        }
        this.castContext = castContext;
    }

    public boolean isAvailable() {
        return castContext != null;
    }

    @Nullable
    private SessionManager getSessionManager() {
        return castContext != null ? castContext.getSessionManager() : null;
    }

    @Nullable
    private CastSession getCastSession() {
        SessionManager sessionManager = getSessionManager();
        return sessionManager != null ? sessionManager.getCurrentCastSession() : null;
    }

    @Nullable
    private RemoteMediaClient getRemoteMediaClient() {
        CastSession session = getCastSession();
        return session != null ? session.getRemoteMediaClient() : null;
    }

    public boolean isConnected() {
        CastSession session = getCastSession();
        return session != null && session.isConnected();
    }

    public boolean isPlaying() {
        RemoteMediaClient client = getRemoteMediaClient();
        return isConnected() && client != null && client.hasMediaSession();
    }

    public boolean isMute() {
        CastSession session = getCastSession();
        return session != null && session.isMute();
    }

    /** Plays the stream on the connected device, or lets the user choose a device first. */
    public void requestStream(Activity activity, Stream stream) {
        if (!isAvailable()) {
            listener.onPlaybackStarted(stream, context.getString(R.string.cast_unavailable));
            return;
        }

        listener.onPlaybackRequested(stream);

        if (!isConnected()) {
            streamQueue = stream;
            showCastDevicesDialog(activity);
            return;
        }

        loadStream(stream);
    }

    private void loadStream(Stream stream) {
        String contentUrl = stream.getStreamUrl();

        if (stream.useProxy()) {
            proxyServiceConnector.startProxyServer(context, proxyServer -> {
                String proxyUrl = proxyServer.convertToProxyUrl(contentUrl, stream.getPlaybackHeaders());
                Async.executeOnMainThread(() -> loadContent(proxyUrl, stream));
            });
        } else {
            loadContent(contentUrl, stream);
        }
    }

    private void loadContent(String contentUrl, Stream stream) {
        RemoteMediaClient client = getRemoteMediaClient();
        if (client == null) {
            listener.onPlaybackStarted(stream, context.getString(R.string.cast_not_connected));
            return;
        }
        client.load(stream.createMediaLoadRequestData(contentUrl))
                .setResultCallback(getRequestCallback(stream), REQUEST_TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }

    public void seekToLive() {
        RemoteMediaClient client = getRemoteMediaClient();
        if (client == null || !client.isLiveStream()) return;
        MediaSeekOptions toEnd = new MediaSeekOptions.Builder().setIsSeekToInfinite(true).build();
        client.seek(toEnd);
    }

    public void stopStream() {
        RemoteMediaClient client = getRemoteMediaClient();
        if (client != null) client.stop();
    }

    public void disconnect() {
        SessionManager sessionManager = getSessionManager();
        if (sessionManager != null) sessionManager.endCurrentSession(true);
    }

    public void showCastDevicesDialog(Context dialogContext) {
        if (castContext == null) return;
        MediaRouteChooserDialog dialog = new MediaRouteChooserDialog(dialogContext);
        dialog.setRouteSelector(castContext.getMergedSelector());
        dialog.setCanceledOnTouchOutside(true);
        dialog.show();
    }

    //request callback

    private ResultCallback<RemoteMediaClient.MediaChannelResult> getRequestCallback(Stream stream) {
        return mediaChannelResult -> {

            Status status = mediaChannelResult.getStatus();
            MediaError mediaError = mediaChannelResult.getMediaError();
            if (!status.isSuccess() || mediaError != null) {

                String errorMessage = "";

                if (mediaError != null && mediaError.getDetailedErrorCode() != null) {
                    errorMessage += "error=" + AppUtils.getMediaErrorName(mediaError.getDetailedErrorCode()) + "\n";
                }

                errorMessage += "status=" + status + "\n";

                AppUtils.log(errorMessage);
                listener.onPlaybackStarted(stream, errorMessage);
                return;
            }

            listener.onPlaybackStarted(stream, null);

            seekToLive();

        };
    }

    //proxy service

    private final ProxyServiceConnector proxyServiceConnector = new ProxyServiceConnector();

    //session listener

    public void startSessionListener() {
        SessionManager sessionManager = getSessionManager();
        if (sessionManager == null) return;
        AppUtils.log("startSessionListener");
        sessionManager.addSessionManagerListener(sessionListener, CastSession.class);
    }

    public void stopSessionListener() {
        SessionManager sessionManager = getSessionManager();
        if (sessionManager == null) return;
        AppUtils.log("stopSessionListener");
        sessionManager.removeSessionManagerListener(sessionListener, CastSession.class);
    }

    private void onSessionStart(CastSession session) {
        startPlaybackListener();

        if (streamQueue != null) {
            Stream stream = streamQueue;
            streamQueue = null;
            loadStream(stream); //goes through the proxy if the stream needs it (e.g. local files)
        }
    }

    private void onSessionEnd(CastSession session) {
        stopPlaybackListener();

        proxyServiceConnector.stopProxyServer(context);
    }

    private final SessionManagerListener<CastSession> sessionListener = new SessionManagerListener<>() {

        @Override
        public void onSessionStarting(@NonNull CastSession session) {
            listener.onSessionUpdate(SessionStatus.STARTING);
        }

        @Override
        public void onSessionStarted(@NonNull CastSession session, @NonNull String id) {
            listener.onSessionUpdate(SessionStatus.STARTED, id);
            onSessionStart(session);
        }

        @Override
        public void onSessionStartFailed(@NonNull CastSession session, int error) {
            streamQueue = null;
            listener.onSessionUpdate(SessionStatus.START_FAILED, error);
        }

        @Override
        public void onSessionEnding(@NonNull CastSession session) {
            listener.onSessionUpdate(SessionStatus.ENDING);
        }

        @Override
        public void onSessionEnded(@NonNull CastSession session, int error) {
            listener.onSessionUpdate(SessionStatus.ENDED, error);
            onSessionEnd(session);
        }

        @Override
        public void onSessionResuming(@NonNull CastSession session, @NonNull String id) {
            listener.onSessionUpdate(SessionStatus.RESUMING, id);
        }

        @Override
        public void onSessionResumed(@NonNull CastSession session, boolean wasSuspended) {
            listener.onSessionUpdate(SessionStatus.RESUMED, wasSuspended);
            onSessionStart(session);
        }

        @Override
        public void onSessionResumeFailed(@NonNull CastSession session, int error) {
            listener.onSessionUpdate(SessionStatus.RESUME_FAILED, error);
        }

        @Override
        public void onSessionSuspended(@NonNull CastSession session, int reason) {
            listener.onSessionUpdate(SessionStatus.SUSPENDED, reason);
        }
    };

    public enum SessionStatus {
        STARTING, STARTED, START_FAILED, ENDING, ENDED, RESUMING, RESUMED, RESUME_FAILED, SUSPENDED
    }

    //playback listener

    private RemoteMediaClient.Callback playbackListener;

    private RemoteMediaClient playbackListenerClient;

    private void startPlaybackListener() {
        if (playbackListener != null) return;
        RemoteMediaClient client = getRemoteMediaClient();
        if (client == null) return;
        AppUtils.log("startPlaybackListener");
        playbackListener = createPlaybackListener();
        playbackListenerClient = client;
        client.registerCallback(playbackListener);
    }

    private void stopPlaybackListener() {
        if (playbackListener == null) return;
        AppUtils.log("stopPlaybackListener");
        if (playbackListenerClient != null) {
            playbackListenerClient.unregisterCallback(playbackListener);
        }
        playbackListener = null;
        playbackListenerClient = null;
    }

    private RemoteMediaClient.Callback createPlaybackListener() {
        return new RemoteMediaClient.Callback() {

            @Override
            public void onStatusUpdated() {
                super.onStatusUpdated();

                RemoteMediaClient remoteMediaClient = getRemoteMediaClient();
                if (remoteMediaClient == null) return;

                int stateId = remoteMediaClient.getPlayerState();
                AppUtils.log("onStatusUpdated state=" + stateId);

                listener.onPlaybackUpdate(remoteMediaClient, stateId);

                if (stateId == PLAYER_STATE_IDLE) {
                    proxyServiceConnector.stopProxyServer(context);
                }
            }

            @Override
            public void onMediaError(@NonNull MediaError mediaError) {
                super.onMediaError(mediaError);
                AppUtils.log("onMediaError " + mediaError.toJson());
            }

        };
    }

    //listener

    private Listener listener = new Listener() {
        @Override
        public void onSessionUpdate(SessionStatus sessionStatus, Object... data) {
        }

        @Override
        public void onPlaybackRequested(Stream stream) {
        }

        @Override
        public void onPlaybackStarted(Stream stream, String error) {
        }

        @Override
        public void onPlaybackUpdate(RemoteMediaClient remoteMediaClient, int stateId) {
        }
    };

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public interface Listener {

        void onSessionUpdate(SessionStatus sessionStatus, Object... data);

        void onPlaybackRequested(Stream stream);

        void onPlaybackStarted(Stream stream, String error);

        void onPlaybackUpdate(RemoteMediaClient remoteMediaClient, int stateId);

    }
}
