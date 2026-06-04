package com.example.project

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer

object OggEncoder {
    fun encodeWavToOgg(wavFile: File, oggFile: File): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        try {
            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_OPUS, 44100, 2)
            format.setInteger(MediaFormat.KEY_BIT_RATE, 128000)
            
            val muxer = MediaMuxer(oggFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG)
            val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_OPUS)
            
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            
            var trackIndex = -1
            var muxerStarted = false
            
            val wavInputStream = FileInputStream(wavFile)
            wavInputStream.skip(44) // Skip WAV header
            
            val bufferInfo = MediaCodec.BufferInfo()
            var isEOS = false
            var ptsUs = 0L
            
            while (true) {
                if (!isEOS) {
                    val inputBufferIndex = codec.dequeueInputBuffer(10000)
                    if (inputBufferIndex >= 0) {
                        val inputBuffer = codec.getInputBuffer(inputBufferIndex)
                        val chunk = ByteArray(4096)
                        val bytesRead = wavInputStream.read(chunk)
                        
                        if (bytesRead < 0) {
                            codec.queueInputBuffer(inputBufferIndex, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            isEOS = true
                        } else {
                            inputBuffer?.clear()
                            inputBuffer?.put(chunk, 0, bytesRead)
                            codec.queueInputBuffer(inputBufferIndex, 0, bytesRead, ptsUs, 0)
                            // Advance pts (bytesRead / (channels * bytesPerSample))
                            val frames = bytesRead / (2 * 2)
                            ptsUs += (frames * 1000000L) / 44100L
                        }
                    }
                }
                
                val outputBufferIndex = codec.dequeueOutputBuffer(bufferInfo, 10000)
                if (outputBufferIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if (muxerStarted) throw IllegalStateException("Format changed twice")
                    trackIndex = muxer.addTrack(codec.outputFormat)
                    muxer.start()
                    muxerStarted = true
                } else if (outputBufferIndex >= 0) {
                    val outputBuffer = codec.getOutputBuffer(outputBufferIndex)
                    if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) {
                        bufferInfo.size = 0
                    }
                    if (bufferInfo.size != 0 && muxerStarted) {
                        outputBuffer?.position(bufferInfo.offset)
                        outputBuffer?.limit(bufferInfo.offset + bufferInfo.size)
                        muxer.writeSampleData(trackIndex, outputBuffer!!, bufferInfo)
                    }
                    codec.releaseOutputBuffer(outputBufferIndex, false)
                    if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        break
                    }
                } else if (outputBufferIndex == MediaCodec.INFO_TRY_AGAIN_LATER) {
                    if (isEOS) break // fallback exit condition
                }
            }
            
            codec.stop()
            codec.release()
            if (muxerStarted) {
                muxer.stop()
            }
            muxer.release()
            wavInputStream.close()
            return true
        } catch(e: Exception) {
            e.printStackTrace()
            return false
        }
    }
}
