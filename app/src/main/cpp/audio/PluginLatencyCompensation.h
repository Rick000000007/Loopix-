#pragma once

#include <vector>
#include <memory>
#include <cstdint>
#include "FxNode.h"

// A simple delay line to delay audio for latency compensation
class PluginLatencyCompensation {
public:
    void prepare(int sampleRate, int maxDelaySamples) {
        mBuffer.resize(maxDelaySamples * 2, 0.0f);
        mWriteIdx = 0;
        mDelayFrames = 0;
    }

    void setLatency(int frames) {
        mDelayFrames = frames;
    }
    
    int getLatency() const { return mDelayFrames; }

    void process(float* left, float* right, int frames) {
        if (mDelayFrames <= 0) return;
        
        int bSize = mBuffer.size() / 2;
        if (bSize == 0) return;

        for (int i = 0; i < frames; ++i) {
            int readIdx = (mWriteIdx - mDelayFrames) % bSize;
            if (readIdx < 0) readIdx += bSize;
            
            // Read delayed
            float dL = mBuffer[readIdx * 2];
            float dR = mBuffer[readIdx * 2 + 1];
            
            // Write input
            mBuffer[mWriteIdx * 2] = left[i];
            mBuffer[mWriteIdx * 2 + 1] = right[i];
            
            // Output delayed
            left[i] = dL;
            right[i] = dR;
            
            mWriteIdx = (mWriteIdx + 1) % bSize;
        }
    }

private:
    std::vector<float> mBuffer;
    int mWriteIdx = 0;
    int mDelayFrames = 0;
};
