#pragma once

#include <vector>
#include <mutex>

class AudioBufferPool {
public:
    static AudioBufferPool& getInstance() {
        static AudioBufferPool instance;
        return instance;
    }

    std::vector<float> getBuffer(size_t size) {
        std::lock_guard<std::mutex> lock(mMutex);
        for (auto it = mPool.begin(); it != mPool.end(); ++it) {
            if (it->size() >= size) {
                std::vector<float> buf = std::move(*it);
                mPool.erase(it);
                return buf; // It's capacity that matters mostly, but moving keeps it. Actually, better return by pointer or unique_ptr
            }
        }
        return std::vector<float>(size, 0.0f);
    }
    
    void returnBuffer(std::vector<float>&& buf) {
        std::lock_guard<std::mutex> lock(mMutex);
        mPool.push_back(std::move(buf));
    }

private:
    std::vector<std::vector<float>> mPool;
    std::mutex mMutex;
};
