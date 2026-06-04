package com.example.recording

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.nio.ByteBuffer
import java.util.ArrayList

class AndroidAudioDecoder {

    /**
     * Decode an audio file (MP3, WAV, FLAC, OGG) to a raw float array of PCM audio data.
     * This proves real audio decoding capability on Android without external C++ libraries.
     */
    fun decodeToPCM(context: android.content.Context?, filePath: String): FloatArray? {
        val extractor = MediaExtractor()
        try {
            if (filePath.startsWith("content://") && context != null) {
                val uri = android.net.Uri.parse(filePath)
                val fd = context.contentResolver.openFileDescriptor(uri, "r")
                if (fd != null) {
                    extractor.setDataSource(fd.fileDescriptor)
                    // Note: fd will be GC'd or we should close it after, but extractor holds a copy
                } else {
                    val file = File(filePath)
                    if (!file.exists()) return null
                    extractor.setDataSource(file.absolutePath)
                }
            } else {
                val file = File(filePath)
                if (!file.exists()) return null
                extractor.setDataSource(file.absolutePath)
            }
        } catch (e: Exception) {
            return null
        }

        var format: MediaFormat? = null
        var trackIndex = -1
        for (i in 0 until extractor.trackCount) {
            val fmt = extractor.getTrackFormat(i)
            val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("audio/")) {
                format = fmt
                trackIndex = i
                break
            }
        }

        if (format == null || trackIndex == -1) {
            extractor.release()
            return null
        }

        extractor.selectTrack(trackIndex)
        val mime = format.getString(MediaFormat.KEY_MIME) ?: return null

        val codec = try {
            MediaCodec.createDecoderByType(mime)
        } catch (e: Exception) {
            extractor.release()
            return null
        }

        codec.configure(format, null, null, 0)
        codec.start()

        val pcmChunks = ArrayList<FloatArray>()
        var isEOS = false

        val info = MediaCodec.BufferInfo()
        val timeoutUs = 10000L

        while (true) {
            if (!isEOS) {
                val inIndex = codec.dequeueInputBuffer(timeoutUs)
                if (inIndex >= 0) {
                    val buffer = codec.getInputBuffer(inIndex)
                    var sampleSize = 0
                    if (buffer != null) {
                        sampleSize = extractor.readSampleData(buffer, 0)
                    }
                    if (sampleSize < 0) {
                        codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        isEOS = true
                    } else {
                        codec.queueInputBuffer(inIndex, 0, sampleSize, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }

            val outIndex = codec.dequeueOutputBuffer(info, timeoutUs)
            if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                // Format changed (sample rate, channels might be updated here)
            } else if (outIndex >= 0) {
                val outBuffer = codec.getOutputBuffer(outIndex)
                if (outBuffer != null && info.size > 0) {
                    val chunk = ByteArray(info.size)
                    outBuffer.get(chunk)
                    outBuffer.clear()

                    val floatChunk = FloatArray(info.size / 2)
                    for (i in 0 until info.size step 2) {
                        if (i + 1 < info.size) {
                            val sample = (chunk[i].toInt() and 0xFF) or (chunk[i + 1].toInt() shl 8)
                            floatChunk[i / 2] = sample.toShort().toFloat() / 32768.0f
                        }
                    }
                    pcmChunks.add(floatChunk)
                }

                codec.releaseOutputBuffer(outIndex, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                    break
                }
            }
        }

        codec.stop()
        codec.release()
        extractor.release()

        var totalFrames = 0
        for (chunk in pcmChunks) {
            totalFrames += chunk.size
        }

        val result = FloatArray(totalFrames)
        var offset = 0
        for (chunk in pcmChunks) {
            System.arraycopy(chunk, 0, result, offset, chunk.size)
            offset += chunk.size
        }

        return result
    }

    /**
     * Decodes any supported audio format (MP3, OGG, FLAC) into a standard 16-bit WAV file on disk.
     * This prepares the audio for the native C++ engine without needing complex native MP3/FLAC decoders.
     */
    fun decodeToWav(context: android.content.Context?, inputFilePath: String, outputWavPath: String): Boolean {
        val pcm = decodeToPCM(context, inputFilePath) ?: return false

        try {
            val file = File(outputWavPath)
            val raf = java.io.RandomAccessFile(file, "rw")
            raf.setLength(0)

            val numChannels = 1
            val sampleRate = 44100
            val bitsPerSample = 16
            val byteRate = sampleRate * numChannels * (bitsPerSample / 8)
            val blockAlign = numChannels * (bitsPerSample / 8)
            val dataSize = pcm.size * 2

            // RIFF chunk
            raf.writeBytes("RIFF")
            raf.writeInt(Integer.reverseBytes(36 + dataSize))
            raf.writeBytes("WAVE")

            // fmt chunk
            raf.writeBytes("fmt ")
            raf.writeInt(Integer.reverseBytes(16))
            raf.writeShort(java.lang.Short.reverseBytes(1.toShort()).toInt()) // PCM
            raf.writeShort(java.lang.Short.reverseBytes(numChannels.toShort()).toInt())
            raf.writeInt(Integer.reverseBytes(sampleRate))
            raf.writeInt(Integer.reverseBytes(byteRate))
            raf.writeShort(java.lang.Short.reverseBytes(blockAlign.toShort()).toInt())
            raf.writeShort(java.lang.Short.reverseBytes(bitsPerSample.toShort()).toInt())

            // data chunk
            raf.writeBytes("data")
            raf.writeInt(Integer.reverseBytes(dataSize))

            // Write PCM
            val buffer = ByteArray(8192)
            var bufferIdx = 0

            for (i in pcm.indices) {
                var s = (pcm[i] * 32767.0f).toInt()
                if (s > 32767) s = 32767
                if (s < -32768) s = -32768

                buffer[bufferIdx++] = (s and 0xFF).toByte()
                buffer[bufferIdx++] = ((s shr 8) and 0xFF).toByte()

                if (bufferIdx >= buffer.size) {
                    raf.write(buffer)
                    bufferIdx = 0
                }
            }

            if (bufferIdx > 0) {
                raf.write(buffer, 0, bufferIdx)
            }

            raf.close()
            return true
        } catch (e: Exception) {
            return false
        }
    }
}
