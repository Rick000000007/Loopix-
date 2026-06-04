#pragma once

#include "LockFreeQueue.h"
#include "MidiEvent.h"
#include <memory>
#include <vector>

struct SampleSlice;
class AudioBuffer;

enum class EventType {
    ParameterChange,
    MidiMessage,
    DspCommand,
    AddTrack,
    RemoveTrack,
    SetTrackVolume,
    SetTrackPan,
    SetTrackMute,
    SetTrackSolo,
    SetSynthWaveform,
    SetSynthOscBWaveform,
    SetSynthOscAMix,
    SetSynthOscBMix,
    SetSynthOscADetune,
    SetSynthOscBDetune,
    SetSynthNoiseMix,
    SetSynthNoiseType,
    SetSynthNoiseTone,
    SetSynthNoiseStereo,
    SetSynthSubMix,
    SetSynthSubWaveform,
    SetSynthSubOctave,
    SetSynthFilterMode,
    SetSynthCutoff,
    SetSynthResonance,
    SetSynthFilter2Enable,
    SetSynthFilter2Mode,
    SetSynthFilter2Cutoff,
    SetSynthFilter2Resonance,
    SetSynthFilter2Drive,
    SetSynthFilterRouting,
    SetSynthFilterBlend,
    SetSynthLfoRate,
    SetSynthLfoDepth,
    SetSynthLfoParam,
    SetSynthAttack,
    SetSynthDecay,
    SetSynthSustain,
    SetSynthRelease,
    SetSynthMsegParam,
    SetSynthUnisonDetune,
    SetSynthUnisonSpread,
    SetSynthWavetablePos,
    SetSynthOscAWavetable,
    SetSynthOscAWtPos,
    SetSynthOscAWtMorph,
    SetSynthOscAWarpType,
    SetSynthOscAWarp,
    SetSynthOscBWavetable,
    SetSynthOscBWtPos,
    SetSynthOscBWtMorph,
    SetSynthOscBWarpType,
    SetSynthOscBWarp,
    SetSynthDrive,
    SetSynthGlideTime,
    SetSynthExtensionParam,
    SetSynthDistortion,
    SetSynthChorus,
    SetSynthDelay,
    SetSynthReverb,
    SetSynthStudioFxParam,
    SetSynthStudioFxOrder,
    AddReverb,
    AddDelay,
    AddEq,
    AddDistortion,
    AddCompressor,
    SetFxParameter,
    AddSynthPlugin,
    AddFxPlugin,
    AddMidiFxPlugin,
    RemovePlugin,
    ReorderPlugin,
    TransportPlay,
    TransportStop,
    TransportPause,
    TransportSetBpm,
    TransportSeekToBeat,
    CreateTestSequence,
    LoadSample,
    TriggerSample,
    SetSamplePitch,
    SetLoopMode,
    SetTimestretch,
    SetDrumChopMode,
    SetAutomationPoint,
    RemoveAutomationPoint,
    BindAutomation,
    ClearClips,
    AddMidiClip,
    AddAudioClip,
    SetTrackArmed,
    SetTrackMonitor,
    // Routing
    SetTrackType,
    SetOutputTarget,
    AddSend,
    AddSidechainSend,
    RemoveSend,
    SetSendLevel,
    SetSynthModRoute,
    SetSynthMacro,
    SetSynthMacroRoute,
    ClearSynthMacroRoutes
};

struct SampleLoadData {
    std::shared_ptr<AudioBuffer> buffer;
    std::shared_ptr<std::vector<SampleSlice>> slices;
};

struct AudioEvent {
    EventType type;
    int trackId;
    float value;
    float value2;
    int data1;
    int data2;
    void* ptr;
    int fxIndex;
    int paramIndex;
    int pluginId;
    int data3;
    int data4;
    MidiEvent rawMidi; // Fully encapsulate MidiEvent for MPE and other types
};

class RealtimeEventQueue {
public:
    RealtimeEventQueue() : mQueue(1024) {}

    bool pushEvent(const AudioEvent& event) {
        return mQueue.push(event);
    }

    bool popEvent(AudioEvent& event) {
        return mQueue.pop(event);
    }

private:
    LockFreeQueue<AudioEvent> mQueue;
};

enum class GarbageType {
    FxNodePtr,
    PluginInstancePtr,
    MidiClipPtr,
    AudioBufferPtr,
    AudioRegionPtr,
    AudioTrackPtr,
    SampleLoadDataPtr,
    Unknown
};

struct GarbageItem {
    void* ptr;
    GarbageType type;
};

class GarbageQueue {
public:
    GarbageQueue() : mQueue(1024) {}

    bool push(void* ptr, GarbageType type) {
        return mQueue.push({ptr, type});
    }

    bool pop(GarbageItem& item) {
        return mQueue.pop(item);
    }

private:
    LockFreeQueue<GarbageItem> mQueue;
};
