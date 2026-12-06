package com.simpleandroid.streambrowser.screens.browser;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.webkit.WebSettings;
import android.webkit.WebView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

import java.util.Collections;
import java.util.Map;

import com.simpleandroid.streambrowser.screens.stream.Stream;
import com.simpleandroid.streambrowser.utils.AppUtils;

public class Browser extends WebView {

    private String defaultUserAgent;

    public Browser(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);

        initializeBrowser();
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void initializeBrowser() {
        WebSettings settings = getSettings();

        defaultUserAgent = settings.getUserAgentString();

        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);

        settings.setJavaScriptEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setDomStorageEnabled(true);
        settings.setCacheMode(WebSettings.LOAD_NO_CACHE);

        //Pictures, audio and video over http are shown on https pages, like in other browsers; scripts and other
        //active content over http stay blocked. The default (never allow) hides media streams of such pages: the
        //request is blocked before the app can see it, so the stream is not found.
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);

        //pages have no business reading local files, or knowing where the phone is
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setGeolocationEnabled(false);

        setWebViewClient(new BrowserClient());
        setWebChromeClient(new BrowserChromeClient());

        installPauseListener();
    }

    //pausing the video of the page

    private static final String PAUSE_MESSAGE = "__sb_pause_media__";

    /**
     * Runs in every frame of every page, before the page's own scripts. A frame that gets the pause message
     * pauses its videos and passes the message on to its own frames. This reaches video players in frames of
     * other websites, which a script of the main page cannot touch.
     */
    private static final String PAUSE_LISTENER_SCRIPT = "(function(){"
            + "if(window.__sbPauseInstalled)return;window.__sbPauseInstalled=true;"
            + "function pauseHere(){var m=document.querySelectorAll('video,audio');"
            + "for(var i=0;i<m.length;i++){try{m[i].pause();}catch(e){}}"
            + "var f=document.querySelectorAll('iframe,frame');"
            + "for(var j=0;j<f.length;j++){try{f[j].contentWindow.postMessage('" + PAUSE_MESSAGE + "','*');}catch(e){}}}"
            + "window.addEventListener('message',function(e){if(e.data==='" + PAUSE_MESSAGE + "')pauseHere();});"
            + "})();";

    /** Same as above for the main page and for frames of the same website, without the listener in the frames. */
    private static final String PAUSE_NOW_SCRIPT = "(function(){"
            + "function pauseDoc(d){try{var m=d.querySelectorAll('video,audio');"
            + "for(var i=0;i<m.length;i++){try{m[i].pause();}catch(e){}}"
            + "var f=d.querySelectorAll('iframe,frame');"
            + "for(var j=0;j<f.length;j++){"
            + "try{if(f[j].contentDocument)pauseDoc(f[j].contentDocument);}catch(e){}"
            + "try{f[j].contentWindow.postMessage('" + PAUSE_MESSAGE + "','*');}catch(e){}}"
            + "}catch(e){}}"
            + "pauseDoc(document);})();";

    private void installPauseListener() {
        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                WebViewCompat.addDocumentStartJavaScript(this, PAUSE_LISTENER_SCRIPT, Collections.singleton("*"));
            }
        } catch (Exception e) {
            AppUtils.log("installPauseListener()", e); //videos in frames of other websites then keep playing
        }
    }

    /** Pauses every video and audio of the page, including those in frames. */
    public void pauseAllMedia() {
        evaluateJavascript(PAUSE_NOW_SCRIPT, null);
    }

    private boolean desktopMode = false;

    public boolean getDesktopMode() {
        return desktopMode;
    }

    public void setDesktopMode(boolean enabled) {
        desktopMode = enabled;

        String userAgent = enabled ? toDesktopUserAgent(defaultUserAgent) : defaultUserAgent;
        getSettings().setUserAgentString(userAgent);
        AppUtils.log("new user agent = " + userAgent);
    }

    /** "(Linux; Android 14; Pixel 8) ... Mobile Safari" becomes "(X11; Linux x86_64) ... Safari". */
    static String toDesktopUserAgent(String userAgent) {
        return userAgent
                .replaceAll("\\(Linux; Android[^)]*\\)", "(X11; Linux x86_64)")
                .replace(" Mobile", "");
    }

    @Override
    public void loadUrl(@NonNull String url) {
        super.loadUrl(url);
        if (listener != null) listener.onRequestPage(url);
    }

    @Override
    public void loadUrl(@NonNull String url, @NonNull Map<String, String> additionalHttpHeaders) {
        super.loadUrl(url, additionalHttpHeaders);
        if (listener != null) listener.onRequestPage(url);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (listener != null) listener.onTouch();
        return super.onTouchEvent(event);
    }

    //listener

    //read on the background threads of the WebView too (shouldInterceptRequest)
    private volatile Listener listener;

    @Nullable
    public Listener getListener() {
        return listener;
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    interface Listener {

        void onRequestPage(String url);

        void onStartLoadPage(String url);

        void onFinishLoadPage(String url);

        void onUpdateUrl(String url);

        void onUpdateTitle(String title);

        void onUpdateFavicon(Bitmap favicon);

        void onUpdateProgress(int progress);

        /** @return true to allow the navigation, false to block it. Only called when the site changes. */
        boolean onRedirect(String oldUrl, String newUrl);

        /** A page tried to open something that is not a web address (intent:, market:, ...). It is always blocked. */
        void onBlockedAddress(String url);

        /**
         * @return true if requests to known ad and tracking servers are blocked. Read on every request, from a
         * background thread of the WebView: it must be fast and must not touch views.
         */
        boolean isAdBlockEnabled();

        void onFindStream(Stream stream);

        void onTouch();

        /** The web content process died (out of memory). The WebView cannot be used anymore. */
        void onRenderProcessGone();
    }
}
