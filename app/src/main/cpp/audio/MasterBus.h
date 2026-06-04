#pragma once

#include "DspNode.h"
#include <atomic>
#include <memory>
#include "MasteringChain.h"
#include "PluginRack.h"
#include "SynthChain.h"
#include "MidiFxChain.h"
#include "PluginGraph.h"

class MasterBus : public DspNode {
public:
    MasterBus() : mRack(std::make_unique<PluginRack>(mMidiFxChain, mSynthChain, mPluginGraph)) {}

    void prepare(int32_t sampleRate, int32_t bufferSize) override;
    void process(float* __restrict left, float* __restrict right, int32_t frames, DspContext& context) override;

    void setVolume(float volume) { mVolumeTarget.store(volume, std::memory_order_relaxed); }
    void setMute(bool mute) { mMute.store(mute, std::memory_order_relaxed); }
    void setMono(bool mono) { mMono.store(mono, std::memory_order_relaxed); }
    float getPeakLeft() { return mPeakLeft.exchange(0.0f, std::memory_order_relaxed); }
    float getPeakRight() { return mPeakRight.exchange(0.0f, std::memory_order_relaxed); }
    bool getAndClearClip() { return mClip.exchange(false, std::memory_order_relaxed); }

    std::shared_ptr<MasteringChain> getMasteringChain() { return mChain; }
    PluginRack& getRack() { return *mRack; }

private:
    std::atomic<float> mVolumeTarget{1.0f};
    float mVolumeCurrent = 1.0f;
    std::atomic<bool> mMute{false};
    std::atomic<bool> mMono{false};
    std::atomic<float> mPeakLeft{0.0f};
    std::atomic<float> mPeakRight{0.0f};
    std::atomic<bool> mClip{false};
    std::shared_ptr<MasteringChain> mChain = std::make_shared<MasteringChain>();
    
    SynthChain mSynthChain;
    MidiFxChain mMidiFxChain;
    PluginGraph mPluginGraph;
    std::unique_ptr<PluginRack> mRack;
};
