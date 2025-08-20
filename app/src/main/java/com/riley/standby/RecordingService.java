package com.riley.standby;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

import androidx.core.app.NotificationCompat;

public class RecordingService extends Service {
    public static boolean isRunning = false;
    private static final String TAG = "RecordingService";
    // 通知渠道的 ID
    public static final String CHANNEL_ID = "RecordingServiceChannel";
    // 前台服务的通知 ID
    public static final int NOTIFICATION_ID = 1;

    private AudioRecorderManager audioRecorderManager;

    public RecordingService() {
    }

    @Override
    public void onCreate() {
        super.onCreate();
        RecordingService.isRunning = true;
        long segmentDuration = 60 * 1000; // 1 min
        long totalDuration = 60 * 60 * 1000; // 1 hour
        audioRecorderManager = new AudioRecorderManager(this, segmentDuration, totalDuration, "record");
    }

    @Override
    public IBinder onBind(Intent intent) {
        // TODO: Return the communication channel to the service.
        throw new UnsupportedOperationException("Not yet implemented");
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        createNotificationChannel();

        Intent notificationIntent = new Intent(this, MainActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(this,
                0, notificationIntent, PendingIntent.FLAG_IMMUTABLE);
        Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("Stand By️ App")
                .setContentText("Recording")
                .setSmallIcon(R.drawable.ic_voice)
                .setContentIntent(pendingIntent)
                .build();
        startForeground(NOTIFICATION_ID, notification);
        audioRecorderManager.startRecording();
        return START_STICKY;
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel serviceChannel = new NotificationChannel(
                    CHANNEL_ID,
                    "Recording Service Channel",
                    NotificationManager.IMPORTANCE_HIGH
            );

            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(serviceChannel);
            }
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        isRunning = false;
        Log.d(TAG, "Service onDestroy");
        audioRecorderManager.stopRecording();
        Log.d(TAG, "停止后台录音任务...");
        stopForeground(true);
    }
}