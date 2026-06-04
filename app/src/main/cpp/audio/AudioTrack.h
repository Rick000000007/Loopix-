#pragma once

#include "DspNode.h"
#include "PluginGraph.h"
#include "MidiFxChain.h"
#include "SynthChain.h"
#include "PluginRack.h"
#include "SmoothedFloatParameter.h"
#include "AudioSend.h"
#include "AudioRegionEngine.h"
#include <vector>
#include <memory>
#include <atomic>
#include <mutex>

enum class TrackType {
    Normal = 0,
    Group = 1,
    Return = 2
};

class AudioTrack : public DspNode {
public:
    explicit AudioTrack(int id);
    
    void prepare(int32_t sampleRate, int32_t bufferSize) override;
    void process(float* left, float* right, int32_t frames, DspContext& context) override;
    void processMidi(const MidiEvent& event) override;
    void processEvent(const AudioEvent& event) override;
    
    void processInput(const float* interleavedData, int32_t count);
    
    // Mix inputs from other tracks (Sends/Routing)
    void addMixInput(const float* left, const float* right, int32_t frames);
    void clearMixInput(int32_t frames);
    
    // Sidechain input mixing
    void addSidechainInput(const float* left, const float* right, int32_t frames);
    void clearSidechainInput(int32_t frames);
    
    // Routing API
    void setOutputTarget(int targetId) { mOutputTargetId = targetId; }
    int getOutputTarget() const { return mOutputTargetId; }
    
    void addSend(int targetTrackId);
    void setSendLevel(int targetTrackId, float level);
    void setSendSidechain(int targetTrackId, bool isSidechain);
    void removeSend(int targetTrackId);
    
    const std::vector<AudioSend>& getSends() const { return mSends; }
    std::vector<AudioSend>* getSendsSnapshot() const { return mSendsSnapshot.load(std::memory_order_acquire); }
    void updateSendsSnapshot();

    void setVolume(float volume) { mVolumeTarget.store(volume, std::memory_order_relaxed); }
    void setPan(float pan) { mPanTarget.store(pan, std::memory_order_relaxed); }
    void setMute(bool mute) { mMute.store(mute, std::memory_order_relaxed); }
    void setSolo(bool solo) { mSolo.store(solo, std::memory_order_relaxed); }
    
    void setTrackType(TrackType type) { mTrackType = type; }
    TrackType getTrackType() const { return mTrackType; }
    
    void addFx(std::shared_ptr<FxNode> fx) { if (mPluginGraph) mPluginGraph->addNode(fx); }
    std::shared_ptr<FxNode> getFx(int index) { 
        if (mPluginGraph) {
            auto nodes = mPluginGraph->getActiveNodes();
            if (nodes && index >= 0 && index < nodes->size()) {
                return (*nodes)[index].fxNode;
            }
        }
        return nullptr;
    }
    
    void addSynth(std::shared_ptr<SynthNode> synth) { mSynthChain.addNode(synth); }
    void addMidiFx(std::shared_ptr<MidiFxNode> midiFx) { mMidiFxChain.addNode(midiFx); }

    std::shared_ptr<PluginGraph> getPluginGraph() const { return mPluginGraph; }
    std::shared_ptr<AudioRegionEngine> getRegionEngine() const { return mRegionEngine; }

    int getId() const { return mId; }

    PluginRack& getRack() { return *mRack; }
    SynthChain& getSynthChain() { return mSynthChain; }
    void reset() override;

    std::atomic<float> mPeakL{0.0f};
    std::atomic<float> mPeakR{0.0f};

    std::atomic<bool> mIsArmed{false};
    std::atomic<bool> mIsMonitoring{false};

    std::shared_ptr<Analyzer> mOutputAnalyzer;

    // Make scratch buffers accessible for MixerBus logic
    float* getPreFaderLeft() { return mScratchLeft.data(); }
    float* getPreFaderRight() { return mScratchRight.data(); }
    float* getPostFaderLeft() { return mPostFaderLeft.data(); }
    float* getPostFaderRight() { return mPostFaderRight.data(); }

private:
    int mId;
    TrackType mTrackType = TrackType::Normal;
    int mOutputTargetId = -1; // -1 means Master
    
    std::vector<AudioSend> mSends;
    std::atomic<std::vector<AudioSend>*> mSendsSnapshot{nullptr};
    std::vector<std::shared_ptr<std::vector<AudioSend>>> mSendsHistory;
    std::mutex mSendsMutex;
    
    std::shared_ptr<AudioRegionEngine> mRegionEngine;
    
    MidiFxChain mMidiFxChain;
    SynthChain mSynthChain;
    std::shared_ptr<PluginGraph> mPluginGraph;
    std::unique_ptr<PluginRack> mRack;
    
    std::vector<MidiEvent> mMidiInputBuffer;
    std::vector<MidiEvent> mProcessedMidiEvents;
    
    std::atomic<float> mVolumeTarget{1.0f};
    SmoothedFloatParameter mVolumeParam;
    
    std::atomic<float> mPanTarget{0.0f};
    SmoothedFloatParameter mPanParam;
    
    std::atomic<bool> mMute{false};
    std::atomic<bool> mSolo{false};
    
    std::vector<float> mScratchLeft;
    std::vector<float> mScratchRight;
    std::vector<float> mPostFaderLeft;
    std::vector<float> mPostFaderRight;
    std::vector<float> mMixInputLeft;
    std::vector<float> mMixInputRight;
    
    std::vector<float> mMixSidechainLeft;
    std::vector<float> mMixSidechainRight;
    
    std::vector<float> mInputLeft;
    std::vector<float> mInputRight;
    int32_t mInputFramesAvailable = 0;
};
