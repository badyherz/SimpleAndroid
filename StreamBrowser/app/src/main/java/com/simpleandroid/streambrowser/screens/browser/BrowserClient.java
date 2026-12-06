package com.simpleandroid.streambrowser.screens.browser;

import android.graphics.Bitmap;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.annotation.Nullable;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.simpleandroid.streambrowser.screens.stream.Stream;
import com.simpleandroid.streambrowser.utils.AdBlocker;
import com.simpleandroid.streambrowser.utils.AppUtils;
import com.simpleandroid.streambrowser.utils.SubtitleUtils;
import com.simpleandroid.streambrowser.utils.UrlUtils;

public class BrowserClient extends WebViewClient {

    /** File extensions of requests that are offered as streams. */
    private static final Set<String> STREAM_EXTENSIONS = new HashSet<>(Arrays.asList(
            "m3u8", "mp4", "mpd", "m4v", "webm"
    ));

    @Override
    public boolean shouldOverrideUrlLoading(WebView webView, WebResourceRequest request) {
        Browser browser = (Browser) webView;
        Browser.Listener listener = browser.getListener();
        if (listener == null) return false;

        //iframes may load whatever they like; only navigations of the page itself are checked
        if (!request.isForMainFrame()) return false;

        String oldUrl = webView.getUrl();
        String newUrl = request.getUrl().toString();

        if (!UrlUtils.isWebUrl(newUrl)) {
            listener.onBlockedAddress(newUrl);
            return true;
        }

        //a page that sends the user to an ad server (pop-up, click overlay): dropped quietly. Addresses typed
        //in the address bar do not come through here, so the user can still open such a server on purpose.
        //The lists the user added are long and not curated: a link the user tapped is only checked against the
        //built-in list, so tapping a link to a site that is on one of them still works.
        if (listener.isAdBlockEnabled()) {
            boolean tappedByUser = request.hasGesture() && !request.isRedirect();
            boolean adServer = tappedByUser ? AdBlocker.isBuiltInBlockedUrl(newUrl) : AdBlocker.isBlockedUrl(newUrl);
            if (adServer) {
                AppUtils.log("ad redirect blocked: " + newUrl);
                return true;
            }
        }

        String oldDomain = UrlUtils.getDomainNameFromURL(oldUrl);
        String newDomain = UrlUtils.getDomainNameFromURL(newUrl);

        //true = block request, false = allow request
        boolean blockRequest = false;
        if (!oldDomain.isEmpty() && !newDomain.equalsIgnoreCase(oldDomain)) {
            blockRequest = !listener.onRedirect(oldUrl, newUrl);
        }

        if (!blockRequest) {
            listener.onRequestPage(newUrl);
        }

        return blockRequest;
    }

    private final List<String> cachedSubtitles = new ArrayList<>();

    /** Called on a background thread of the WebView, for every request of a page (scripts, images, frames, videos). */
    @Nullable
    @Override
    public WebResourceResponse shouldInterceptRequest(WebView webView, WebResourceRequest request) {

        String url = request.getUrl().toString();

        //ad blocking: a request to a known ad or tracking server gets an empty answer. It also never reaches the
        //stream detection below, so ad videos are not offered as streams. The page itself is never blocked here.
        if (!request.isForMainFrame() && isAdBlockEnabled(webView) && AdBlocker.isBlockedUrl(url)) {
            AppUtils.log("ad blocked: " + url);
            return createBlockedResponse();
        }

        String fileName = UrlUtils.getFileNameFromUrl(url).toLowerCase(Locale.ROOT);
        int dot = fileName.lastIndexOf('.');
        String extension = dot >= 0 ? fileName.substring(dot + 1) : "";

        Map<String, String> headers = request.getRequestHeaders();

        if (SubtitleUtils.getSubtitleMimeTypeFromExtension(extension) != null) { //subtitles

            synchronized (cachedSubtitles) {
                if (!cachedSubtitles.contains(url)) cachedSubtitles.add(url);
            }

        } else if (STREAM_EXTENSIONS.contains(extension)) { //streams

            onFindStream(webView, url, headers);

        }

        return super.shouldInterceptRequest(webView, request);
    }

    private static boolean isAdBlockEnabled(WebView webView) {
        Browser.Listener listener = ((Browser) webView).getListener();
        return listener != null && listener.isAdBlockEnabled();
    }

    private static WebResourceResponse createBlockedResponse() {
        WebResourceResponse response = new WebResourceResponse("text/plain", "UTF-8", new ByteArrayInputStream(new byte[0]));
        response.setStatusCodeAndReasonPhrase(403, "Blocked");
        return response;
    }

    private void onFindStream(WebView webView, String url, Map<String, String> headers) {
        List<String> subtitles;
        synchronized (cachedSubtitles) {
            subtitles = new ArrayList<>(cachedSubtitles);
        }

        webView.post(() -> {

            Browser browser = (Browser) webView;
            Browser.Listener listener = browser.getListener();
            if (listener == null) return;

            Stream stream = new Stream(
                    url,
                    webView.getUrl(),
                    webView.getTitle(),
                    headers,
                    new ArrayList<>(),
                    subtitles,
                    0
            );
            listener.onFindStream(stream);

        });
    }

    @Override
    public void onPageStarted(WebView webView, String url, Bitmap favicon) {
        super.onPageStarted(webView, url, favicon);

        synchronized (cachedSubtitles) {
            cachedSubtitles.clear();
        }

        Browser.Listener listener = ((Browser) webView).getListener();
        if (listener != null) listener.onStartLoadPage(url);
    }

    @Override
    public void onPageFinished(WebView webView, String url) {
        super.onPageFinished(webView, url);

        Browser.Listener listener = ((Browser) webView).getListener();
        if (listener != null) listener.onFinishLoadPage(url);
    }

    @Override
    public void doUpdateVisitedHistory(WebView webView, String url, boolean isReload) {
        super.doUpdateVisitedHistory(webView, url, isReload);

        Browser.Listener listener = ((Browser) webView).getListener();
        if (listener != null) listener.onUpdateUrl(url);
    }

    @Override
    public boolean onRenderProcessGone(WebView webView, RenderProcessGoneDetail detail) {
        //without this the whole app is killed when the web content process crashes or runs out of memory
        Browser.Listener listener = ((Browser) webView).getListener();
        if (listener != null) listener.onRenderProcessGone();
        return true;
    }
}
