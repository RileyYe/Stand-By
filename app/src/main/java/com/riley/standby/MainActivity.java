package com.riley.standby;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import android.content.Intent;
import android.widget.Switch;
import android.widget.Toast;

class ServiceStateReceiver extends BroadcastReceiver {

    interface Callback {
        void updateSwitchState();
    }

    private final Callback callback;

    ServiceStateReceiver(Callback callback) {
        super();
        this.callback = callback;
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        // 收到服务停止的广播后，更新 UI
        if (intent.getAction() != null && intent.getAction().equals("com.riley.standby.SERVICE_STOPPED")) {
            callback.updateSwitchState();
            Toast.makeText(context, "服务已被系统停止", Toast.LENGTH_SHORT).show();
        }
    }

}

public class MainActivity extends AppCompatActivity {
    private static final int PERMISSION_REQUEST_CODE = 100;
    @SuppressLint("UseSwitchCompatOrMaterialCode")
    private Switch isRecording;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        isRecording = findViewById(R.id.is_recording);

        isRecording.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isChecked) {
                if (checkPermissions()) {
                    startRecordingService();
                } else {
                    requestPermissions();
                    buttonView.setChecked(false);
                }
            } else {
                stopRecordingService();
            }
        });
        ServiceStateReceiver serviceStateReceiver = new ServiceStateReceiver(this::updateSwitchState);
        IntentFilter filter = new IntentFilter("com.example.servicetest.SERVICE_STOPPED");
        ContextCompat.registerReceiver(this, serviceStateReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED);
    }

    private void updateSwitchState() {
        isRecording.setOnCheckedChangeListener(null);
        isRecording.setChecked(RecordingService.isRunning);
        if (RecordingService.isRunning) {
            isRecording.setTextColor(Color.GREEN);
        } else {
            // 根据需要设置关闭时的颜色
            isRecording.setTextColor(Color.BLACK);
        }
        // 重新设置监听器
        isRecording.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isChecked) {
                if (checkPermissions()) {
                    buttonView.setTextColor(Color.GREEN);
                    startRecordingService();
                } else {
                    requestPermissions();
                    buttonView.setChecked(false);
                }
            } else {
                stopRecordingService();
            }
        });
    }

    private void startRecordingService() {
        Intent serviceIntent = new Intent(this, RecordingService.class);
        ContextCompat.startForegroundService(this, serviceIntent);
        Toast.makeText(this, "服务已启动", Toast.LENGTH_SHORT).show();
    }

    private void stopRecordingService() {
        Intent serviceIntent = new Intent(this, RecordingService.class);
        stopService(serviceIntent);
        Toast.makeText(this, "服务已停止", Toast.LENGTH_SHORT).show();
    }

    private boolean checkPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {

            // Android 13+ 需要通知和录音权限
            return ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                    && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                    && ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
        } else {
            // 低于 Android 13 只需要录音权限
            return ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
        }
    }

    private void requestPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.RECORD_AUDIO},
                    PERMISSION_REQUEST_CODE);
        } else {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.RECORD_AUDIO},
                    PERMISSION_REQUEST_CODE);
        }
    }
}