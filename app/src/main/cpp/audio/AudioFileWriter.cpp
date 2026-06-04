#include "AudioFileWriter.h"
#include <android/log.h>
#include <cstring>
#include <cstdio>

#define LOG_TAG "AudioFileWriter"

// WAV Header structures
struct WavHeader {
    char chunkId[4] = {'R', 'I', 'F', 'F'};
    uint32_t chunkSize = 0;
    char format[4] = {'W', 'A', 'V', 'E'};
    
    char subchunk1Id[4] = {'f', 'm', 't', ' '};
    uint32_t subchunk1Size = 16;
    uint16_t audioFormat = 1;
    uint16_t numChannels = 1;
    uint32_t sampleRate = 44100;
    uint32_t byteRate = 0;
    uint16_t blockAlign = 0;
    uint16_t bitsPerSample = 16;

    char subchunk2Id[4] = {'d', 'a', 't', 'a'};
    uint32_t subchunk2Size = 0;
};

AudioFileWriter::AudioFileWriter() : mFreeChunks(NUM_CHUNKS), mWriteChunks(NUM_CHUNKS) {
    mIsRunning.store(true, std::memory_order_release);
    
    // Initialize buffer pool
    mBufferPool.resize(CHUNK_SIZE * NUM_CHUNKS);
    for (int i = 0; i < NUM_CHUNKS; ++i) {
        AudioFileChunk chunk;
        chunk.data = mBufferPool.data() + (i * CHUNK_SIZE);
        chunk.numFrames = 0;
        chunk.numChannels = 0;
        mFreeChunks.push(chunk);
    }

    mWriterThread = std::thread(&AudioFileWriter::writerThreadFunc, this);
}

AudioFileWriter::~AudioFileWriter() {
    mIsRunning.store(false, std::memory_order_release);
    if (mWriterThread.joinable()) {
        mWriterThread.join();
    }
}

bool AudioFileWriter::open(const std::string& path, int sampleRate, int numChannels, bool useFloat, int format) {
    if (mIsRecording.load(std::memory_order_acquire)) {
        return false;
    }
    
    mCurrentPath = path;
    mSampleRate = sampleRate;
    mNumChannels = numChannels;
    mUseFloat = useFloat;
    mFormat = format;
    
    mIsRecording.store(true, std::memory_order_release);
    return true;
}

void AudioFileWriter::close() {
    if (mIsRecording.load(std::memory_order_acquire)) {
        mIsRecording.store(false, std::memory_order_release);
        // Let the writer thread handle closing and flushing
    }
}

void AudioFileWriter::writeAsync(const float* data, int numFrames, int numChannels) {
    if (!mIsRecording.load(std::memory_order_relaxed)) return;

    int totalSamples = numFrames * numChannels;
    int samplesWritten = 0;

    while (samplesWritten < totalSamples) {
        AudioFileChunk chunk;
        if (!mFreeChunks.pop(chunk)) {
            // Drop audio to avoid blocking
            __android_log_print(ANDROID_LOG_WARN, LOG_TAG, "Buffer full! Dropping audio");
            break;
        }

        int toWrite = std::min(CHUNK_SIZE, totalSamples - samplesWritten);
        std::memcpy(chunk.data, data + samplesWritten, toWrite * sizeof(float));
        chunk.numFrames = toWrite / numChannels;
        chunk.numChannels = numChannels;
        
        mWriteChunks.push(chunk);
        samplesWritten += toWrite;
    }
}

void AudioFileWriter::writerThreadFunc() {
    FILE* currentFile = nullptr;
    uint32_t currentDataSize = 0;
    
    while (mIsRunning.load(std::memory_order_acquire)) {
        bool isRec = mIsRecording.load(std::memory_order_acquire);
        
        if (isRec && !currentFile) {
            // Open new file
            currentFile = fopen(mCurrentPath.c_str(), "wb");
            if (currentFile) {
                currentDataSize = 0;
                writeWavHeader(currentFile, 0, mSampleRate, mNumChannels, mUseFloat);
            } else {
                __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "Failed to open file: %s", mCurrentPath.c_str());
                mIsRecording.store(false, std::memory_order_release);
            }
        }
        
        AudioFileChunk chunk;
        if (mWriteChunks.pop(chunk)) {
            if (currentFile) {
                int totalSamples = chunk.numFrames * chunk.numChannels;
                if (mUseFloat) {
                    fwrite(chunk.data, sizeof(float), totalSamples, currentFile);
                    currentDataSize += totalSamples * sizeof(float);
                } else {
                    // Convert to 16-bit PCM
                    std::vector<int16_t> pcm16(totalSamples);
                    for (int i = 0; i < totalSamples; ++i) {
                        float v = chunk.data[i];
                        if (v > 1.0f) v = 1.0f;
                        if (v < -1.0f) v = -1.0f;
                        pcm16[i] = static_cast<int16_t>(v * 32767.0f);
                    }
                    fwrite(pcm16.data(), sizeof(int16_t), totalSamples, currentFile);
                    currentDataSize += totalSamples * sizeof(int16_t);
                }
            }
            mFreeChunks.push(chunk);
        } else {
            // If not recording and queue is empty, close file
            if (!isRec && currentFile) {
                // Rewind and write final header
                fseek(currentFile, 0, SEEK_SET);
                writeWavHeader(currentFile, currentDataSize, mSampleRate, mNumChannels, mUseFloat);
                fclose(currentFile);
                currentFile = nullptr;
                __android_log_print(ANDROID_LOG_INFO, LOG_TAG, "Saved recording: %s", mCurrentPath.c_str());
            }
            
            // Sleep slightly to avoid pegging CPU
            std::this_thread::sleep_for(std::chrono::milliseconds(5));
        }
    }
    
    if (currentFile) {
        fseek(currentFile, 0, SEEK_SET);
        writeWavHeader(currentFile, currentDataSize, mSampleRate, mNumChannels, mUseFloat);
        fclose(currentFile);
    }
}

void AudioFileWriter::writeWavHeader(FILE* file, uint32_t dataSize, int sampleRate, int numChannels, bool useFloat) {
    WavHeader header;
    header.audioFormat = useFloat ? 3 : 1; // 3 = IEEE float, 1 = PCM
    header.numChannels = numChannels;
    header.sampleRate = sampleRate;
    header.bitsPerSample = useFloat ? 32 : 16;
    header.byteRate = sampleRate * numChannels * (header.bitsPerSample / 8);
    header.blockAlign = numChannels * (header.bitsPerSample / 8);
    header.subchunk2Size = dataSize;
    
    // RIFF chunk size
    header.chunkSize = 36 + dataSize;
    
    if (useFloat) {
        // Need to add an extension subchunk for float sometimes, but standard headers usually work.
        // Actually, for format tag 3, subchunk1Size is typically 16 or 18 bytes. We use 16 here.
    }
    
    fwrite(&header, 1, sizeof(WavHeader), file);
}
