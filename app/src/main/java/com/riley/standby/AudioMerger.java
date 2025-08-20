package com.riley.standby;

import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream; // 引入 FileInputStream
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.List;

public final class AudioMerger {

    private static final String TAG = "AudioMerger";

    private AudioMerger() {
    }

    public static void merge(List<File> audioFiles, String outputFilePath) throws IOException {
        if (audioFiles == null || audioFiles.isEmpty()) {
            Log.w(TAG, "没有提供需要合并的音频文件。");
            return;
        }

        MediaMuxer muxer = null;
        try {
            muxer = new MediaMuxer(outputFilePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int audioTrackIndex = -1;
            long presentationTimeOffset = 0;

            for (File segmentFile : audioFiles) {
                if (!segmentFile.exists()) {
                    Log.w(TAG, "文件不存在，跳过: " + segmentFile.getAbsolutePath());
                    continue;
                }

                MediaExtractor extractor = new MediaExtractor();
                try (FileInputStream fis = new FileInputStream(segmentFile)) {
                    extractor.setDataSource(fis.getFD());

                    MediaFormat format = null;
                    int trackCount = extractor.getTrackCount();
                    int currentAudioTrackIdx = -1;

                    for (int i = 0; i < trackCount; i++) {
                        format = extractor.getTrackFormat(i);
                        String mime = format.getString(MediaFormat.KEY_MIME);
                        if (mime != null && mime.startsWith("audio/")) {
                            currentAudioTrackIdx = i;
                            break;
                        }
                    }

                    if (currentAudioTrackIdx == -1) {
                        Log.w(TAG, "文件 " + segmentFile.getName() + " 中没有找到音轨，跳过。");
                        continue;
                    }

                    if (audioTrackIndex == -1) {
                        audioTrackIndex = muxer.addTrack(format);
                        muxer.start();
                    }

                    extractor.selectTrack(currentAudioTrackIdx);

                    int maxChunkSize = format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE) ? format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) : 100 * 1024;
                    ByteBuffer buffer = ByteBuffer.allocate(maxChunkSize);
                    MediaCodec.BufferInfo bufferInfo = new MediaCodec.BufferInfo();

                    while (true) {
                        int chunkSize = extractor.readSampleData(buffer, 0);
                        if (chunkSize < 0) break;

                        bufferInfo.presentationTimeUs = extractor.getSampleTime() + presentationTimeOffset;
                        int sampleFlags = extractor.getSampleFlags();
                        if ((sampleFlags & MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                            bufferInfo.flags = MediaCodec.BUFFER_FLAG_KEY_FRAME;
                        } else {
                            bufferInfo.flags = 0;
                        }
                        bufferInfo.size = chunkSize;
                        bufferInfo.offset = 0;

                        muxer.writeSampleData(audioTrackIndex, buffer, bufferInfo);
                        extractor.advance();
                    }

                    presentationTimeOffset += format.getLong(MediaFormat.KEY_DURATION);

                } catch (IOException e) {
                    Log.e(TAG, "处理文件失败: " + segmentFile.getName(), e);
                } finally {
                    extractor.release();
                }
            }
            Log.d(TAG, "所有片段已成功写入 Muxer。");

        } finally {
            if (muxer != null) {
                try {
                    muxer.stop();
                    muxer.release();
                    Log.d(TAG, "Muxer 已成功关闭。");
                } catch (IllegalStateException e) {
                    Log.e(TAG, "停止或释放 MediaMuxer 失败", e);
                }
            }
        }
    }
}