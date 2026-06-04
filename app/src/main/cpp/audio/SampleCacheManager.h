#pragma once
#include <string>
#include <unordered_map>
#include <memory>
#include <mutex>
#include "AudioBuffer.h"
#include "AudioFileLoader.h"
#include <iostream>

class SampleCacheManager {
public:
    static SampleCacheManager& getInstance() {
        static SampleCacheManager instance;
        return instance;
    }

    std::shared_ptr<AudioBuffer> getSample(const std::string& path, int fd = -1) {
        std::lock_guard<std::mutex> lock(mMutex);
        auto it = mCache.find(path);
        if (it != mCache.end()) {
            if (fd >= 0) close(fd);
            return it->second;
        }

        // Decode and cache
        auto buffer = AudioFileLoader::loadWav(path, fd);
        if (buffer) {
            mCache[path] = buffer;
        }
        return buffer;
    }

    void clearCache() {
        std::lock_guard<std::mutex> lock(mMutex);
        mCache.clear();
    }

private:
    SampleCacheManager() = default;
    std::mutex mMutex;
    std::unordered_map<std::string, std::shared_ptr<AudioBuffer>> mCache;
};
