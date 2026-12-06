package com.simpleandroid.streambrowser.screens.stream;

import android.content.Intent;
import android.os.Bundle;
import android.view.Menu;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.PopupMenu;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.ui.PlayerView;

import com.google.android.material.bottomnavigation.BottomNavigationView;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.simpleandroid.streambrowser.R;
import com.simpleandroid.streambrowser.screens.browser.BrowserRequest;
import com.simpleandroid.streambrowser.screens.browser.BrowserViewModel;
import com.simpleandroid.streambrowser.screens.main.MainViewModel;
import com.simpleandroid.streambrowser.screens.player.PlaybackErrors;
import com.simpleandroid.streambrowser.screens.player.PlayerActivity;
import com.simpleandroid.streambrowser.screens.player.ScrubPreview;
import com.simpleandroid.streambrowser.screens.main.SnackbarRequest;
import com.simpleandroid.streambrowser.screens.settings.SettingsManager;
import com.simpleandroid.streambrowser.utils.ResumeRules;
import com.simpleandroid.streambrowser.screens.player.PlayerUi;
import com.simpleandroid.streambrowser.screens.player.PlayerViewModel;
import com.simpleandroid.streambrowser.screens.sheet.SheetFragment;
import com.simpleandroid.streambrowser.screens.sheet.SheetRequest;
import com.simpleandroid.streambrowser.utils.AppUtils;
import com.simpleandroid.streambrowser.utils.UrlUtils;
import com.simpleandroid.streambrowser.utils.async.Async;

@androidx.annotation.OptIn(markerClass = UnstableApi.class)
public class StreamInfoFragment extends SheetFragment {

    public StreamInfoFragment() {
        super(R.layout.fragment_stream_info, R.string.fragment_stream_info_title, true);
    }

    private MainViewModel mainViewModel;

    private PlayerViewModel playerViewModel;

    private StreamViewModel streamViewModel;

    private BrowserViewModel browserViewModel;

    private PlayerView video;

    private ScrubPreview scrubPreview;

    private Player player;

    private Stream stream;

    private List<Variant> streamVariants = new ArrayList<>();

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        mainViewModel = new ViewModelProvider(requireActivity()).get(MainViewModel.class);
        playerViewModel = new ViewModelProvider(requireActivity()).get(PlayerViewModel.class);
        streamViewModel = new ViewModelProvider(requireActivity()).get(StreamViewModel.class);
        browserViewModel = new ViewModelProvider(requireActivity()).get(BrowserViewModel.class);

        stream = streamViewModel.getInfoStream();
        if (stream == null) { //e.g. after the app was restored by the system
            mainViewModel.goBackToPreviousSheet();
            return;
        }

