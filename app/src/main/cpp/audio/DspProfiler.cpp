#include "DspProfiler.h"
#include <time.h>

long long DspProfiler::getSystemTimeNanos() {
    struct timespec now;
    clock_gettime(CLOCK_MONOTONIC, &now);
    return (long long)now.tv_sec * 1000000000LL + now.tv_nsec;
}

void DspProfiler::startRender() {
    mRenderStartTime = getSystemTimeNanos();
}

void DspProfiler::endRender(int frames, int sampleRate) {
    long long renderTime = getSystemTimeNanos() - mRenderStartTime;
    double maxTimeForFrames = (double)frames / sampleRate * 1e9;
    
    // CPU load is the ratio of render time to the time those frames represent
    float load = (float)(renderTime / maxTimeForFrames);
    float currentLoad = mSmoothedLoad.load(std::memory_order_relaxed);
    mSmoothedLoad.store(currentLoad * 0.9f + load * 0.1f, std::memory_order_relaxed);

    if (load > 0.95f) {
        mSpikeCount.fetch_add(1, std::memory_order_relaxed);
    }
}

float DspProfiler::getCpuLoad() const {
    return mSmoothedLoad.load(std::memory_order_relaxed);
}

int DspProfiler::getSpikeCount() const {
    return mSpikeCount.load(std::memory_order_relaxed);
}
