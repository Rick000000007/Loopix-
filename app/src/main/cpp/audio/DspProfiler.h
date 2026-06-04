#pragma once
#include <atomic>

class DspProfiler {
public:
    void startRender();
    void endRender(int frames, int sampleRate);
    
    float getCpuLoad() const;
    int getSpikeCount() const;

private:
    long long getSystemTimeNanos();
    
    long long mRenderStartTime = 0;
    std::atomic<float> mSmoothedLoad{0.0f};
    std::atomic<int> mSpikeCount{0};
};