        video = view.findViewById(R.id.fragment_stream_info_video);
        video.setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS);
        video.setControllerAutoShow(true);
        video.setShowSubtitleButton(true);
        video.setFullscreenButtonClickListener(isFullScreen -> play(stream));
        PlayerUi.setFullscreenIcon(video, false);

        //preview frames while seeking, also in the small player
        FrameLayout videoContainer = view.findViewById(R.id.fragment_stream_info_video_container);
        scrubPreview = new ScrubPreview(requireContext(), videoContainer, video, new SettingsManager(requireContext()), 128);

        BottomNavigationView actionbar = view.findViewById(R.id.fragment_stream_info_actionbar);
        actionbar.setSelectedItemId(R.id.action_stream_none);
        actionbar.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.action_stream_resolutions) {
                openVariantsPopup(actionbar, streamVariants, variant -> openVariantStream(stream, variant));
            } else if (id == R.id.action_stream_share) {
                share(stream);
            } else if (id == R.id.action_stream_cast) {
                cast(stream);
            } else if (id == R.id.action_stream_play) {
                play(stream);
            }
            return false;
        });

        if (UrlUtils.isWebUrl(stream.getStreamUrl())) {
            checkStreamVariants(stream, variants -> {
                if (!isAdded()) return;
                streamVariants = variants;
                actionbar.getMenu().findItem(R.id.action_stream_resolutions).setVisible(!streamVariants.isEmpty());
            });
        }
        actionbar.getMenu().findItem(R.id.action_stream_share).setVisible(!stream.isLocalFile());
    }

    @Override
    public void onStart() {
        super.onStart();
        if (stream == null) return;

        //the small player records too: the history shows what was watched and playback continues next time
        player = playerViewModel.start(stream, true, this::showResumedMessage);
        player.addListener(playerListener);
        video.setPlayer(player);
        //the streams are usually found while the video of the page plays: do not play both
        browserViewModel.requestPauseMedia();
        scrubPreview.setPlayer(player, stream);
        PlayerUi.setFullscreenIcon(video, false); //the player view switched the icon when it opened the full screen player
    }

    @Override
    public void onPause() {
        //the full screen player starts while this screen is still stopping: it must find the position saved
        playerViewModel.saveProgressNow();
        super.onPause();
    }

    @Override
    public void onStop() {
        super.onStop();

        if (scrubPreview != null) scrubPreview.release();
        if (video != null) video.setPlayer(null);
        if (player != null) player.removeListener(playerListener);
        player = null;
        playerViewModel.stop();
    }

    @Override
    public void onDestroyView() {
        if (scrubPreview != null) scrubPreview.release();
        super.onDestroyView();
    }

    private final Player.Listener playerListener = new Player.Listener() {
        @Override
        public void onPlayerError(PlaybackException error) {
            if (PlaybackErrors.isStreamGone(error)) showStreamGoneMessage();
        }
    };

    /**
     * The address of an old stream does not work any more (it expired): tells the user to find the stream again
     * on its web page and offers to open that page.
     */
    private void showStreamGoneMessage() {
        String sourceUrl = stream.getSourceUrl();
        boolean canOpenPage = !stream.isLocalFile() && UrlUtils.isWebUrl(sourceUrl);

        SnackbarRequest.SnackbarAction action = !canOpenPage ? null : new SnackbarRequest.SnackbarAction(
                getString(R.string.stream_gone_open_page),
                () -> {
                    browserViewModel.setRequestLoadUrl(new BrowserRequest(sourceUrl));
                    mainViewModel.closeSheet();
                });
        mainViewModel.showSnackbar(new SnackbarRequest(getString(R.string.stream_gone_message), action));
    }

    private void showResumedMessage(long positionMs) {
        mainViewModel.showSnackbar(new SnackbarRequest(
                getString(R.string.player_resumed_short, ResumeRules.formatTime(positionMs)),
                new SnackbarRequest.SnackbarAction(getString(R.string.player_start_over), () -> {
                    if (player != null) player.seekTo(0);
                })
        ));
    }

    private void openVariantStream(Stream stream, Variant variant) {
        Stream variantStream = new Stream(
                variant.url,
                stream.getSourceUrl(),
                stream.getTitle(),
                stream.getHeaders(),
                stream.getThumbnailUrls(),
                stream.getSubtitleUrls(),
                0L
        );
        streamViewModel.setInfoStream(variantStream);
        mainViewModel.openSheet(new SheetRequest(StreamInfoFragment.class));
    }

    private void share(Stream stream) {
        AppUtils.openShareDialog(requireContext(), stream.getStreamUrl());
    }

    private void cast(Stream stream) {
        mainViewModel.closeSheet();
        streamViewModel.play(new StreamRequest(stream));
    }

    /** Opens the full screen player. The sheet stays open: leaving the full screen player returns to this small view. */
    private void play(Stream stream) {
        Intent intent = new Intent(getApplicationContext(), PlayerActivity.class);
        intent.putExtra(PlayerActivity.EXTRA_STREAM, stream.toJson().toString());
        startActivity(intent);
    }

    //hls playlist variants

    private static class Variant {
        String url;
        int height;
        long bandwidth;

        String getLabel() {
            String quality = height > 0 ? height + "p" : "";
            String rate = bandwidth > 0 ? String.format(Locale.ROOT, "%.1f Mbps", bandwidth / 1_000_000.0) : "";
            if (!quality.isEmpty() && !rate.isEmpty()) return quality + " (" + rate + ")";
            return !quality.isEmpty() ? quality : (!rate.isEmpty() ? rate : url);
        }
    }

    private void checkStreamVariants(Stream stream, Consumer<List<Variant>> callback) {
        String url = stream.getStreamUrl();
        Map<String, String> headers = stream.getPlaybackHeaders();

        Async.execute(
                () -> {
                    List<Variant> none = new ArrayList<>();
                    if (!UrlUtils.getFileNameFromUrl(url).toLowerCase(Locale.ROOT).endsWith(".m3u8")) {
                        return none;
                    }
                    HttpURLConnection connection = null;
                    try {
                        connection = UrlUtils.connectToUrl(url, headers);
                        if (connection.getResponseCode() / 100 != 2) return none;
                        return readHlsMultivariantPlaylist(connection.getInputStream(), url);
                    } catch (Exception e) {
                        AppUtils.log("checkStreamVariants()", e);
                        return none;
                    } finally {
                        if (connection != null) connection.disconnect();
                    }
                },
                callback,
                8000L
        );
    }

    //https://developer.apple.com/documentation/http-live-streaming/creating-a-multivariant-playlist
    private List<Variant> readHlsMultivariantPlaylist(InputStream inputStream, String playlistUrl) {
        List<Variant> variants = new ArrayList<>();

        try (InputStreamReader streamReader = new InputStreamReader(inputStream, StandardCharsets.UTF_8);
             BufferedReader reader = new BufferedReader(streamReader)) {

            String firstLine = reader.readLine();
            if (firstLine == null || !firstLine.trim().startsWith("#EXTM3U")) {
                return variants;
            }

            String variantPrefix = "#EXT-X-STREAM-INF:";
            Pattern resolutionPattern = Pattern.compile("RESOLUTION=\\d+x(\\d+)");
            Pattern bandwidthPattern = Pattern.compile("(?:^|,)BANDWIDTH=(\\d+)");

            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.startsWith(variantPrefix)) {
                    continue;
                }

                Variant variant = new Variant();

                String info = line.substring(variantPrefix.length());
                Matcher resolution = resolutionPattern.matcher(info);
                if (resolution.find()) variant.height = Integer.parseInt(resolution.group(1));
                Matcher bandwidth = bandwidthPattern.matcher(info);
                if (bandwidth.find()) variant.bandwidth = Long.parseLong(bandwidth.group(1));

                String uri = reader.readLine();
                while (uri != null && (uri.trim().isEmpty() || uri.startsWith("#"))) { //skip blank lines and comments
                    uri = reader.readLine();
                }
                if (uri == null) break;
                variant.url = UrlUtils.resolve(playlistUrl, uri);

                variants.add(variant);
            }

        } catch (IOException | NumberFormatException e) {
            AppUtils.log("readHlsMultivariantPlaylist()", e);
        }

        //best quality first
        Collections.sort(variants, (a, b) -> a.height != b.height
                ? Integer.compare(b.height, a.height)
                : Long.compare(b.bandwidth, a.bandwidth));
        return variants;
    }

    private void openVariantsPopup(View view, List<Variant> variants, Consumer<Variant> onSelect) {
        PopupMenu popup = new PopupMenu(view.getContext(), view);
        Menu menu = popup.getMenu();

        int i = 0;
        for (Variant variant : variants) {
            menu.add(Menu.NONE, i, i, variant.getLabel());
            i++;
        }

        popup.setOnMenuItemClickListener(item -> {
            onSelect.accept(variants.get(item.getItemId()));
            return true;
        });

        popup.show();
    }

}
