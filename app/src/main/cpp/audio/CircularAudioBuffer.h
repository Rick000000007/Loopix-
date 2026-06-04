#pragma once

#include <vector>
#include <atomic>
#include <algorithm>

class CircularAudioBuffer {
public:
    CircularAudioBuffer(int capacity) : mCapacity(capacity), mBuffer(capacity, 0.0f) {
    }

    int write(const float* data, int numFrames) {
        int wId = mWriteIndex.load(std::memory_order_relaxed);
        int rId = mReadIndex.load(std::memory_order_acquire); // Need acquire here later?
        int available = mCapacity - (wId - rId);
        if (available <= 0) return 0; // Overflow

        int toWrite = std::min(numFrames, available);
        int writePos = wId % mCapacity;
        int spaceEnd = mCapacity - writePos;

        if (toWrite <= spaceEnd) {
            std::copy(data, data + toWrite, mBuffer.begin() + writePos);
        } else {
            std::copy(data, data + spaceEnd, mBuffer.begin() + writePos);
            std::copy(data + spaceEnd, data + toWrite, mBuffer.begin());
        }

        mWriteIndex.fetch_add(toWrite, std::memory_order_release);
        return toWrite;
    }

    int read(float* data, int numFrames) {
        int rId = mReadIndex.load(std::memory_order_relaxed);
        int wId = mWriteIndex.load(std::memory_order_acquire);
        int available = wId - rId;
        if (available <= 0) return 0;

        int toRead = std::min(numFrames, available);
        int readPos = rId % mCapacity;
        int spaceEnd = mCapacity - readPos;

        if (toRead <= spaceEnd) {
            std::copy(mBuffer.begin() + readPos, mBuffer.begin() + readPos + toRead, data);
        } else {
            std::copy(mBuffer.begin() + readPos, mBuffer.end(), data);
            std::copy(mBuffer.begin(), mBuffer.begin() + (toRead - spaceEnd), data + spaceEnd);
        }

        mReadIndex.fetch_add(toRead, std::memory_order_release);
        return toRead;
    }

    void clear() {
        mReadIndex.store(0, std::memory_order_release);
        mWriteIndex.store(0, std::memory_order_release);
    }

    int availableRead() const {
        return mWriteIndex.load(std::memory_order_acquire) - mReadIndex.load(std::memory_order_relaxed);
    }

private:
    int mCapacity;
    std::vector<float> mBuffer;
    std::atomic<int> mReadIndex{0};
    std::atomic<int> mWriteIndex{0};
};
