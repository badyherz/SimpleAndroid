package com.simpleandroid.streambrowser.screens.browser;

import android.graphics.Bitmap;
import android.webkit.WebChromeClient;
import android.webkit.WebView;

public class BrowserChromeClient extends WebChromeClient {

    @Override
    public void onReceivedTitle(WebView webView, String title) {
        super.onReceivedTitle(webView, title);

        Browser.Listener listener = ((Browser) webView).getListener();
        if (listener != null) listener.onUpdateTitle(title);
    }

    @Override
    public void onReceivedIcon(WebView webView, Bitmap favicon) {
        super.onReceivedIcon(webView, favicon);

        Browser.Listener listener = ((Browser) webView).getListener();
        if (listener != null) listener.onUpdateFavicon(favicon);
    }

    @Override
    public void onProgressChanged(WebView webView, int progress) {
        super.onProgressChanged(webView, progress);

        Browser.Listener listener = ((Browser) webView).getListener();
        if (listener != null) listener.onUpdateProgress(progress);
    }

}
