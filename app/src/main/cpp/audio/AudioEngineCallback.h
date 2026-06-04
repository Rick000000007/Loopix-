#pragma once

#include <oboe/Oboe.h>
#include <atomic>
#include <memory>
#include <vector>
#include "DspGraph.h"
#include "RealtimeEventQueue.h"
#include "TransportEngine.h"
#include "Metronome.h"
#include "PlaybackScheduler.h"
#include "AutomationEngine.h"
#include "ModulationEngine.h"
#include "DspProfiler.h"
#include "AudioBuffer.h"

class NativeAudioEngine;

class AudioEngineCallback : public oboe::AudioStreamCallback {
public:
    AudioEngineCallback();
    ~AudioEngineCallback() = default;

    oboe::DataCallbackResult onAudioReady(oboe::AudioStream *oboeStream, void *audioData, int32_t numFrames) override;
    bool onError(oboe::AudioStream *oboeStream, oboe::Result error) override;

    void prepare(int32_t sampleRate, int32_t bufferSize);
    void setEngine(NativeAudioEngine* engine) { mEngine = engine; }
    void processOfflineBlock(float* outL, float* outR, int32_t numFrames);

    void postEvent(const AudioEvent& event) { mEventQueue.pushEvent(event); }
    void processGarbage() {
        GarbageItem item;
        while (mGarbageQueue.pop(item)) {
            switch (item.type) {
                case GarbageType::FxNodePtr:
                    delete static_cast<std::shared_ptr<FxNode>*>(item.ptr);
                    break;
                case GarbageType::PluginInstancePtr:
                    delete static_cast<std::shared_ptr<PluginInstance>*>(item.ptr);
                    break;
                case GarbageType::MidiClipPtr:
                    delete static_cast<std::shared_ptr<MidiClip>*>(item.ptr);
                    break;
                case GarbageType::AudioBufferPtr:
                    delete static_cast<std::shared_ptr<AudioBuffer>*>(item.ptr);
                    break;
                case GarbageType::AudioRegionPtr:
                    delete static_cast<std::shared_ptr<AudioRegion>*>(item.ptr);
                    break;
                case GarbageType::AudioTrackPtr:
                    delete static_cast<AudioTrack*>(item.ptr);
                    break;
                case GarbageType::SampleLoadDataPtr:
                    delete static_cast<SampleLoadData*>(item.ptr);
                    break;
                default:
                    break;
            }
        }
    }
    
    TransportEngine& getTransport() { return mTransport; }
    Metronome& getMetronome() { return mMetronome; }
    PlaybackScheduler& getScheduler() { return mScheduler; }
    GarbageQueue& getGarbageQueue() { return mGarbageQueue; }

    float getCpuLoad() const { return mProfiler.getCpuLoad(); }
    int getSpikeCount() const { return mProfiler.getSpikeCount(); }

    int32_t getSampleRate() const { return mContext.sampleRate; }
    int32_t getBufferSize() const { return mContext.bufferSize; }

    std::atomic<float> mMasterPeakL{0.0f};
    std::atomic<float> mMasterPeakR{0.0f};
    
    std::unique_ptr<DspGraph>& getGraph() { return mGraph; }

private:
    void processEvents();

    NativeAudioEngine* mEngine = nullptr;
    DspContext mContext;
    std::unique_ptr<DspGraph> mGraph;
    RealtimeEventQueue mEventQueue;
    GarbageQueue mGarbageQueue;
    
    TransportEngine mTransport;
    Metronome mMetronome;
    PlaybackScheduler mScheduler;
    AutomationEngine mAutomationEngine;
    ModulationEngine mModulationEngine;

    // Pre-allocated split buffers
    std::vector<float> mLeftBuffer;
    std::vector<float> mRightBuffer;
    std::vector<MidiEvent> mScheduledEventsBuffer;
    std::vector<float> mInputDataBuffer;
    
    // Profiler
    DspProfiler mProfiler;
};
