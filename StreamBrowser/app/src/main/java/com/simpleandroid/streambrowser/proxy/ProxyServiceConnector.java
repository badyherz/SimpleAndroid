package com.simpleandroid.streambrowser.proxy;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.IBinder;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import com.simpleandroid.streambrowser.utils.AppUtils;

public class ProxyServiceConnector {

    //https://developer.android.com/guide/components/bound-services

    /** Everyone waiting for the service to connect (several requests can arrive while it starts). */
    private final List<Consumer<ProxyServer>> callbacks = new ArrayList<>();

    private ProxyServer proxyServer;

    private boolean binding = false;

    private final ServiceConnection proxyServiceConnection = new ServiceConnection() {
        public void onServiceConnected(ComponentName className, IBinder service) {
            AppUtils.log("onServiceConnected");

            ProxyService proxyService = ((ProxyService.LocalBinder) service).getService();
            proxyServer = proxyService.getProxyServer();
            binding = false;

            List<Consumer<ProxyServer>> waiting = new ArrayList<>(callbacks);
            callbacks.clear();
            for (Consumer<ProxyServer> callback : waiting) {
                callback.accept(proxyServer);
            }
        }

        public void onServiceDisconnected(ComponentName className) {
            AppUtils.log("onServiceDisconnected");
            proxyServer = null;
            binding = false;
        }
    };

    public void startProxyServer(Context context, Consumer<ProxyServer> callback) {
        if (proxyServer != null) {
            callback.accept(proxyServer);
            return;
        }
        callbacks.add(callback);
        if (binding) return;
        binding = true;
        startProxyService(context);
        bindToProxyService(context);
    }

    public void stopProxyServer(Context context) {
        if (proxyServer == null && !binding) return;
        callbacks.clear();
        try {
            context.unbindService(proxyServiceConnection);
        } catch (IllegalArgumentException e) {
            AppUtils.log("unbindService()", e);
        }
        context.stopService(new Intent(context, ProxyService.class));
        proxyServer = null;
        binding = false;
    }

    private void startProxyService(Context context) {
        try {
            context.startForegroundService(new Intent(context, ProxyService.class));
        } catch (RuntimeException e) {
            //e.g. the system does not allow starting a foreground service right now
            AppUtils.log("startForegroundService()", e);
        }
    }

    private void bindToProxyService(Context context) {
        Intent intent = new Intent(context, ProxyService.class);
        context.bindService(intent, proxyServiceConnection, Context.BIND_AUTO_CREATE);
    }

}
