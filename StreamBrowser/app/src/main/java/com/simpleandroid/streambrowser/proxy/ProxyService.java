package com.simpleandroid.streambrowser.proxy;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Binder;
import android.os.IBinder;

import androidx.annotation.Nullable;

import com.simpleandroid.streambrowser.R;
import com.simpleandroid.streambrowser.screens.main.MainActivity;
import com.simpleandroid.streambrowser.utils.AppUtils;

/** Foreground service that keeps the proxy server for casting alive while the app is in the background. */
public class ProxyService extends Service {

    private static final int PROXY_PORT = 1111;

    private ProxyServer proxyServer;

    public ProxyServer getProxyServer() {
        return proxyServer;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        AppUtils.log("ProxyService onCreate");

        proxyServer = new ProxyServer(getApplicationContext(), PROXY_PORT);
        proxyServer.start();

        initNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        AppUtils.log("ProxyService onStartCommand");

        if (notification == null) {
            notification = createNotification();
        }

        startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);

        //if the system kills the service the cast session is gone anyway: do not restart it without a request
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        AppUtils.log("ProxyService onDestroy");
        proxyServer.stop();
        super.onDestroy();
    }

    //binder

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }

    private final IBinder binder = new LocalBinder();

    public class LocalBinder extends Binder {
        public ProxyService getService() {
            return ProxyService.this;
        }
    }

    //notification

    private static final String CHANNEL_ID = "PROXY_SERVER";

    private static final int NOTIFICATION_ID = 11;

    private Notification notification;

    private void initNotificationChannel() {
        NotificationManager notificationManager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                getString(R.string.proxy_notification_channel),
                NotificationManager.IMPORTANCE_LOW
        );
        notificationManager.createNotificationChannel(channel);
    }

    private Notification createNotification() {
        Intent startMainActivityIntent = new Intent(getApplicationContext(), MainActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                getApplicationContext(), 0, startMainActivityIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        return new Notification.Builder(this, CHANNEL_ID)
                .setContentTitle(getString(R.string.app_name))
                .setContentText(getString(R.string.proxy_notification_text, proxyServer.getHttpAddress()))
                .setContentIntent(pendingIntent)
                .setSmallIcon(R.drawable.ic_notification)
                .setOngoing(true)
                .build();
    }

}
