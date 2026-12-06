package com.simpleandroid.streambrowser.screens.browser;

import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.ImageButton;
import android.widget.PopupMenu;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.mediarouter.app.MediaRouteButton;

import com.google.android.gms.cast.framework.CastButtonFactory;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.List;

import com.simpleandroid.streambrowser.R;
import com.simpleandroid.streambrowser.screens.cast.CastViewModel;
import com.simpleandroid.streambrowser.screens.main.MainViewModel;
import com.simpleandroid.streambrowser.screens.main.SnackbarRequest;
import com.simpleandroid.streambrowser.screens.settings.SearchEngine;
import com.simpleandroid.streambrowser.screens.stream.Stream;
import com.simpleandroid.streambrowser.utils.AppUtils;
import com.simpleandroid.streambrowser.utils.ImageUtils;
import com.simpleandroid.streambrowser.utils.InputResolver;
import com.simpleandroid.streambrowser.utils.UrlUtils;

public class BrowserFragment extends Fragment {

    public BrowserFragment() {
        super(R.layout.fragment_browser);
    }

    private BrowserViewModel browserViewModel;

    private MainViewModel mainViewModel;

    private Browser webView;

    private boolean webViewDestroyed = false;

    private boolean initialLoadRequested = false;

    private LinearProgressIndicator progressBar;

    private TextInputEditText urlInput;

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        browserViewModel = new ViewModelProvider(requireActivity()).get(BrowserViewModel.class);
        mainViewModel = new ViewModelProvider(requireActivity()).get(MainViewModel.class);

        webView = view.findViewById(R.id.fragment_browser_webview);
        progressBar = view.findViewById(R.id.fragment_browser_loader);
        urlInput = view.findViewById(R.id.fragment_browser_input_url);

        webView.setDesktopMode(Boolean.TRUE.equals(browserViewModel.getDesktopMode().getValue()));
        webView.setListener(browserListener);

        browserViewModel.getRequestLoadUrl().observe(getViewLifecycleOwner(), request -> {
            if (request != null) {
                browserViewModel.setRequestLoadUrl(null); //handled: do not deliver it again to a new view
                webView.loadUrl(request.getUrl(), request.getHeaders());
            }
        });

        //started after the view was created: ignore a request that was made before (it would pause a new page)
        long created = System.currentTimeMillis();
        browserViewModel.getPauseMediaRequest().observe(getViewLifecycleOwner(), time -> {
            if (time != null && time >= created && !webViewDestroyed) webView.pauseAllMedia();
        });

        browserViewModel.getDesktopMode().observe(getViewLifecycleOwner(), desktopMode -> {
            if (desktopMode != null && webView.getDesktopMode() != desktopMode) {
                webView.setDesktopMode(desktopMode);
                webView.reload();
            }
        });

        browserViewModel.getDestinationList().observe(getViewLifecycleOwner(), destinations -> {
            //open the last visited page once, when the app starts
            if (!initialLoadRequested && webView.getUrl() == null) {
                initialLoadRequested = true;
                String url = !destinations.isEmpty()
                        ? destinations.get(0).getUrl()
                        : browserViewModel.getSettingsManager().getSearchEngine().getHomeUrl();
                browserViewModel.setRequestLoadUrl(new BrowserRequest(url));
            }
        });

        //address bar

