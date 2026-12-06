package com.simpleandroid.streambrowser;

import android.app.Application;
import android.content.pm.ApplicationInfo;

import com.simpleandroid.streambrowser.blocklist.BlocklistManager;
import com.simpleandroid.streambrowser.screens.settings.SettingsManager;
import com.simpleandroid.streambrowser.utils.AppUtils;
import com.simpleandroid.streambrowser.utils.ImageUtils;
import com.simpleandroid.streambrowser.utils.async.Async;
import com.simpleandroid.streambrowser.utils.async.TimeoutHandler;

public class App extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        //the log only gets messages (they contain addresses) in a debug build
        AppUtils.setDebugLogging((getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0);
        new SettingsManager(this).applyTheme();
        ImageUtils.initializeBitmapCache();
        TimeoutHandler.startTimeoutScheduler();

        //the block lists of the user are read in the background: until they are loaded only the built-in list works
        BlocklistManager blocklists = BlocklistManager.getInstance(this);
        Async.execute(blocklists::load);
    }

}
