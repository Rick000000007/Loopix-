#include "NativeAudioEngine.h"
#include <android/log.h>
#include "AudioEngineCallback.h"
#include "PluginRegistry.h"
#include "AudioFileLoader.h"
#include "MidiClip.h"
#include "CircularAudioBuffer.h"
#include "AudioFileWriter.h"
#include "NativeExportEngine.h"
#include "NativePerformanceEngine.h"
#include "NativePluginRackEngine.h"
#include "MidiDeviceManager.h"
#include "MidiLearnEngine.h"
#include "MidiClockEngine.h"
#include "AudioRegionEngine.h"
#include "PitchAnalysisEngine.h"
#include "PitchCorrectionEngine.h"
#include "VocalTimingEngine.h"
#include "SliceEngine.h"
#include "ReverbNode.h"
#include "DelayNode.h"
#include "EqNode.h"
#include "DistortionNode.h"
#include "CompressorNode.h"
#include "LatencyProfileManager.h"

#define TAG "NativeAudioEngine"

// Global instances
std::unique_ptr<AudioFileWriter> gFileWriter;
std::unique_ptr<CircularAudioBuffer> gInputBuffer;

oboe::DataCallbackResult AudioInputCallback::onAudioReady(oboe::AudioStream *oboeStream, void *audioData, int32_t numFrames) {
    if (mEngine && audioData && numFrames > 0) {
        float* floatData = static_cast<float*>(audioData);
        mEngine->processInputAudio(floatData, numFrames);
    }
    return oboe::DataCallbackResult::Continue;
}

NativeAudioEngine::NativeAudioEngine() {
    mCallback = std::make_shared<AudioEngineCallback>();
    mCallback->setEngine(this);
    mInputCallback = std::make_shared<AudioInputCallback>();
    mInputCallback->setEngine(this);
    
    if (!gFileWriter) {
        gFileWriter = std::make_unique<AudioFileWriter>();
    }
    if (!gInputBuffer) {
        // 1 second buffer at 48kHz
        gInputBuffer = std::make_unique<CircularAudioBuffer>(48000 * 2); 
    }
    
    mPerformanceEngine = new NativePerformanceEngine(&mCallback->getTransport(), mCallback->getGraph().get());
    mPluginRackEngine = new NativePluginRackEngine(mCallback->getGraph().get());
    
    mMidiDeviceManager = std::make_unique<MidiDeviceManager>(this);
    mMidiLearnEngine = std::make_unique<MidiLearnEngine>();
    mMidiClockEngine = std::make_unique<MidiClockEngine>(this);
    
    mMidiLearnEngine->setParameterUpdateCallback([this](const std::string& paramId, float value) {
        // Param updates will be routed here later
    });
}

NativeAudioEngine::~NativeAudioEngine() {
    stop();
    delete mPerformanceEngine;
    delete mPluginRackEngine;
}

bool NativeAudioEngine::start() {
    std::lock_guard<std::mutex> lock(mStreamMutex);

    if (mStream) {
        return true; // Already started
    }

    oboe::AudioStreamBuilder builder;
    
    oboe::AudioApi api = oboe::AudioApi::Unspecified;
    if (mAudioApi == 1) api = oboe::AudioApi::AAudio;
    else if (mAudioApi == 2) api = oboe::AudioApi::OpenSLES;
    
    builder.setAudioApi(api);
    builder.setDirection(oboe::Direction::Output);
    builder.setDeviceId(mOutputDeviceId); 
    builder.setFormat(oboe::AudioFormat::Float);
    builder.setFormatConversionAllowed(true);
    builder.setChannelCount(oboe::ChannelCount::Stereo);
    builder.setChannelConversionAllowed(true);
    builder.setSampleRate(mSampleRate); // Configure from fields
    builder.setUsage(oboe::Usage::Media);
    builder.setContentType(oboe::ContentType::Music);
    builder.setDataCallback(mCallback.get());
    builder.setErrorCallback(mCallback.get());

    LatencyProfileManager::applyProfile(builder, static_cast<LatencyMode>(mLatencyMode));

    // Force buffer size if set to "safe/balanced" etc via LatencyProfileManager
    
    oboe::Result result = builder.openStream(mStream);
    if (result != oboe::Result::OK && api != oboe::AudioApi::OpenSLES) {
        __android_log_print(ANDROID_LOG_INFO, TAG, "Failed to open AAudio stream: %s. Falling back to OpenSLES", oboe::convertToText(result));
        builder.setAudioApi(oboe::AudioApi::OpenSLES);
        result = builder.openStream(mStream);
        if (result != oboe::Result::OK) {
            __android_log_print(ANDROID_LOG_ERROR, TAG, "Failed to open fallback OpenSLES stream: %s", oboe::convertToText(result));
            return false;
        }
    } else if (result != oboe::Result::OK) {
        return false;
    }

    int32_t sampleRate = mStream->getSampleRate();
    int32_t framesPerBurst = mStream->getFramesPerBurst();
    
    // Set buffer size to burst size to minimize latency
    mStream->setBufferSizeInFrames(framesPerBurst);
    
    mCallback->prepare(sampleRate, framesPerBurst);

    result = mStream->requestStart();
    if (result != oboe::Result::OK) {
        __android_log_print(ANDROID_LOG_ERROR, TAG, "Failed to start stream: %s", oboe::convertToText(result));
        mStream->close();
        mStream.reset();
        return false;
    }

    return true;
}

void NativeAudioEngine::stop() {
    std::lock_guard<std::mutex> lock(mStreamMutex);
    
    if (mInputStream != nullptr) {
        mInputStream->requestStop();
        mInputStream->close();
        mInputStream.reset();
    }
    
    if (mStream != nullptr) {
        mStream->requestStop();

        mStream->close();
        mStream.reset();
    }
}

void NativeAudioEngine::restart() {
    stop();
    start();
}

bool NativeAudioEngine::enableAudioInput() {
    std::lock_guard<std::mutex> lock(mStreamMutex);
    if (mInputStream) return true;

    oboe::AudioStreamBuilder inBuilder;
    
    oboe::AudioApi api = oboe::AudioApi::Unspecified;
    if (mAudioApi == 1) api = oboe::AudioApi::AAudio;
    else if (mAudioApi == 2) api = oboe::AudioApi::OpenSLES;
    
    inBuilder.setAudioApi(api);
    inBuilder.setDeviceId(mInputDeviceId);
    inBuilder.setDirection(oboe::Direction::Input);
    inBuilder.setPerformanceMode(oboe::PerformanceMode::LowLatency);
    inBuilder.setSharingMode(oboe::SharingMode::Shared);
    inBuilder.setFormat(oboe::AudioFormat::Float);
    inBuilder.setChannelCount(oboe::ChannelCount::Stereo);
    inBuilder.setSampleRate(getSampleRate());
    inBuilder.setDataCallback(mInputCallback.get());

    oboe::Result inResult = inBuilder.openStream(mInputStream);
    if (inResult != oboe::Result::OK) {
        __android_log_print(ANDROID_LOG_INFO, TAG, "Failed to open input stream: %s. Falling back to OpenSLES", oboe::convertToText(inResult));
        inBuilder.setAudioApi(oboe::AudioApi::OpenSLES);
        inResult = inBuilder.openStream(mInputStream);
    }
    
    if (inResult == oboe::Result::OK) {
        mInputStream->setBufferSizeInFrames(mStream ? mStream->getFramesPerBurst() : 256);
        mInputStream->requestStart();
        return true;
    } else {
        __android_log_print(ANDROID_LOG_ERROR, TAG, "Failed to open fallback input stream: %s", oboe::convertToText(inResult));
        mInputStream.reset();
        return false;
    }
}


