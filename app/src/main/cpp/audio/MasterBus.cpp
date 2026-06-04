#include "MasterBus.h"

void MasterBus::prepare(int32_t sampleRate, int32_t bufferSize) {
    if (mChain) {
        mChain->prepare(sampleRate);
    }
    mSynthChain.prepare(sampleRate, bufferSize);
    mMidiFxChain.prepare(sampleRate, bufferSize);
    mPluginGraph.prepare(sampleRate, bufferSize);
}

void MasterBus::process(float* __restrict left, float* __restrict right, int32_t frames, DspContext& context) {
    // Process Modullar Master FX Chain
    mPluginGraph.process(left, right, frames, context);
    
    // Process existing mastering chain for analysis mostly
    for (int i = 0; i < frames; ++i) {
        if (mChain) {
            mChain->process(left[i], right[i]);
        }
    }

    float volTarget = mVolumeTarget.load(std::memory_order_relaxed);
    bool isMuted = mMute.load(std::memory_order_relaxed);
    bool isMono = mMono.load(std::memory_order_relaxed);

    float currentPeakL = mPeakLeft.load(std::memory_order_relaxed);
    float currentPeakR = mPeakRight.load(std::memory_order_relaxed);
    bool clipped = false;

    // Apply master volume, mute, mono, and metering
    for (int i = 0; i < frames; ++i) {
        mVolumeCurrent += (volTarget - mVolumeCurrent) * 0.005f;
        
        float l = left[i];
        float r = right[i];
        
        if (isMono) {
            float m = (l + r) * 0.5f;
            l = m;
            r = m;
        }

        l *= mVolumeCurrent;
        r *= mVolumeCurrent;

        if (isMuted) {
            l = 0.0f;
            r = 0.0f;
        }

        left[i] = l;
        right[i] = r;

        float absL = std::abs(l);
        float absR = std::abs(r);
        
        if (absL > currentPeakL) currentPeakL = absL;
        if (absR > currentPeakR) currentPeakR = absR;
        if (absL >= 1.0f || absR >= 1.0f) clipped = true;
    }

    mPeakLeft.store(currentPeakL, std::memory_order_relaxed);
    mPeakRight.store(currentPeakR, std::memory_order_relaxed);
    if (clipped) mClip.store(true, std::memory_order_relaxed);
}
