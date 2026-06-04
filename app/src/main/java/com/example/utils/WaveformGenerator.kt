package com.example.utils

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.util.Log
import java.nio.ByteOrder

data class WaveformData(val points: FloatArray, val durationUs: Long)

object WaveformGenerator {
    fun generateWaveform(context: Context?, filePath: String, numPoints: Int): WaveformData? {
        val extractor = MediaExtractor()
        try {
            if (filePath.startsWith("content://") && context != null) {
                val uri = Uri.parse(filePath)
                val fd = context.contentResolver.openFileDescriptor(uri, "r")
                if (fd != null) {
                    extractor.setDataSource(fd.fileDescriptor)
                    // Note: We intentionally don't close the FD here immediately as extractor is using it
                } else {
                    extractor.setDataSource(filePath)
                }
            } else {
                extractor.setDataSource(filePath)
            }
            var audioTrackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    format = f
                    break
                }
            }
            if (audioTrackIndex == -1 || format == null) {
                extractor.release()
                return null
            }
            
            extractor.selectTrack(audioTrackIndex)
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L
            val sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) format.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 44100
            val expectedSamples = (durationUs * sampleRate) / 1000000L
            var chunkSize = if (expectedSamples > 0) (expectedSamples / numPoints).toInt() else 4096
            if (chunkSize < 10) chunkSize = 10
            
            val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
            val codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()
            
            val info = MediaCodec.BufferInfo()
            var isEOS = false
            
            val chunkPeaks = mutableListOf<Float>()
            var currentChunkMax = 0f
            var samplesInCurrentChunk = 0
            
            val TIMEOUT_US = 5000L
            // Use extremely fast decoding (downsample if decoding multi-minute files taking too long?)
            // Usually MediaCodec goes through an entire file in < 1 second.
            while (!isEOS) {
                val inIndex = codec.dequeueInputBuffer(TIMEOUT_US)
                if (inIndex >= 0) {
                    val buffer = codec.getInputBuffer(inIndex)
                    if (buffer != null) {
                        val sampleSize = extractor.readSampleData(buffer, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        } else {
                            codec.queueInputBuffer(inIndex, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                
                var outIndex = codec.dequeueOutputBuffer(info, TIMEOUT_US)
                while (outIndex >= 0) {
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        isEOS = true
                    }
                    
                    val outBuffer = codec.getOutputBuffer(outIndex)
                    if (outBuffer != null && info.size > 0) {
                        outBuffer.position(info.offset)
                        outBuffer.limit(info.offset + info.size)
                        outBuffer.order(ByteOrder.nativeOrder())
                        
                        // MediaCodec mostly outputs 16-bit PCM default.
                        val shortBuffer = outBuffer.asShortBuffer()
                        while (shortBuffer.hasRemaining()) {
                            val sample = shortBuffer.get()
                            val floatSample = Math.abs(sample.toFloat() / 32768f)
                            if (floatSample > currentChunkMax) currentChunkMax = floatSample
                            samplesInCurrentChunk++
                            
                            if (samplesInCurrentChunk >= chunkSize) {
                                chunkPeaks.add(currentChunkMax)
                                currentChunkMax = 0f
                                samplesInCurrentChunk = 0
                            }
                        }
                    }
                    codec.releaseOutputBuffer(outIndex, false)
                    outIndex = codec.dequeueOutputBuffer(info, 0)
                }
            }
            
            if (samplesInCurrentChunk > 0) {
                chunkPeaks.add(currentChunkMax)
            }
            
            codec.stop()
            codec.release()
            extractor.release()
            
            if (chunkPeaks.isEmpty()) {
                return WaveformData(FloatArray(numPoints) { 0f }, durationUs)
            }
            
            val waveform = FloatArray(numPoints)
            if (chunkPeaks.size <= numPoints) {
                for (i in 0 until numPoints) {
                    val idx = (i * chunkPeaks.size) / numPoints
                    waveform[i] = chunkPeaks[idx]
                }
            } else {
                val blocksPerPoint = chunkPeaks.size.toDouble() / numPoints
                for (i in 0 until numPoints) {
                    val startIdx = (i * blocksPerPoint).toInt()
                    val endIdx = ((i + 1) * blocksPerPoint).toInt().coerceAtMost(chunkPeaks.size)
                    var maxPeak = 0f
                    for (j in startIdx until endIdx) {
                        if (chunkPeaks[j] > maxPeak) maxPeak = chunkPeaks[j]
                    }
                    waveform[i] = maxPeak
                }
            }
            return WaveformData(waveform, durationUs)
            
        } catch (e: Exception) {
            e.printStackTrace()
            try { extractor.release() } catch (ex: Exception) {}
            return null
        }
    }
}