        urlInput.setOnEditorActionListener((v, actionId, event) -> {
            boolean enterKey = event != null
                    && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                    && event.getAction() == KeyEvent.ACTION_DOWN;
            if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE || enterKey) {
                openUrl(v.getText() != null ? v.getText().toString() : "");
                return true;
            }
            return false;
        });
        urlInput.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                urlInput.post(() -> urlInput.selectAll());
            } else {
                showCurrentUrl();
            }
        });

        TextInputLayout urlLayout = view.findViewById(R.id.fragment_browser_layout_url);
        urlLayout.setEndIconOnClickListener(v -> webView.reload());

        ImageButton backButton = view.findViewById(R.id.fragment_browser_button_back);
        backButton.setOnClickListener(v -> {
            if (!browserViewModel.goBack()) {
                mainViewModel.showSnackbar(new SnackbarRequest(getString(R.string.snackbar_no_previous_page)));
            }
        });
        backButton.setOnLongClickListener(v -> {
            openBrowserHistoryDialog(v);
            return true;
        });

        ImageButton homeButton = view.findViewById(R.id.fragment_browser_button_home);
        homeButton.setOnClickListener(v -> {
            urlInput.clearFocus();
            AppUtils.closeKeyboard(urlInput);
            String homeUrl = browserViewModel.getSettingsManager().getSearchEngine().getHomeUrl();
            browserViewModel.setRequestLoadUrl(new BrowserRequest(homeUrl));
        });

        MediaRouteButton mediaRouteButton = view.findViewById(R.id.fragment_browser_button_cast);
        CastViewModel castViewModel = new ViewModelProvider(requireActivity()).get(CastViewModel.class);
        if (castViewModel.getCastManager().isAvailable()) {
            try {
                CastButtonFactory.setUpMediaRouteButton(requireContext().getApplicationContext(), mediaRouteButton);
            } catch (Exception e) {
                AppUtils.log("setUpMediaRouteButton()", e);
                mediaRouteButton.setVisibility(View.GONE);
            }
        } else {
            mediaRouteButton.setVisibility(View.GONE);
        }
    }

    private final Browser.Listener browserListener = new Browser.Listener() {

        @Override
        public void onRequestPage(String url) {
            showUrl(url);

            progressBar.setIndeterminate(true);
            progressBar.setVisibility(View.VISIBLE);
        }

        @Override
        public void onStartLoadPage(String url) {
            showUrl(url);

            progressBar.setProgress(0, false);
            progressBar.setVisibility(View.VISIBLE);

            browserViewModel.clearStreams();
        }

        @Override
        public void onFinishLoadPage(String url) {
            progressBar.setProgress(100, true);
            progressBar.setVisibility(View.GONE);
        }

        @Override
        public void onUpdateUrl(String url) {
            showUrl(url);

            //title and icon of the previous page may still be set: they arrive with onUpdateTitle/onUpdateFavicon
            browserViewModel.setCurrentPage(url, null, null);

            addDestination(url, webView.getTitle(), webView.getFavicon());
        }

        @Override
        public void onUpdateTitle(String title) {
            browserViewModel.setCurrentPage(webView.getUrl(), title, null);
            addDestination(webView.getUrl(), title, webView.getFavicon());
        }

        @Override
        public void onUpdateFavicon(Bitmap favicon) {
            browserViewModel.setCurrentPage(webView.getUrl(), null, favicon);
            addDestination(webView.getUrl(), webView.getTitle(), favicon);
        }

        @Override
        public void onUpdateProgress(int progress) {
            progressBar.setIndeterminate(false);
            progressBar.setProgress(progress);
        }

        @Override
        public boolean onRedirect(String oldUrl, String newUrl) {
            if (!browserViewModel.getBlockRedirects()) {
                return true;
            }

            //links on search result pages are meant to leave the site
            if (SearchEngine.isSearchPage(oldUrl)) {
                return true;
            }

            if (browserViewModel.getShowRedirectMessages()) {
                String domain = UrlUtils.getDomainNameFromURL(newUrl);

                mainViewModel.showSnackbar(new SnackbarRequest(
                        getString(R.string.snackbar_redirect_message, domain),
                        new SnackbarRequest.SnackbarAction(
                                getString(R.string.snackbar_redirect_action),
                                () -> browserViewModel.setRequestLoadUrl(new BrowserRequest(newUrl))
                        )
                ));
            }

            return false;
        }

        @Override
        public void onBlockedAddress(String url) {
            if (browserViewModel.getShowRedirectMessages()) {
                mainViewModel.showSnackbar(new SnackbarRequest(getString(R.string.snackbar_blocked_address, UrlUtils.getScheme(url))));
            }
        }

        @Override
        public boolean isAdBlockEnabled() {
            return browserViewModel.getBlockAds();
        }

        @Override
        public void onFindStream(Stream stream) {
            browserViewModel.addStream(stream);
        }

        @Override
        public void onTouch() {
            if (urlInput.isFocused()) {
                urlInput.clearFocus();

                AppUtils.closeKeyboard(urlInput);
            }
        }

        @Override
        public void onRenderProcessGone() {
            AppUtils.log("web content process gone");
            destroyWebView();
            mainViewModel.showSnackbar(new SnackbarRequest(getString(R.string.snackbar_browser_crashed)));
            if (isAdded()) requireActivity().recreate();
        }
    };

    @Override
    public void onPause() {
        if (!webViewDestroyed) webView.onPause();
        super.onPause();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (!webViewDestroyed) webView.onResume();
    }

    @Override
    public void onDestroyView() {
        destroyWebView();
        super.onDestroyView();
    }

    private void destroyWebView() {
        if (webViewDestroyed || webView == null) return;
        webViewDestroyed = true;
        webView.setListener(null);
        webView.stopLoading();
        if (webView.getParent() instanceof ViewGroup) {
            ((ViewGroup) webView.getParent()).removeView(webView);
        }
        webView.destroy();
    }

    //address bar

    /** Shows the address in the bar, unless the user is typing in it. */
    private void showUrl(String url) {
        if (url == null || urlInput.hasFocus()) return;
        urlInput.setText(url);
    }

    private void showCurrentUrl() {
        String url = webView.getUrl();
        if (url != null) urlInput.setText(url);
    }

    private void openUrl(String input) {
        SearchEngine engine = browserViewModel.getSettingsManager().getSearchEngine();
        String url = InputResolver.resolve(input, engine.getSearchPrefix());

        urlInput.clearFocus();
        AppUtils.closeKeyboard(urlInput);
        if (url == null) {
            showCurrentUrl();
            return;
        }
        browserViewModel.setRequestLoadUrl(new BrowserRequest(url));
    }

    private void addDestination(String url, String title, Bitmap favicon) {
        if (!UrlUtils.isWebUrl(url)) return;
        browserViewModel.addDestination(new BrowserDestination(url, title, ImageUtils.bytesFromBitmap(favicon), System.currentTimeMillis()));
    }

    private void openBrowserHistoryDialog(View view) {
        List<BrowserDestination> destinations = browserViewModel.getPreviousDestinations(5);
        if (destinations.isEmpty()) {
            mainViewModel.showSnackbar(new SnackbarRequest(getString(R.string.snackbar_no_previous_page)));
            return;
        }

        PopupMenu popup = new PopupMenu(view.getContext(), view);
        Menu menu = popup.getMenu();

        int i = 0;
        for (BrowserDestination destination : destinations) {
            String domainName = UrlUtils.getDomainNameFromURL(destination.getUrl());
            String title = destination.getTitle();
            String text = title != null && !title.trim().isEmpty() ? domainName + " | " + title.trim() : domainName;
            menu.add(Menu.NONE, i, i, text);
            i++;
        }

        popup.setOnMenuItemClickListener(item -> {
            browserViewModel.goBack(destinations.get(item.getItemId()));
            return true;
        });

        popup.show();
    }

}
