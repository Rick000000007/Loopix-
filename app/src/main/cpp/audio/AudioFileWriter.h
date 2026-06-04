#pragma once

#include <string>
#include <vector>
#include <thread>
#include <atomic>
#include <mutex>
#include <condition_variable>
#include "LockFreeQueue.h"

// Define a chunk structure for writing
struct AudioFileChunk {
    float* data;
    int numFrames;
    int numChannels;
};

class AudioFileWriter {
public:
    AudioFileWriter();
    ~AudioFileWriter();

    bool open(const std::string& path, int sampleRate, int numChannels, bool useFloat = true, int format = 0);
    void close();

    // To be called from Audio Thread
    void writeAsync(const float* data, int numFrames, int numChannels);

    bool isRecording() const { return mIsRecording.load(std::memory_order_relaxed); }

private:
    void writerThreadFunc();
    void writeWavHeader(FILE* file, uint32_t dataSize, int sampleRate, int numChannels, bool useFloat);

    std::atomic<bool> mIsRunning{false};
    std::atomic<bool> mIsRecording{false};
    std::thread mWriterThread;

    std::string mCurrentPath;
    int mSampleRate;
    int mNumChannels;
    bool mUseFloat;
    int mFormat = 0;

    // Buffer management
    static constexpr int CHUNK_SIZE = 4096;
    static constexpr int NUM_CHUNKS = 16;
    
    std::vector<float> mBufferPool;
    LockFreeQueue<AudioFileChunk> mFreeChunks;
    LockFreeQueue<AudioFileChunk> mWriteChunks;
};
