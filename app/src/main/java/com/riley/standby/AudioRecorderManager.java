package com.riley.standby;

import android.content.Context;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedList;
import java.util.Locale;

public class AudioRecorderManager {

    private static final String TAG = "AudioRecorderManager";

    private final Context context;
    private MediaRecorder mediaRecorder;
    private File currentOutputFile;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable segmentRunnable;

    private final LinkedList<File> audioSegments = new LinkedList<>();
    private final int maxSegments;
    private final long segmentDurationMs;

    private final String outputPrefix;

    public AudioRecorderManager(Context context, long segmentDurationMs, long totalDurationMs, String outputPrefix) {
        this.context = context.getApplicationContext();
        this.segmentDurationMs = segmentDurationMs;
        this.maxSegments = (int) Math.ceil((double) totalDurationMs / segmentDurationMs);
        this.outputPrefix = outputPrefix;
        Log.d(TAG, "初始化录音管理器: 每个片段 " + segmentDurationMs + "ms, 最多保留 " + maxSegments + " 个片段。");
    }

    public void startRecording() {
        if (segmentRunnable != null) {
            Log.w(TAG, "录音任务已在运行中。");
            return;
        }

        segmentRunnable = new Runnable() {
            @Override
            public void run() {
                stopAndReleaseMediaRecorder();

                if (audioSegments.size() >= maxSegments) {
                    File oldestFile = audioSegments.poll();
                    if (oldestFile != null && oldestFile.exists()) {
                        if (oldestFile.delete()) {
                            Log.d(TAG, "已删除旧的音频片段: " + oldestFile.getName());
                        } else {
                            Log.e(TAG, "删除文件失败: " + oldestFile.getName());
                        }
                    }
                }

                if (prepareAndStartNewMediaRecorder()) {
                    audioSegments.add(currentOutputFile);
                    Log.d(TAG, "开始录制新的音频片段: " + currentOutputFile.getName());
                } else {
                    Log.e(TAG, "无法开始新的录制！");
                    return;
                }

                handler.postDelayed(this, segmentDurationMs);
            }
        };

        handler.post(segmentRunnable);
    }

    public void stopRecording() {
        if (segmentRunnable == null) {
            return;
        }
        handler.removeCallbacks(segmentRunnable);
        segmentRunnable = null;
        stopAndReleaseMediaRecorder();

        Log.d(TAG, "录音已停止，开始调用 AudioMerger 进行合并...");
        startMergingProcess();
    }

    /**
     * 在后台线程中启动音频合并流程。
     */
    private void startMergingProcess() {
        new Thread(() -> {
            if (audioSegments.isEmpty()) {
                Log.w(TAG, "没有录音片段可合并。");
                return;
            }

            File finalOutputFile = getFinalOutputFile();
            if (finalOutputFile == null) {
                Log.e(TAG, "无法创建最终输出文件，合并失败。");
                clearAllSegments();
                return;
            }

            try {
                // 直接调用工具类的静态方法进行合并
                AudioMerger.merge(audioSegments, finalOutputFile.getAbsolutePath());

                // 合并成功
                handler.post(() -> {
                    Log.d(TAG, "所有片段已成功合并到: " + finalOutputFile.getAbsolutePath());
                });

            } catch (IOException e) {
                // 合并失败
                handler.post(() -> {
                    Log.e(TAG, "使用 AudioMerger 合并音频文件失败", e);
                    if (!finalOutputFile.exists()) {
                        return;
                    }
                    if (!finalOutputFile.delete()) {
                        Log.w(TAG, "Failed to delete " + finalOutputFile.getAbsolutePath());
                    }
                });
            } finally {
                clearAllSegments();
            }
        }).start();
    }

    private File getFinalOutputFile() {
        File storageDir = context.getExternalFilesDir(null);
        if (storageDir == null) {
            Log.e(TAG, "无法访问外部文件目录。");
            return null;
        }

        File recordingsDir = new File(storageDir, "Recordings");
        if (!recordingsDir.exists()) {
            if (!recordingsDir.mkdirs()) {
                Log.e(TAG, "无法创建最终录音目录。");
                return null;
            }
        }

        SimpleDateFormat sdf = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault());
        String timestamp = sdf.format(new Date());
        String fileName = this.outputPrefix + timestamp + ".m4a";
        return new File(recordingsDir, fileName);
    }

    private void clearAllSegments() {
        for (File file : audioSegments) {
            if (file != null && file.exists()) {
                boolean _ignored = file.delete();
            }
        }
        audioSegments.clear();
        Log.d(TAG, "所有临时录音片段已被清理。");
    }

    private boolean prepareAndStartNewMediaRecorder() {
        mediaRecorder = new MediaRecorder();
        try {
            mediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            mediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            mediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            mediaRecorder.setAudioEncodingBitRate(128000);
            mediaRecorder.setAudioSamplingRate(44100);

            currentOutputFile = createNewAudioFile();
            if (currentOutputFile == null) return false;

            mediaRecorder.setOutputFile(currentOutputFile.getAbsolutePath());
            mediaRecorder.prepare();
            mediaRecorder.start();
            return true;
        } catch (IOException | IllegalStateException e) {
            Log.e(TAG, "准备或开始 MediaRecorder 失败", e);
            stopAndReleaseMediaRecorder();
            if (currentOutputFile != null && currentOutputFile.exists()) {
                currentOutputFile.delete();
            }
            return false;
        }
    }

    private void stopAndReleaseMediaRecorder() {
        if (mediaRecorder != null) {
            try {
                mediaRecorder.stop();
            } catch (RuntimeException e) {
                Log.w(TAG, "MediaRecorder.stop() 异常: " + e.getMessage());
                if (currentOutputFile != null && currentOutputFile.exists()) {
                    if (currentOutputFile.delete()) {
                        audioSegments.remove(currentOutputFile);
                    }
                }
            } finally {
                mediaRecorder.release();
                mediaRecorder = null;
            }
        }
    }

    private File createNewAudioFile() {
        File storageDir = context.getCacheDir();
        if (storageDir == null) {
            Log.e(TAG, "无法获取缓存目录");
            return null;
        }
        File audioDir = new File(storageDir, "AudioSegments");
        if (!audioDir.exists()) {
            if (!audioDir.mkdirs()) {
                Log.e(TAG, "无法创建音频片段目录");
                return null;
            }
        }
        SimpleDateFormat sdf = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault());
        String timestamp = sdf.format(new Date());
        String fileName = "REC_SEGMENT_" + timestamp + ".m4a";
        return new File(audioDir, fileName);
    }
}