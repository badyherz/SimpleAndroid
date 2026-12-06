package com.simpleandroid.streambrowser.screens.browser;

import android.app.Application;
import android.graphics.Bitmap;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import com.simpleandroid.streambrowser.database.AppDatabase;
import com.simpleandroid.streambrowser.database.BrowserHistoryDao;
import com.simpleandroid.streambrowser.screens.settings.SettingsManager;
import com.simpleandroid.streambrowser.screens.stream.Stream;
import com.simpleandroid.streambrowser.utils.AppUtils;
import com.simpleandroid.streambrowser.utils.ImageUtils;
import com.simpleandroid.streambrowser.utils.UrlUtils;
import com.simpleandroid.streambrowser.utils.async.Async;

public class BrowserViewModel extends AndroidViewModel {

    private static final int BACK_STACK_SIZE = 20;

    private final BrowserHistoryDao historyDao;

    private final LiveData<List<BrowserDestination>> destinationList;

    private final SettingsManager settingsManager;

    public BrowserViewModel(@NonNull Application application) {
        super(application);
        AppUtils.log("init BrowserViewModel");

        settingsManager = new SettingsManager(application);
        desktopMode = new MutableLiveData<>(settingsManager.isDesktopMode());

        AppDatabase database = AppDatabase.getInstance(application);
        historyDao = database.getBrowserHistoryDao();
        destinationList = historyDao.getAll();

        clearDestinations(BACK_STACK_SIZE);
    }

    //settings (read every time: they can change while the app runs)

    public boolean getBlockAds() {
        return settingsManager.isBlockAds();
    }

    public boolean getBlockRedirects() {
        return settingsManager.isBlockRedirects();
    }

    public boolean getShowRedirectMessages() {
        return settingsManager.isShowRedirectMessages();
    }

    public SettingsManager getSettingsManager() {
        return settingsManager;
    }

    //current page (what the bookmark button saves)

    private String currentUrl;

    private String currentTitle;

    private Bitmap currentFavicon;

    public void setCurrentPage(@Nullable String url, @Nullable String title, @Nullable Bitmap favicon) {
        if (url != null && url.equals(currentUrl)) {
            //same page: keep what we already know when the new value is missing
            if (title != null) currentTitle = title;
            if (favicon != null) currentFavicon = favicon;
        } else {
            currentUrl = url;
            currentTitle = title;
            currentFavicon = favicon;
        }
    }

    @Nullable
    public String getCurrentUrl() {
        return currentUrl;
    }

    /** The current page as a destination, or null if no web page is loaded. */
    @Nullable
    public BrowserDestination getCurrentPage() {
        if (currentUrl == null || !UrlUtils.isWebUrl(currentUrl)) return null;
        String title = currentTitle != null && !currentTitle.trim().isEmpty()
                ? currentTitle.trim()
                : UrlUtils.getHostFromURL(currentUrl);
        return new BrowserDestination(currentUrl, title, ImageUtils.bytesFromBitmap(currentFavicon), System.currentTimeMillis());
    }

    //streams

    private final List<Stream> rawStreams = new ArrayList<>();
    private final MutableLiveData<List<Stream>> streams = new MutableLiveData<>(rawStreams);

    public void addStream(Stream stream) {
        rawStreams.remove(stream); //equal streams: keep the newest (its headers are the freshest)
        rawStreams.add(stream);
        notifyUpdate();
    }

    public void clearStreams() {
        if (rawStreams.isEmpty()) return;
        rawStreams.clear();
        notifyUpdate();
    }

    private void notifyUpdate() {
        streams.setValue(new ArrayList<>(rawStreams));
    }

    public MutableLiveData<List<Stream>> getStreams() {
        return streams;
    }

    //request load url

    private final MutableLiveData<BrowserRequest> requestLoadUrl = new MutableLiveData<>();

    public MutableLiveData<BrowserRequest> getRequestLoadUrl() {
        return requestLoadUrl;
    }

    public void setRequestLoadUrl(BrowserRequest request) {
        requestLoadUrl.setValue(request);
    }

    //pause the video of the page (the app plays the stream itself)

    private final MutableLiveData<Long> pauseMediaRequest = new MutableLiveData<>();

    public MutableLiveData<Long> getPauseMediaRequest() {
        return pauseMediaRequest;
    }

    /** Asks the browser to pause the videos of the page, e.g. when the app starts to play a stream. */
    public void requestPauseMedia() {
        pauseMediaRequest.setValue(System.currentTimeMillis());
    }

    //request desktop mode change

    private final MutableLiveData<Boolean> desktopMode;

    public MutableLiveData<Boolean> getDesktopMode() {
        return desktopMode;
    }

    public void setDesktopMode(boolean enabled) {
        settingsManager.setDesktopMode(enabled);
        desktopMode.setValue(enabled);
    }

    //browser history

    public LiveData<List<BrowserDestination>> getDestinationList() {
        return destinationList;
    }

    /** The visited pages, newest first. Index 0 is the current page. */
    @Nullable
    public BrowserDestination getDestination(int index) {
        List<BrowserDestination> destinations = getDestinationList().getValue();
        if (destinations == null) return null;
        return destinations.size() > index ? destinations.get(index) : null;
    }

    /** The pages before the current one, newest first. */
    public List<BrowserDestination> getPreviousDestinations(int max) {
        List<BrowserDestination> destinations = getDestinationList().getValue();
        if (destinations == null || destinations.size() < 2) return new ArrayList<>();
        return new ArrayList<>(destinations.subList(1, Math.min(destinations.size(), 1 + max)));
    }

    public boolean goBack() {
        BrowserDestination previousDestination = getDestination(1);
        if (previousDestination == null) return false;
        goBack(previousDestination);
        return true;
    }

    public void goBack(BrowserDestination destination) {
        deleteDestinationsAfter(destination);
        setRequestLoadUrl(new BrowserRequest(destination.getUrl()));
    }

    //browser history database (one database thread: the delete above is done before the insert of the loaded page)

    public void addDestination(BrowserDestination destination) {
        Async.executeDb(() -> historyDao.insert(destination));
    }

    private void deleteDestinationsAfter(BrowserDestination destination) {
        Async.executeDb(() -> historyDao.deleteAfter(destination.getTime()));
    }

    private void clearDestinations(int keepCount) {
        Async.executeDb(
                () -> historyDao.clear(keepCount),
                (Consumer<Integer>) count -> AppUtils.log("deleted " + count + " BrowserDestinations")
        );
    }

}
