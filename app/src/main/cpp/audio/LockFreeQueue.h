#pragma once
#include <atomic>
#include <vector>

template<typename T>
class LockFreeQueue {
public:
    explicit LockFreeQueue(size_t capacity) : mCapacity(capacity), mBuffer(capacity) {
        mHead.store(0, std::memory_order_relaxed);
        mTail.store(0, std::memory_order_relaxed);
    }

    bool push(const T& item) {
        auto currentTail = mTail.load(std::memory_order_relaxed);
        auto nextTail = increment(currentTail);
        if (nextTail != mHead.load(std::memory_order_acquire)) {
            mBuffer[currentTail] = item;
            mTail.store(nextTail, std::memory_order_release);
            return true;
        }
        return false; // Full
    }

    bool pop(T& item) {
        auto currentHead = mHead.load(std::memory_order_relaxed);
        if (currentHead == mTail.load(std::memory_order_acquire)) {
            return false; // Empty
        }
        item = mBuffer[currentHead];
        mHead.store(increment(currentHead), std::memory_order_release);
        return true;
    }

private:
    size_t increment(size_t index) const {
        return (index + 1) % mCapacity;
    }

    size_t mCapacity;
    std::vector<T> mBuffer;
    std::atomic<size_t> mHead;
    std::atomic<size_t> mTail;
};