void NativeAudioEngine::createTrack(int trackId) {
    mCallback->processGarbage();
    AudioTrack* track = new AudioTrack(trackId);
    track->prepare(mCallback->getSampleRate(), mCallback->getBufferSize());
    if (mCallback->getGraph() && mCallback->getGraph()->getMixer()) {
        mCallback->getGraph()->getMixer()->addTrack(track);
    }
}

void NativeAudioEngine::removeTrack(int trackId) {
    if (mCallback->getGraph() && mCallback->getGraph()->getMixer()) {
        AudioTrack* track = mCallback->getGraph()->getMixer()->removeTrack(trackId);
        if (track) mCallback->getGarbageQueue().push(track, GarbageType::AudioTrackPtr);
    }
    mCallback->processGarbage();
}

void NativeAudioEngine::setTrackVolume(int trackId, float volume) {
    AudioEvent event{};
    event.type = EventType::SetTrackVolume;
    event.trackId = trackId;
    event.value = volume;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setMasterVolume(float volume) {
    if (mCallback && mCallback->getGraph() && mCallback->getGraph()->getMaster()) {
        mCallback->getGraph()->getMaster()->setVolume(volume);
    }
}

void NativeAudioEngine::setMasterMute(bool mute) {
    if (mCallback && mCallback->getGraph() && mCallback->getGraph()->getMaster()) {
        mCallback->getGraph()->getMaster()->setMute(mute);
    }
}

void NativeAudioEngine::setMasterMono(bool mono) {
    if (mCallback && mCallback->getGraph() && mCallback->getGraph()->getMaster()) {
        mCallback->getGraph()->getMaster()->setMono(mono);
    }
}

float NativeAudioEngine::getMasterPeakLeft() {
    if (mCallback && mCallback->getGraph() && mCallback->getGraph()->getMaster()) {
        return mCallback->getGraph()->getMaster()->getPeakLeft();
    }
    return 0.0f;
}

float NativeAudioEngine::getMasterPeakRight() {
    if (mCallback && mCallback->getGraph() && mCallback->getGraph()->getMaster()) {
        return mCallback->getGraph()->getMaster()->getPeakRight();
    }
    return 0.0f;
}

bool NativeAudioEngine::getAndClearMasterClip() {
    if (mCallback && mCallback->getGraph() && mCallback->getGraph()->getMaster()) {
        return mCallback->getGraph()->getMaster()->getAndClearClip();
    }
    return false;
}

void NativeAudioEngine::setTrackPan(int trackId, float pan) {
    AudioEvent event{};
    event.type = EventType::SetTrackPan;
    event.trackId = trackId;
    event.value = pan;
    mCallback->postEvent(event);
}

void NativeAudioEngine::muteTrack(int trackId, bool mute) {
    AudioEvent event{};
    event.type = EventType::SetTrackMute;
    event.trackId = trackId;
    event.value = mute ? 1.0f : 0.0f;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setTrackType(int trackId, int type) {
    AudioEvent event{};
    event.type = EventType::SetTrackType;
    event.trackId = trackId;
    event.data1 = type;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setOutputTarget(int trackId, int targetId) {
    AudioEvent event{};
    event.type = EventType::SetOutputTarget;
    event.trackId = trackId;
    event.data1 = targetId;
    mCallback->postEvent(event);
}

void NativeAudioEngine::addSend(int trackId, int targetId) {
    if (mCallback && mCallback->getGraph() && mCallback->getGraph()->getMixer()) {
        auto track = mCallback->getGraph()->getMixer()->getTrack(trackId);
        if (track) track->addSend(targetId);
    }
}

void NativeAudioEngine::addSidechainSend(int trackId, int targetId) {
    if (mCallback && mCallback->getGraph() && mCallback->getGraph()->getMixer()) {
        auto track = mCallback->getGraph()->getMixer()->getTrack(trackId);
        if (track) {
            track->addSend(targetId);
            track->setSendSidechain(targetId, true);
        }
    }
}

void NativeAudioEngine::removeSend(int trackId, int targetId) {
    if (mCallback && mCallback->getGraph() && mCallback->getGraph()->getMixer()) {
        auto track = mCallback->getGraph()->getMixer()->getTrack(trackId);
        if (track) track->removeSend(targetId);
    }
}

void NativeAudioEngine::setSendLevel(int trackId, int targetId, float level) {
    if (mCallback && mCallback->getGraph() && mCallback->getGraph()->getMixer()) {
        auto track = mCallback->getGraph()->getMixer()->getTrack(trackId);
        if (track) track->setSendLevel(targetId, level);
    }
}

float NativeAudioEngine::getFxParameter(int trackId, int fxIndex, int paramIndex) const {
    if (mCallback && mCallback->getGraph()) {
        if (trackId == -1) {
            auto nodes = mCallback->getGraph()->getMaster()->getRack().getPluginGraph().getActiveNodes();
            if (nodes && fxIndex >= 0 && fxIndex < nodes->size()) {
                auto fx = (*nodes)[fxIndex].fxNode;
                if (fx) return fx->getParameter(paramIndex);
            }
        } else {
            auto mixer = mCallback->getGraph()->getMixer();
            if (mixer) {
                auto track = mixer->getTrack(trackId);
                if (track) {
                    auto fx = track->getFx(fxIndex);
                    if (fx) {
                        return fx->getParameter(paramIndex);
                    }
                }
            }
        }
    }
    return 0.0f;
}

void NativeAudioEngine::noteOn(int trackId, int note, float velocity) {
    AudioEvent event{};
    event.type = EventType::MidiMessage;
    event.trackId = trackId;
    event.rawMidi.type = MidiEventType::NoteOn;
    event.rawMidi.note = note;
    event.rawMidi.velocity = velocity;
    event.rawMidi.channel = 0; // Default channel
    mCallback->postEvent(event);
}

void NativeAudioEngine::noteOff(int trackId, int note) {
    AudioEvent event{};
    event.type = EventType::MidiMessage;
    event.trackId = trackId;
    event.rawMidi.type = MidiEventType::NoteOff;
    event.rawMidi.note = note;
    event.rawMidi.velocity = 0.0f;
    event.rawMidi.channel = 0;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthWaveform(int trackId, int waveform) {
    AudioEvent event{};
    event.type = EventType::SetSynthWaveform;
    event.trackId = trackId;
    event.value = (float)waveform;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthOscBWaveform(int trackId, int waveform) {
    AudioEvent event{};
    event.type = EventType::SetSynthOscBWaveform;
    event.trackId = trackId;
    event.value = (float)waveform;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthOscAMix(int trackId, float mix) {
    AudioEvent event{};
    event.type = EventType::SetSynthOscAMix;
    event.trackId = trackId;
    event.value = mix;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthOscBMix(int trackId, float mix) {
    AudioEvent event{};
    event.type = EventType::SetSynthOscBMix;
    event.trackId = trackId;
    event.value = mix;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthOscADetune(int trackId, float detune) {
    AudioEvent event{};
    event.type = EventType::SetSynthOscADetune;
    event.trackId = trackId;
    event.value = detune;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthOscBDetune(int trackId, float detune) {
    AudioEvent event{};
    event.type = EventType::SetSynthOscBDetune;
    event.trackId = trackId;
    event.value = detune;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthNoiseMix(int trackId, float mix) {
    AudioEvent event{};
    event.type = EventType::SetSynthNoiseMix;
    event.trackId = trackId;
    event.value = mix;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthNoiseType(int trackId, int type) {
    AudioEvent event{};
    event.type = EventType::SetSynthNoiseType;
    event.trackId = trackId;
    event.value = type;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthNoiseTone(int trackId, float tone) {
    AudioEvent event{};
    event.type = EventType::SetSynthNoiseTone;
    event.trackId = trackId;
    event.value = tone;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthNoiseStereo(int trackId, float stereo) {
    AudioEvent event{};
    event.type = EventType::SetSynthNoiseStereo;
    event.trackId = trackId;
    event.value = stereo;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthSubMix(int trackId, float mix) {
    AudioEvent event{};
    event.type = EventType::SetSynthSubMix;
    event.trackId = trackId;
    event.value = mix;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthSubWaveform(int trackId, int waveform) {
    AudioEvent event{};
    event.type = EventType::SetSynthSubWaveform;
    event.trackId = trackId;
    event.value = waveform;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthSubOctave(int trackId, int octave) {
    AudioEvent event{};
    event.type = EventType::SetSynthSubOctave;
    event.trackId = trackId;
    event.value = octave;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthMsegParam(int trackId, int envIndex, int stageIndex, int paramType, float value) {
    AudioEvent event{};
    event.type = EventType::SetSynthMsegParam;
    event.trackId = trackId;
    event.data1 = envIndex;
    event.data2 = stageIndex;
    event.data3 = paramType;
    event.value = value;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthFilterMode(int trackId, int mode) {
    AudioEvent event{};
    event.type = EventType::SetSynthFilterMode;
    event.trackId = trackId;
    event.value = (float)mode;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthCutoff(int trackId, float cutoff) {
    AudioEvent event{};
    event.type = EventType::SetSynthCutoff;
    event.trackId = trackId;
    event.value = cutoff;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthResonance(int trackId, float resonance) {
    AudioEvent event{};
    event.type = EventType::SetSynthResonance;
    event.trackId = trackId;
    event.value = resonance;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthFilter2Enable(int trackId, bool enable) {
    AudioEvent event{};
    event.type = EventType::SetSynthFilter2Enable;
    event.trackId = trackId;
    event.data1 = enable ? 1 : 0;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthFilter2Mode(int trackId, int mode) {
    AudioEvent event{};
    event.type = EventType::SetSynthFilter2Mode;
    event.trackId = trackId;
    event.data1 = mode;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthFilter2Cutoff(int trackId, float cutoff) {
    AudioEvent event{};
    event.type = EventType::SetSynthFilter2Cutoff;
    event.trackId = trackId;
    event.value = cutoff;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthFilter2Resonance(int trackId, float resonance) {
    AudioEvent event{};
    event.type = EventType::SetSynthFilter2Resonance;
    event.trackId = trackId;
    event.value = resonance;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthFilter2Drive(int trackId, float drive) {
    AudioEvent event{};
    event.type = EventType::SetSynthFilter2Drive;
    event.trackId = trackId;
    event.value = drive;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthFilterRouting(int trackId, int routing) {
    AudioEvent event{};
    event.type = EventType::SetSynthFilterRouting;
    event.trackId = trackId;
    event.data1 = routing;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthFilterBlend(int trackId, float blend) {
    AudioEvent event{};
    event.type = EventType::SetSynthFilterBlend;
    event.trackId = trackId;
    event.value = blend;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthLfoRate(int trackId, float rate) {
    AudioEvent event{};
    event.type = EventType::SetSynthLfoRate;
    event.trackId = trackId;
    event.value = rate;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthLfoParam(int trackId, int lfoIndex, int paramIndex, float value) {
    AudioEvent event{};
    event.type = EventType::SetSynthLfoParam;
    event.trackId = trackId;
    event.data1 = lfoIndex;
    event.data2 = paramIndex;
    event.value = value;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthLfoDepth(int trackId, float depth) {
    AudioEvent event{};
    event.type = EventType::SetSynthLfoDepth;
    event.trackId = trackId;
    event.value = depth;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthAttack(int trackId, float attack) {
    AudioEvent event{};
    event.type = EventType::SetSynthAttack;
    event.trackId = trackId;
    event.value = attack;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthDecay(int trackId, float decay) {
    AudioEvent event{};
    event.type = EventType::SetSynthDecay;
    event.trackId = trackId;
    event.value = decay;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthSustain(int trackId, float sustain) {
    AudioEvent event{};
    event.type = EventType::SetSynthSustain;
    event.trackId = trackId;
    event.value = sustain;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthRelease(int trackId, float release) {
    AudioEvent event{};
    event.type = EventType::SetSynthRelease;
    event.trackId = trackId;
    event.value = release;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthUnisonDetune(int trackId, float detune) {
    AudioEvent event{};
    event.type = EventType::SetSynthUnisonDetune;
    event.trackId = trackId;
    event.value = detune;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthUnisonSpread(int trackId, float spread) {
    AudioEvent event{};
    event.type = EventType::SetSynthUnisonSpread;
    event.trackId = trackId;
    event.value = spread;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthWavetablePos(int trackId, float pos) {
    AudioEvent event{};
    event.type = EventType::SetSynthWavetablePos;
    event.trackId = trackId;
    event.value = pos;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthOscAWavetable(int trackId, int tableIndex) {
    AudioEvent event{};
    event.type = EventType::SetSynthOscAWavetable;
    event.trackId = trackId;
    event.data1 = tableIndex;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthOscAWtPos(int trackId, float pos) {
    AudioEvent event{};
    event.type = EventType::SetSynthOscAWtPos;
    event.trackId = trackId;
    event.value = pos;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthOscAWtMorph(int trackId, float morph) {
    AudioEvent event{};
    event.type = EventType::SetSynthOscAWtMorph;
    event.trackId = trackId;
    event.value = morph;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthOscAWarpType(int trackId, int type) {
    AudioEvent event{};
    event.type = EventType::SetSynthOscAWarpType;
    event.trackId = trackId;
    event.data1 = type;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthOscAWarp(int trackId, float warp) {
    AudioEvent event{};
    event.type = EventType::SetSynthOscAWarp;
    event.trackId = trackId;
    event.value = warp;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthOscBWavetable(int trackId, int tableIndex) {
    AudioEvent event{};
    event.type = EventType::SetSynthOscBWavetable;
    event.trackId = trackId;
    event.data1 = tableIndex;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthOscBWtPos(int trackId, float pos) {
    AudioEvent event{};
    event.type = EventType::SetSynthOscBWtPos;
    event.trackId = trackId;
    event.value = pos;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthOscBWtMorph(int trackId, float morph) {
    AudioEvent event{};
    event.type = EventType::SetSynthOscBWtMorph;
    event.trackId = trackId;
    event.value = morph;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthOscBWarpType(int trackId, int type) {
    AudioEvent event{};
    event.type = EventType::SetSynthOscBWarpType;
    event.trackId = trackId;
    event.data1 = type;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthOscBWarp(int trackId, float warp) {
    AudioEvent event{};
    event.type = EventType::SetSynthOscBWarp;
    event.trackId = trackId;
    event.value = warp;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthDrive(int trackId, float drive) {
    AudioEvent event{};
    event.type = EventType::SetSynthDrive;
    event.trackId = trackId;
    event.value = drive;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthGlideTime(int trackId, float glide) {
    AudioEvent event{};
    event.type = EventType::SetSynthGlideTime;
    event.trackId = trackId;
    event.value = glide;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthExtensionParam(int trackId, int paramIndex, float value) {
    AudioEvent event{};
    event.type = EventType::SetSynthExtensionParam;
    event.trackId = trackId;
    event.data1 = paramIndex;
    event.value = value;
    mCallback->postEvent(event);
}

std::vector<float> NativeAudioEngine::getSynthVisualState(int trackId) {
    std::vector<float> result;
    if (!mCallback || !mCallback->getGraph() || !mCallback->getGraph()->getMixer()) return result;
    auto* track = mCallback->getGraph()->getMixer()->getTrack(trackId);
    if (!track) return result;
    
    auto nodes = track->getSynthChain().getNodes();
    if (nodes.empty() || !nodes[0]) return result;
    
    SynthVisualState state = nodes[0]->getVisualState();
    result.push_back(state.oscALevel);
    result.push_back(state.oscBLevel);
    result.push_back(state.subLevel);
    result.push_back(state.noiseLevel);
    result.push_back(state.ampEnvLevel);
    result.push_back(state.filterEnvLevel);
    result.push_back(state.modEnvLevel);
    result.push_back(state.lfo1Value);
    result.push_back(state.lfo2Value);
    result.push_back(state.lfo3Value);
    result.push_back(state.lfo4Value);
    result.push_back((float)state.activeVoices);
    
    // Check if we need to pad spectrum
    int specSize = state.spectrum.size();
    result.push_back((float)specSize);
    for (float v : state.spectrum) {
        result.push_back(v);
    }
    
    int oscSize = state.oscilloscope.size();
    result.push_back((float)oscSize);
    for (int i = 0; i < oscSize; ++i) {
        int idx = (state.oscWriteIdx + i) % oscSize;
        result.push_back(state.oscilloscope[idx]);
    }
    
    return result;
}

void NativeAudioEngine::setSynthMacro(int trackId, int macroIndex, float value) {
    AudioEvent event{};
    event.type = EventType::SetSynthMacro;
    event.trackId = trackId;
    event.data1 = macroIndex;
    event.value = value;
    mCallback->postEvent(event);
}

void NativeAudioEngine::addMacroRoute(int trackId, int macroIndex, int dest, float minVal, float maxVal, int curveType) {
    AudioEvent event{};
    event.type = EventType::SetSynthMacroRoute;
    event.trackId = trackId;
    event.data1 = macroIndex;
    event.data2 = dest;
    event.value = minVal;
    event.value2 = maxVal;
    event.data3 = curveType;
    mCallback->postEvent(event);
}

void NativeAudioEngine::clearMacroRoutes(int trackId) {
    AudioEvent event{};
    event.type = EventType::ClearSynthMacroRoutes;
    event.trackId = trackId;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthModRoute(int trackId, int routeId, int source, int dest, float amount, bool enabled, bool bipolar) {
    AudioEvent event{};
    event.type = EventType::SetSynthModRoute;
    event.trackId = trackId;
    event.fxIndex = routeId;
    event.data1 = source;
    event.data2 = dest;
    event.value = amount;
    event.data3 = enabled ? 1 : 0;
    event.data4 = bipolar ? 1 : 0;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthStudioFxParam(int trackId, int fxId, int paramIndex, float value) {
    AudioEvent event{};
    event.type = EventType::SetSynthStudioFxParam;
    event.trackId = trackId;
    event.data1 = fxId;
    event.data2 = paramIndex;
    event.value = value;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthStudioFxOrder(int trackId, int slot, int fxId) {
    AudioEvent event{};
    event.type = EventType::SetSynthStudioFxOrder;
    event.trackId = trackId;
    event.data1 = slot;
    event.data2 = fxId;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSynthFX(int trackId, float distMix, float distDrive, float chorusMix, float chorusRate, float delayMix, float delayFbk, float reverbMix, float reverbDecay) {
    AudioEvent dEvent{};
    dEvent.type = EventType::SetSynthDistortion;
    dEvent.trackId = trackId;
    dEvent.value = distMix;
    dEvent.value2 = distDrive;
    mCallback->postEvent(dEvent);

    AudioEvent cEvent{};
    cEvent.type = EventType::SetSynthChorus;
    cEvent.trackId = trackId;
    cEvent.value = chorusMix;
    cEvent.value2 = chorusRate;
    mCallback->postEvent(cEvent);

    AudioEvent dlEvent{};
    dlEvent.type = EventType::SetSynthDelay;
    dlEvent.trackId = trackId;
    dlEvent.value = delayMix;
    dlEvent.value2 = delayFbk;
    mCallback->postEvent(dlEvent);

    AudioEvent rEvent{};
    rEvent.type = EventType::SetSynthReverb;
    rEvent.trackId = trackId;
    rEvent.value = reverbMix;
    rEvent.value2 = reverbDecay;
    mCallback->postEvent(rEvent);
}

void NativeAudioEngine::addReverbToTrack(int trackId) {
    if (auto track = mCallback->getGraph()->getMixer()->getTrack(trackId)) {
        auto fx = std::make_shared<ReverbNode>();
        fx->prepare(mCallback->getSampleRate(), mCallback->getBufferSize());
        track->addFx(fx);
    }
}

void NativeAudioEngine::addDelayToTrack(int trackId) {
    if (auto track = mCallback->getGraph()->getMixer()->getTrack(trackId)) {
        auto fx = std::make_shared<DelayNode>();
        fx->prepare(mCallback->getSampleRate(), mCallback->getBufferSize());
        track->addFx(fx);
    }
}

void NativeAudioEngine::addEqToTrack(int trackId) {
    if (auto track = mCallback->getGraph()->getMixer()->getTrack(trackId)) {
        auto fx = std::make_shared<EqNode>();
        fx->prepare(mCallback->getSampleRate(), mCallback->getBufferSize());
        track->addFx(fx);
    }
}

void NativeAudioEngine::addDistortionToTrack(int trackId) {
    if (auto track = mCallback->getGraph()->getMixer()->getTrack(trackId)) {
        auto fx = std::make_shared<DistortionNode>();
        fx->prepare(mCallback->getSampleRate(), mCallback->getBufferSize());
        track->addFx(fx);
    }
}

void NativeAudioEngine::addCompressorToTrack(int trackId) {
    if (auto track = mCallback->getGraph()->getMixer()->getTrack(trackId)) {
        auto fx = std::make_shared<CompressorNode>();
        fx->prepare(mCallback->getSampleRate(), mCallback->getBufferSize());
        track->addFx(fx);
    }
}

void NativeAudioEngine::setFxParameter(int trackId, int fxIndex, int paramIndex, float value) {
    AudioEvent event{};
    event.type = EventType::SetFxParameter;
    event.trackId = trackId;
    event.fxIndex = fxIndex;
    event.paramIndex = paramIndex;
    event.value = value;
    mCallback->postEvent(event);
}

int NativeAudioEngine::addSynthToTrack(int trackId, int pluginConfigId) {
    if (auto track = mCallback->getGraph()->getMixer()->getTrack(trackId)) {
        auto plugin = PluginRegistry::createPlugin(PluginType::Synth, pluginConfigId);
        if (auto synth = std::dynamic_pointer_cast<SynthNode>(plugin->getNode())) {
            synth->prepare(mCallback->getSampleRate(), mCallback->getBufferSize());
        }
        track->getRack().addPlugin(plugin);
        return plugin->getId();
    }
    return -1;
}

int NativeAudioEngine::addFxToTrack(int trackId, int pluginConfigId) {
    return addFxToTrackWithRouting(trackId, pluginConfigId, 0); // 0 = Serial
}

int NativeAudioEngine::addFxToTrackWithRouting(int trackId, int pluginConfigId, int routing) {
    if (auto track = mCallback->getGraph()->getMixer()->getTrack(trackId)) {
        auto plugin = PluginRegistry::createPlugin(PluginType::Fx, pluginConfigId);
        track->getRack().addPlugin(plugin);
        return plugin->getId();
    }
    return -1;
}

int NativeAudioEngine::addMidiFxToTrack(int trackId, int pluginConfigId) {
    if (auto track = mCallback->getGraph()->getMixer()->getTrack(trackId)) {
        auto plugin = PluginRegistry::createPlugin(PluginType::MidiFx, pluginConfigId);
        if (auto midiFx = std::dynamic_pointer_cast<MidiFxNode>(plugin->getNode())) {
            midiFx->prepare(mCallback->getSampleRate(), mCallback->getBufferSize());
        }
        track->getRack().addPlugin(plugin);
        return plugin->getId();
    }
    return -1;
}

void NativeAudioEngine::removePlugin(int trackId, int pluginId) {
    if (auto track = mCallback->getGraph()->getMixer()->getTrack(trackId)) {
        track->getRack().removePluginById(pluginId);
    }
}

void NativeAudioEngine::reorderPlugin(int trackId, int pluginId, int newIndex) {
    if (mPluginRackEngine) {
        mPluginRackEngine->reorderInsertFx(trackId, pluginId, newIndex); // Assuming pluginId is index for now
    }
}

void NativeAudioEngine::setPluginBypass(int trackId, int pluginId, bool bypass) {
    if (mPluginRackEngine) {
        mPluginRackEngine->setBypass(trackId, pluginId, bypass); // Assuming pluginId is index for now
    }
}

bool NativeAudioEngine::splitRegion(int trackId, int regionIndex, double splitBeat) {
    if (mCallback && mCallback->getGraph()) {
        auto track = mCallback->getGraph()->getMixer()->getTrack(trackId);
        if (track && track->getRegionEngine()) {
            return track->getRegionEngine()->splitRegion(regionIndex, splitBeat);
        }
    }
    return false;
}

void NativeAudioEngine::setRegionSlipOffset(int trackId, int regionIndex, double offsetBeats) {
    if (mCallback && mCallback->getGraph()) {
        auto track = mCallback->getGraph()->getMixer()->getTrack(trackId);
        if (track && track->getRegionEngine()) {
            auto regions = track->getRegionEngine()->getRegionsSnapshot();
            if (regionIndex >= 0 && regionIndex < regions.size()) {
                regions[regionIndex]->setSourceStartBeat(offsetBeats);
            }
        }
    }
}

void NativeAudioEngine::setRegionClipGain(int trackId, int regionIndex, float gain) {
    if (mCallback && mCallback->getGraph()) {
        auto track = mCallback->getGraph()->getMixer()->getTrack(trackId);
        if (track && track->getRegionEngine()) {
            auto regions = track->getRegionEngine()->getRegionsSnapshot();
            if (regionIndex >= 0 && regionIndex < regions.size()) {
                regions[regionIndex]->setClipGain(gain);
            }
        }
    }
}

void NativeAudioEngine::addRegionWarpMarker(int trackId, int regionIndex, double sourceBeat, double targetBeat) {
    if (mCallback && mCallback->getGraph()) {
        auto track = mCallback->getGraph()->getMixer()->getTrack(trackId);
        if (track && track->getRegionEngine()) {
            auto regions = track->getRegionEngine()->getRegionsSnapshot();
            if (regionIndex >= 0 && regionIndex < regions.size()) {
                regions[regionIndex]->addWarpMarker(sourceBeat, targetBeat);
            }
        }
    }
}

void NativeAudioEngine::applyCrossfade(int trackId, int regionIndexLeft, int regionIndexRight, double overlapBeats) {
    if (mCallback && mCallback->getGraph()) {
        auto track = mCallback->getGraph()->getMixer()->getTrack(trackId);
        if (track && track->getRegionEngine()) {
            track->getRegionEngine()->applyCrossfade(regionIndexLeft, regionIndexRight, overlapBeats);
        }
    }
}

// -------------------------------------------------------------
// MIDI HARDWARE API
// -------------------------------------------------------------
void NativeAudioEngine::onMidiMessage(int deviceId, int cableId, const uint8_t* data, int length, long timestampNs) {
    if (mMidiDeviceManager) {
        mMidiDeviceManager->onMidiMessage(deviceId, cableId, data, length, timestampNs);
    }
}

void NativeAudioEngine::connectMidiDeviceToTrack(int deviceId, int trackId) {
    if (mMidiDeviceManager) mMidiDeviceManager->connectDeviceToTrack(deviceId, trackId);
}

void NativeAudioEngine::disconnectMidiDeviceFromTrack(int deviceId, int trackId) {
    if (mMidiDeviceManager) mMidiDeviceManager->disconnectDeviceFromTrack(deviceId, trackId);
}

void NativeAudioEngine::setMidiClockExternalSync(bool enable) {
    if (mMidiClockEngine) mMidiClockEngine->setExternalSync(enable);
}

void NativeAudioEngine::routeMidiToLearnEngine(bool enable) {
    if (mMidiDeviceManager) mMidiDeviceManager->routeMidiToLearnEngine(enable);
}

void NativeAudioEngine::startMidiLearn(const std::string& targetParamId) {
    if (mMidiLearnEngine) mMidiLearnEngine->startLearning(targetParamId);
}

void NativeAudioEngine::clearMidiMappings() {
    if (mMidiLearnEngine) mMidiLearnEngine->clearMappings();
}

void NativeAudioEngine::processMidiLearn(int ccNumber, int value) {
    if (mMidiLearnEngine) mMidiLearnEngine->processMidiCC(ccNumber, value);
}

void NativeAudioEngine::processMidiClockTick() {
    if (mMidiClockEngine) mMidiClockEngine->processClockTick();
}

void NativeAudioEngine::processMidiClockStart() {
    if (mMidiClockEngine) mMidiClockEngine->processClockStart();
}

void NativeAudioEngine::processMidiClockStop() {
    if (mMidiClockEngine) mMidiClockEngine->processClockStop();
}

void NativeAudioEngine::processMidiClockContinue() {
    if (mMidiClockEngine) mMidiClockEngine->processClockContinue();
}

void NativeAudioEngine::sendMidiEventToTrack(int trackId, const MidiEvent& midiEvent) {
    AudioEvent event{};
    event.type = EventType::MidiMessage;
    event.trackId = trackId;
    event.rawMidi = midiEvent;
    if (mCallback) {
        mCallback->postEvent(event);
    }
}

// -------------------------------------------------------------
// Vocal Production API
// -------------------------------------------------------------
void NativeAudioEngine::analyzeVocalPitch(int trackId, int regionIndex) {
    // In a full implementation we'd do the analysis on a thread pool and post the results back
    if (mCallback && mCallback->getGraph()) {
        auto track = mCallback->getGraph()->getMixer()->getTrack(trackId);
        if (track && track->getRegionEngine()) {
            auto regions = track->getRegionEngine()->getRegionsSnapshot();
            if (regionIndex >= 0 && regionIndex < regions.size()) {
                auto region = regions[regionIndex];
                auto notes = PitchAnalysisEngine::analyzeVocalPitch(region->getAudioBuffer(), mCallback->getSampleRate(), mCallback->getTransport().getBpm());
                region->setVocalNotes(notes);
            }
        }
    }
}

void NativeAudioEngine::setVocalPitchCorrection(int trackId, int regionIndex, int noteIndex, float correctedPitch, float drift, float vibrato, float formant) {
    if (mCallback && mCallback->getGraph()) {
        auto track = mCallback->getGraph()->getMixer()->getTrack(trackId);
        if (track && track->getRegionEngine()) {
            auto regions = track->getRegionEngine()->getRegionsSnapshot();
            if (regionIndex >= 0 && regionIndex < regions.size()) {
                auto& notes = regions[regionIndex]->getVocalNotesRef();
                if (noteIndex >= 0 && noteIndex < notes.size()) {
                    notes[noteIndex].correctedPitchHz = correctedPitch;
                    notes[noteIndex].pitchDrift = drift;
                    notes[noteIndex].vibratoAmount = vibrato;
                    notes[noteIndex].formantShift = formant;
                }
            }
        }
    }
}

void NativeAudioEngine::alignVocalRegion(int targetTrackId, int targetRegionIndex, int refTrackId, int refRegionIndex) {
    if (mCallback && mCallback->getGraph()) {
        auto targetTrack = mCallback->getGraph()->getMixer()->getTrack(targetTrackId);
        auto refTrack = mCallback->getGraph()->getMixer()->getTrack(refTrackId);
        if (targetTrack && refTrack && targetTrack->getRegionEngine() && refTrack->getRegionEngine()) {
            auto targetRegions = targetTrack->getRegionEngine()->getRegionsSnapshot();
            auto refRegions = refTrack->getRegionEngine()->getRegionsSnapshot();
            if (targetRegionIndex >= 0 && targetRegionIndex < targetRegions.size() && 
                refRegionIndex >= 0 && refRegionIndex < refRegions.size()) {
                VocalTimingEngine::alignVocals(*targetRegions[targetRegionIndex], *refRegions[refRegionIndex]);
            }
        }
    }
}

void NativeAudioEngine::snapVocalToScale(int trackId, int regionIndex, int scaleType, int keyRoot) {
    if (mCallback && mCallback->getGraph()) {
        auto track = mCallback->getGraph()->getMixer()->getTrack(trackId);
        if (track && track->getRegionEngine()) {
            auto regions = track->getRegionEngine()->getRegionsSnapshot();
            if (regionIndex >= 0 && regionIndex < regions.size()) {
                auto& notes = regions[regionIndex]->getVocalNotesRef();
                for (auto& note : notes) {
                    note.correctedPitchHz = PitchCorrectionEngine::snapToScale(note.originalPitchHz, static_cast<MusicalScale>(scaleType), keyRoot);
                }
            }
        }
    }
}

void NativeAudioEngine::play() {
    AudioEvent event{};
    event.type = EventType::TransportPlay;
    mCallback->postEvent(event);
}

void NativeAudioEngine::stopPlayback() {
    AudioEvent event{};
    event.type = EventType::TransportStop;
    mCallback->postEvent(event);
}

void NativeAudioEngine::pausePlayback() {
    AudioEvent event{};
    event.type = EventType::TransportPause;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setBpm(double bpm) {
    AudioEvent event{};
    event.type = EventType::TransportSetBpm;
    event.value = static_cast<float>(bpm);
    mCallback->postEvent(event);
}

void NativeAudioEngine::seekToBeat(double beat) {
    AudioEvent event{};
    event.type = EventType::TransportSeekToBeat;
    event.value = static_cast<float>(beat);
    mCallback->postEvent(event);
}

void NativeAudioEngine::setTransportLooping(bool loop) {
    if (mCallback) {
        mCallback->getTransport().setLooping(loop);
    }
}

void NativeAudioEngine::setTransportLoopPoints(double startBeat, double endBeat) {
    if (mCallback) {
        mCallback->getTransport().setLoopPoints(startBeat, endBeat);
    }
}

void NativeAudioEngine::setTimeSignature(int numerator, int denominator) {
    if (mCallback) {
        mCallback->getTransport().setTimeSignature(numerator, denominator);
    }
}

void NativeAudioEngine::setMetronomeEnabled(bool enabled) {
    if (mCallback) {
        mCallback->getMetronome().setEnabled(enabled);
    }
}

void NativeAudioEngine::setMetronomeVolume(float volume) {
    if (mCallback) {
        mCallback->getMetronome().setVolume(volume);
    }
}

void NativeAudioEngine::setMetronomeSoundType(int type) {
    if (mCallback) {
        mCallback->getMetronome().setSoundType(type);
    }
}

void NativeAudioEngine::setMetronomePlayDuringPlayback(bool play) {
    if (mCallback) {
        mCallback->getMetronome().setPlayDuringPlayback(play);
    }
}

void NativeAudioEngine::setMetronomePlayDuringRecording(bool play) {
    if (mCallback) {
        mCallback->getMetronome().setPlayDuringRecording(play);
    }
}

void NativeAudioEngine::setMetronomeLatencyCompensation(float ms) {
    if (mCallback) {
        mCallback->getMetronome().setLatencyCompensation(ms);
    }
}

void NativeAudioEngine::startCountIn(int bars) {
    if (mCallback) {
        mCallback->getTransport().startCountIn(bars);
    }
}

void NativeAudioEngine::createTestSequence() {
    auto clip = std::make_shared<MidiClip>(0.0, 4.0);
    	        // Simple 4-to-the-floor sequence and some arpeggios
    	        for (int i = 0; i < 4; ++i) {
    	            ScheduledMidiEvent ev;
    	            ev.trackId = 1; // Assuming track 1
    	            ev.note = 60 + (i * 2); // C4, D4, E4, F#4
    	            ev.velocity = 0.8f;
    	            ev.startBeat = static_cast<double>(i);
    	            ev.endBeat = static_cast<double>(i) + 0.5; // Eighth note
    	            clip->addEvent(ev);
    	            
    	            ScheduledMidiEvent ev2;
    	            ev2.trackId = 1;
    	            ev2.note = 67 + (i * 2); // G4, A4, B4, C#5
    	            ev2.velocity = 0.6f;
    	            ev2.startBeat = static_cast<double>(i) + 0.5;
    	            ev2.endBeat = static_cast<double>(i) + 1.0;
    	            clip->addEvent(ev2);
    	        }

    if (mCallback) {
        mCallback->getTransport().stop();
        mCallback->getScheduler().addMidiClip(clip);
        mCallback->getTransport().play();
    }
}

void NativeAudioEngine::beginClipSync() {
    std::lock_guard<std::mutex> lock(mSyncMutex);
    mIsSyncing = true;
    mSyncMidiClips.clear();
    mSyncAudioRegions.clear();
}

void NativeAudioEngine::commitClipSync() {
    std::lock_guard<std::mutex> lock(mSyncMutex);
    mIsSyncing = false;
    
    if (mCallback) {
        mCallback->getScheduler().setClipsSnapshot(mSyncMidiClips);
        
        if (mCallback->getGraph()) {
            if (auto mixer = mCallback->getGraph()->getMixer()) {
                auto tracks = mixer->getTracksCopy();
                for (auto* track : tracks) {
                    if (track && track->getRegionEngine()) {
                        auto it = mSyncAudioRegions.find(track->getId());
                        if (it != mSyncAudioRegions.end()) {
                            track->getRegionEngine()->setRegionsSnapshot(it->second);
                        } else {
                            track->getRegionEngine()->setRegionsSnapshot({});
                        }
                    }
                }
            }
        }
    }
}

void NativeAudioEngine::clearClips() {
    if (mIsSyncing) {
        // Handled by beginClipSync already
        return;
    }
    if (mCallback) {
        mCallback->getScheduler().clearClips();
        if (mCallback->getGraph()) {
            if (auto mixer = mCallback->getGraph()->getMixer()) {
                auto tracks = mixer->getTracksCopy();
                for (auto* track : tracks) {
                    if (track && track->getRegionEngine()) {
                        track->getRegionEngine()->clearRegions();
                    }
                }
            }
        }
    }
}

void NativeAudioEngine::addMidiClip(int trackId, double startBeat, double endBeat, const std::vector<float>& notesData) {
    auto clip = std::make_shared<MidiClip>(startBeat, endBeat);
    for (size_t i = 0; i + 3 < notesData.size(); i += 4) {
        ScheduledMidiEvent ev;
        ev.trackId = trackId;
        ev.startBeat = static_cast<double>(notesData[i]);
        ev.endBeat = static_cast<double>(notesData[i+1]);
        ev.note = static_cast<int>(notesData[i+2]);
        ev.velocity = notesData[i+3];
        clip->addEvent(ev);
    }
    
    std::lock_guard<std::mutex> lock(mSyncMutex);
    if (mIsSyncing) {
        mSyncMidiClips.push_back(clip);
    } else {
        if (mCallback) {
            mCallback->getScheduler().addMidiClip(clip);
        }
    }
}

// Simple Cache for buffers
static std::map<std::string, std::shared_ptr<AudioBuffer>> sBufferCache;
static std::mutex sBufferCacheMutex;

void NativeAudioEngine::addAudioClip(int trackId, const std::string& path, int fd, double startBeat, double durationBeats, double sourceStartBeat, double fadeInBeats, double fadeOutBeats) {
    std::shared_ptr<AudioBuffer> buffer;
    {
        std::lock_guard<std::mutex> lock(sBufferCacheMutex);
        if (sBufferCache.find(path) != sBufferCache.end()) {
            buffer = sBufferCache[path];
            if (fd >= 0) close(fd);
        } else {
            buffer = AudioFileLoader::loadWav(path, fd);
            sBufferCache[path] = buffer;
        }
    }
    
    auto region = std::make_shared<AudioRegion>(buffer, startBeat, durationBeats);
    region->setSourceStartBeat(sourceStartBeat);
    region->setFadeIn(fadeInBeats, FadeType::EqualPower);
    region->setFadeOut(fadeOutBeats, FadeType::EqualPower);
    
    std::lock_guard<std::mutex> lock(mSyncMutex);
    if (mIsSyncing) {
        mSyncAudioRegions[trackId].push_back(region);
    } else {
        if (mCallback && mCallback->getGraph()) {
            if (auto track = mCallback->getGraph()->getMixer()->getTrack(trackId)) {
                if (track->getRegionEngine()) {
                    track->getRegionEngine()->addRegion(region);
                }
            }
        }
    }
}

double NativeAudioEngine::getPlayheadPosition() const {
    if (mCallback) {
        return mCallback->getTransport().getCurrentBeat();
    }
    return 0.0;
}

std::vector<float> NativeAudioEngine::getTrackLevels() const {
    std::vector<float> levels;
    if (mCallback && mCallback->getGraph()) {
        auto mixer = mCallback->getGraph()->getMixer();
        auto master = mCallback->getGraph()->getMaster();
        if (master) {
            levels.push_back(master->getPeakLeft());
            levels.push_back(master->getPeakRight());
        } else {
            levels.push_back(0.0f);
            levels.push_back(0.0f);
        }
        
        if (mixer) {
            mixer->fillTrackLevels(levels);
        }
    }
    return levels;
}

std::vector<float> NativeAudioEngine::getMasteringAnalysis() const {
    std::vector<float> analysis;
    if (mCallback && mCallback->getGraph()) {
        auto masterBus = mCallback->getGraph()->getMaster();
        if (masterBus) {
            auto chain = masterBus->getMasteringChain();
            if (chain) {
                analysis.push_back(chain->mLufsMeter.getIntegratedLUFS());
                analysis.push_back(chain->mPeak.load(std::memory_order_relaxed));
                analysis.push_back(chain->mPhaseAnalyzer.getCorrelation());
                
                auto spectrum = chain->mAnalyzer.getSpectrum();
                analysis.insert(analysis.end(), spectrum.begin(), spectrum.end());
            }
        }
    }
    return analysis;
}

std::vector<float> NativeAudioEngine::getPluginAnalysis(int trackId, int fxIndex, bool isOutput) const {
    if (mCallback && mCallback->getGraph()) {
        auto mixer = mCallback->getGraph()->getMixer();
        if (mixer) {
            auto track = mixer->getTrack(trackId);
            if (track) {
                // If it's a plugin on a track
                auto fx = track->getFx(fxIndex);
                if (fx) {
                    auto analyzer = isOutput ? fx->mOutputAnalyzer : fx->mInputAnalyzer;
                    if (analyzer) {
                        return analyzer->getSpectrum(); // returns {db...}
                    }
                }
            } else {
                // Could be master track plugins (trackId = -1 or 0?)
                // Assuming -1 or specific handling if needed. Currently UI fetches master fx parameter using master track.
                // In Loopix, master Track ID is usually -1 or 0 depending on implementation. Let's handle master if track == nullptr and trackId == -1
                if (trackId == -1) {
                    auto master = mCallback->getGraph()->getMaster();
                    if (master) {
                        auto graph = master->getRack().getPluginGraph().getActiveNodes();
                        if (graph && fxIndex >= 0 && fxIndex < graph->size()) {
                             auto n = (*graph)[fxIndex];
                             if (n.fxNode) {
                                 auto analyzer = isOutput ? n.fxNode->mOutputAnalyzer : n.fxNode->mInputAnalyzer;
                                 if (analyzer) return analyzer->getSpectrum();
                             }
                        }
                    }
                }
            }
        }
    }
    return {};
}

std::vector<float> NativeAudioEngine::getTrackAnalysis(int trackId) const {
    std::vector<float> analysis;
    if (mCallback && mCallback->getGraph()) {
        auto mixer = mCallback->getGraph()->getMixer();
        if (mixer) {
            auto track = mixer->getTrack(trackId);
            if (track && track->mOutputAnalyzer) {
                analysis.push_back(track->mOutputAnalyzer->getLufs());
                analysis.push_back(track->mOutputAnalyzer->getPeak());
                analysis.push_back(track->mOutputAnalyzer->getCorrelation());
                auto spec = track->mOutputAnalyzer->getSpectrum();
                analysis.insert(analysis.end(), spec.begin(), spec.end());
                return analysis;
            }
        }
    }
    return analysis;
}

void NativeAudioEngine::updateMasteringPreset(float limiterCeiling, float eqLow, float eqHigh, float stereoWidth, float saturation) {
    if (mCallback && mCallback->getGraph()) {
        auto masterBus = mCallback->getGraph()->getMaster();
        if (masterBus) {
            auto chain = masterBus->getMasteringChain();
            if (chain) {
                chain->mLimiter.setCeiling(limiterCeiling);
                chain->mEq.setLowGain(eqLow);
                chain->mEq.setHighGain(eqHigh);
                chain->mImager.setWidth(stereoWidth);
                chain->mSaturation.setAmount(saturation);
            }
        }
    }
}

#include "SampleCacheManager.h"

void NativeAudioEngine::loadSample(int trackId, const std::string& path, int fd) {
    // DO NOT GENERATE IN AUDIO THREAD to avoid SCHED_FIFO watchdog killing the app
    auto buffer = SampleCacheManager::getInstance().getSample(path, fd);
    auto slices = std::make_shared<std::vector<SampleSlice>>(SliceEngine::detectTransients(buffer, 0.05f));
    
    // Allocate on heap to pass through lock-free queue safely
    auto* loadData = new SampleLoadData{buffer, slices};
    
    AudioEvent event{};
    event.type = EventType::LoadSample;
    event.trackId = trackId;
    event.ptr = loadData;
    mCallback->postEvent(event);
}

void NativeAudioEngine::triggerSample(int trackId, float pitchOffset, float velocity) {
    AudioEvent event{};
    event.type = EventType::TriggerSample;
    event.trackId = trackId;
    event.data1 = pitchOffset;
    event.value = velocity;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setSamplePitch(int trackId, float pitch) {
    AudioEvent event{};
    event.type = EventType::SetSamplePitch;
    event.trackId = trackId;
    event.value = pitch;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setLoopMode(int trackId, bool loop) {
    AudioEvent event{};
    event.type = EventType::SetLoopMode;
    event.trackId = trackId;
    event.data1 = loop ? 1 : 0;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setTimestretch(int trackId, bool enabled, float ratio) {
    AudioEvent event{};
    event.type = EventType::SetTimestretch;
    event.trackId = trackId;
    event.data1 = enabled ? 1 : 0;
    event.value = ratio;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setDrumChopMode(int trackId, bool enabled) {
    AudioEvent event{};
    event.type = EventType::SetDrumChopMode;
    event.trackId = trackId;
    event.data1 = enabled ? 1 : 0;
    mCallback->postEvent(event);
}

void NativeAudioEngine::setAutomationPoint(int trackId, int paramTarget, double beatPos, float value, float tension) {
    AudioEvent event{};
    event.type = EventType::SetAutomationPoint;
    event.trackId = trackId;
    event.data1 = paramTarget;
    event.data2 = static_cast<int>(beatPos * 1000000.0); // pass double via micro-beats
    event.value = value;
    event.value2 = tension; 
    mCallback->postEvent(event);
}

void NativeAudioEngine::removeAutomationPoint(int trackId, int paramTarget, double beatPos) {
    AudioEvent event{};
    event.type = EventType::RemoveAutomationPoint;
    event.trackId = trackId;
    event.data1 = paramTarget;
    event.data2 = static_cast<int>(beatPos * 1000000.0);
    mCallback->postEvent(event);
}

void NativeAudioEngine::processInputAudio(const float* data, int32_t numFrames) {
    int numChannels = mInputStream ? mInputStream->getChannelCount() : 2;
    
    // Send data to file writer if recording
    if (gFileWriter && gFileWriter->isRecording()) {
        gFileWriter->writeAsync(data, numFrames, numChannels);
    }
    
    // Put into circular buffer for live monitoring
    if (gInputBuffer) {
        gInputBuffer->write(data, numFrames * numChannels);
    }
}

bool NativeAudioEngine::startRecording(const std::string& path) {
    if (gFileWriter) {
        return gFileWriter->open(path, getSampleRate(), 2, false);
    }
    return false;
}

void NativeAudioEngine::stopRecording() {
    if (gFileWriter) {
        gFileWriter->close();
    }
}

void NativeAudioEngine::armTrack(int trackId, bool armed) {
    AudioEvent event{};
    event.type = EventType::SetTrackArmed;
    event.trackId = trackId;
    event.data1 = armed ? 1 : 0;
    mCallback->postEvent(event);
}

void NativeAudioEngine::enableMonitoring(int trackId, bool monitor) {
    AudioEvent event{};
    event.type = EventType::SetTrackMonitor;
    event.trackId = trackId;
    event.data1 = monitor ? 1 : 0;
    mCallback->postEvent(event);
}

bool NativeAudioEngine::renderOffline(const std::string& path, double startBeat, double endBeat, int format) {
    if (!mCallback || !mCallback->getGraph()) return false;
    
    stop();
    
    NativeExportEngine exportEngine(mCallback.get());
    exportEngine.setExportConfig(mExportSampleRate, mExportBitDepth, format, mExportQuality);
    bool result = exportEngine.renderOffline(path, startBeat, endBeat, mExportProgressCb);
    
    start();
    return result;
}

void NativeAudioEngine::setExportConfig(int sampleRate, int bitDepth, int quality) {
    mExportSampleRate = sampleRate;
    mExportBitDepth = bitDepth;
    mExportQuality = quality;
}

void NativeAudioEngine::setQuantization(double beats) {
    if (mPerformanceEngine) mPerformanceEngine->setQuantization(beats);
}

void NativeAudioEngine::launchClip(int trackId, int clipId) {
    if (mPerformanceEngine) mPerformanceEngine->launchClip(trackId, clipId);
}

void NativeAudioEngine::stopTrack(int trackId) {
    if (mPerformanceEngine) mPerformanceEngine->stopTrack(trackId);
}

void NativeAudioEngine::stopAllClips() {
    if (mPerformanceEngine) mPerformanceEngine->stopAllClips();
}

void NativeAudioEngine::setPerformanceXY(float x, float y) {
    if (mCallback && mCallback->getGraph()) {
        auto master = mCallback->getGraph()->getMaster();
        if (master) {
            master->getMasteringChain()->setFilterTarget(x, y);
        }
    }
}

double NativeAudioEngine::getLatency() const {
    std::lock_guard<std::mutex> lock(mStreamMutex);
    if (mStream) {
        auto result = mStream->calculateLatencyMillis();
        if (result) {
            return result.value();
        }
    }
    return 0.0;
}

float NativeAudioEngine::getCpuLoad() const {
    if (mCallback) {
        return mCallback->getCpuLoad();
    }
    return 0.0f;
}

int32_t NativeAudioEngine::getSampleRate() const {
    if (mCallback) {
        return mCallback->getSampleRate();
    }
    return 48000;
}

int NativeAudioEngine::getUnderruns() const {
    std::lock_guard<std::mutex> lock(mStreamMutex);
    if (mStream) {
        auto result = mStream->getXRunCount();
        if (result) {
            return result.value();
        }
    }
    return 0;
}

int NativeAudioEngine::getSpikeCount() const {
    return mCallback ? mCallback->getSpikeCount() : 0;
}

int NativeAudioEngine::getAudioApi() const {
    std::lock_guard<std::mutex> lock(mStreamMutex);
    if (mStream) {
        return static_cast<int>(mStream->getAudioApi());
    }
    return 0;
}

bool NativeAudioEngine::isMmap() const {
    return false;
}

int NativeAudioEngine::getBufferSizeInFrames() const {
    std::lock_guard<std::mutex> lock(mStreamMutex);
    if (mStream) {
        return mStream->getBufferSizeInFrames();
    }
    return 0;
}

void NativeAudioEngine::setInputDeviceId(int deviceId) {
    mInputDeviceId = deviceId;
}

void NativeAudioEngine::setOutputDeviceId(int deviceId) {
    mOutputDeviceId = deviceId;
}

void NativeAudioEngine::setSampleRate(int sampleRate) {
    mSampleRate = sampleRate;
}

void NativeAudioEngine::setAudioApi(int api) {
    mAudioApi = api;
}

void NativeAudioEngine::setLatencyMode(int mode) {
    mLatencyMode = mode;
}

void NativeAudioEngine::setBufferSize(int size) {
    mFramesPerBurst = size;
}

void NativeAudioEngine::setPolyphonyLimit(int limit) {
    mPolyphonyLimit = limit;
    // Tell synths. We could loop through nodes or pass this limit down.
}

void NativeAudioEngine::setSmartVoiceSleeping(bool enable) {
    mSmartVoiceSleeping = enable;
}

void NativeAudioEngine::setDspQuality(int quality) {
    mDspQuality = quality;
}

#include "MidiFileWriter.h"
bool NativeAudioEngine::exportMidiFile(const std::string& path, double bpm) {
    if (!mCallback) return false;
    
    auto clips = mCallback->getScheduler().getClipsSnapshot();
    std::vector<std::vector<MidiExportEvent>> allTracksEvents(16); // max 16 tracks

    for (const auto& clip : clips) {
        for (const auto& schedEv : clip->getEvents()) {
            if (schedEv.trackId >= 0 && schedEv.trackId < 16) {
                double absStart = clip->getStartBeat() + schedEv.startBeat;
                double absEnd = clip->getStartBeat() + schedEv.endBeat;

                allTracksEvents[schedEv.trackId].push_back({absStart, schedEv.note, schedEv.velocity, true});
                allTracksEvents[schedEv.trackId].push_back({absEnd, schedEv.note, 0.0f, false});
            }
        }
    }

    // Sort events in each track by timestamp
    for (auto& trackEvents : allTracksEvents) {
        std::sort(trackEvents.begin(), trackEvents.end());
    }

    return MidiFileWriter::write(path, allTracksEvents, bpm);
}
