package com.example.meshsos;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

public class MeshService extends Service {

    private static final String CHANNEL_ID = "MeshSOS_Channel";

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // Build the un-swipeable notification
        Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("MeshSOS is Active")
                .setContentText("Emergency radar is scanning the area...")
                .setSmallIcon(android.R.drawable.ic_dialog_alert) // Default Android alert icon
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setOngoing(true) // Makes it impossible to swipe away
                .build();

        // Pin the notification and force the app to stay alive
        startForeground(1, notification);

        // Tell Android to restart this service immediately if it somehow crashes
        return START_STICKY;
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel serviceChannel = new NotificationChannel(
                    CHANNEL_ID,
                    "MeshSOS Background Service",
                    NotificationManager.IMPORTANCE_HIGH
            );
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(serviceChannel);
            }
        }
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null; // We don't need binding for this specific architecture
    }
}