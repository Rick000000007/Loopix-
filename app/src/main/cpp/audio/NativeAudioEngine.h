#pragma once

#include <oboe/Oboe.h>
#include <memory>
#include <mutex>
#include "AudioEngineCallback.h"
#include "MidiEvent.h"

class MidiDeviceManager;
class MidiLearnEngine;
class MidiClockEngine;

// Input Callback class
class AudioInputCallback : public oboe::AudioStreamDataCallback {
public:
    oboe::DataCallbackResult onAudioReady(oboe::AudioStream *oboeStream, void *audioData, int32_t numFrames) override;
    
    void setEngine(NativeAudioEngine* engine) { mEngine = engine; }
private:
    NativeAudioEngine* mEngine = nullptr;
};

class NativeAudioEngine {
public:
    NativeAudioEngine();
    ~NativeAudioEngine();

    bool start();
    void stop();
    void restart();
    bool enableAudioInput();

    void createTrack(int trackId);
    void removeTrack(int trackId);
    void setTrackVolume(int trackId, float volume);
    void setMasterVolume(float volume);
    void setMasterMute(bool mute);
    void setMasterMono(bool mono);
    float getMasterPeakLeft();
    float getMasterPeakRight();
    bool getAndClearMasterClip();
    void setTrackPan(int trackId, float pan);
    void muteTrack(int trackId, bool mute);
    
    // Routing API
    void setTrackType(int trackId, int type);
    void setOutputTarget(int trackId, int targetId);
    void addSend(int trackId, int targetId);
    void addSidechainSend(int trackId, int targetId);
    void removeSend(int trackId, int targetId);
    void setSendLevel(int trackId, int targetId, float level);
    float getFxParameter(int trackId, int fxIndex, int paramIndex) const;

    void noteOn(int trackId, int note, float velocity);
    void noteOff(int trackId, int note);

    void setSynthWaveform(int trackId, int waveform);
    void setSynthOscBWaveform(int trackId, int waveform);
    void setSynthOscAMix(int trackId, float mix);
    void setSynthOscBMix(int trackId, float mix);
    void setSynthOscADetune(int trackId, float detune);
    void setSynthOscBDetune(int trackId, float detune);
    void setSynthNoiseMix(int trackId, float mix);
    void setSynthNoiseType(int trackId, int type);
    void setSynthNoiseTone(int trackId, float tone);
    void setSynthNoiseStereo(int trackId, float stereo);
    void setSynthSubMix(int trackId, float mix);
    void setSynthSubWaveform(int trackId, int waveform);
    void setSynthSubOctave(int trackId, int octave);
    void setSynthMsegParam(int trackId, int envIndex, int stageIndex, int paramType, float value);
    void setSynthFilterMode(int trackId, int mode);
    
    void setSynthCutoff(int trackId, float cutoff);
    void setSynthResonance(int trackId, float resonance);

    void setSynthFilter2Enable(int trackId, bool enable);
    void setSynthFilter2Mode(int trackId, int mode);
    void setSynthFilter2Cutoff(int trackId, float cutoff);
    void setSynthFilter2Resonance(int trackId, float resonance);
    void setSynthFilter2Drive(int trackId, float drive);
    
    void setSynthFilterRouting(int trackId, int routing);
    void setSynthFilterBlend(int trackId, float blend);

    void setSynthLfoRate(int trackId, float rate);
    void setSynthLfoDepth(int trackId, float depth);
    void setSynthLfoParam(int trackId, int lfoIndex, int paramIndex, float value);
    void setSynthAttack(int trackId, float attack);
    void setSynthDecay(int trackId, float decay);
    void setSynthSustain(int trackId, float sustain);
    void setSynthRelease(int trackId, float release);
    void setSynthUnisonDetune(int trackId, float detune);
    void setSynthUnisonSpread(int trackId, float spread);
    void setSynthWavetablePos(int trackId, float pos);

    void setSynthOscAWavetable(int trackId, int tableIndex);
    void setSynthOscAWtPos(int trackId, float pos);
    void setSynthOscAWtMorph(int trackId, float morph);
    void setSynthOscAWarpType(int trackId, int type);
    void setSynthOscAWarp(int trackId, float warp);

    void setSynthOscBWavetable(int trackId, int tableIndex);
    void setSynthOscBWtPos(int trackId, float pos);
    void setSynthOscBWtMorph(int trackId, float morph);
    void setSynthOscBWarpType(int trackId, int type);
    void setSynthOscBWarp(int trackId, float warp);

    void setSynthDrive(int trackId, float drive);
    void setSynthGlideTime(int trackId, float glide);
    void setSynthExtensionParam(int trackId, int paramIndex, float value);
    std::vector<float> getSynthVisualState(int trackId);
    
    void setSynthStudioFxParam(int trackId, int fxId, int paramIndex, float value);
    void setSynthStudioFxOrder(int trackId, int slot, int fxId);
    
    void setSynthFX(int trackId, float distMix, float distDrive, float chorusMix, float chorusRate, float delayMix, float delayFbk, float reverbMix, float reverbDecay);
    void setSynthModRoute(int trackId, int routeId, int source, int dest, float amount, bool enabled, bool bipolar);
    void setSynthMacro(int trackId, int macroIndex, float value);
    void addMacroRoute(int trackId, int macroIndex, int dest, float minVal, float maxVal, int curveType);
    void clearMacroRoutes(int trackId);

    void addReverbToTrack(int trackId);
    void addDelayToTrack(int trackId);
    void addEqToTrack(int trackId);
    void addDistortionToTrack(int trackId);
    void addCompressorToTrack(int trackId);
    
    void setFxParameter(int trackId, int fxIndex, int paramIndex, float value);

    // Modular Hosting API
    int addSynthToTrack(int trackId, int pluginConfigId);
    int addFxToTrack(int trackId, int pluginConfigId);
    int addFxToTrackWithRouting(int trackId, int pluginConfigId, int routing);
    int addMidiFxToTrack(int trackId, int pluginConfigId);
    void removePlugin(int trackId, int pluginId);
    void reorderPlugin(int trackId, int pluginId, int newIndex);
    void setPluginBypass(int trackId, int pluginId, bool bypass);

    // Audio Editing API
    bool splitRegion(int trackId, int regionIndex, double splitBeat);
    void setRegionSlipOffset(int trackId, int regionIndex, double offsetBeats);
    void setRegionClipGain(int trackId, int regionIndex, float gain);
    void addRegionWarpMarker(int trackId, int regionIndex, double sourceBeat, double targetBeat);
    void applyCrossfade(int trackId, int regionIndexLeft, int regionIndexRight, double overlapBeats);

    // Vocal Production API
    void analyzeVocalPitch(int trackId, int regionIndex);
    void setVocalPitchCorrection(int trackId, int regionIndex, int noteIndex, float correctedPitch, float drift, float vibrato, float formant);
    void alignVocalRegion(int targetTrackId, int targetRegionIndex, int refTrackId, int refRegionIndex);
    void snapVocalToScale(int trackId, int regionIndex, int scaleType, int keyRoot);

    // External Hardware MIDI API
    void onMidiMessage(int deviceId, int cableId, const uint8_t* data, int length, long timestampNs);
    void connectMidiDeviceToTrack(int deviceId, int trackId);
    void disconnectMidiDeviceFromTrack(int deviceId, int trackId);
    void setMidiClockExternalSync(bool enable);
    void routeMidiToLearnEngine(bool enable);
    void startMidiLearn(const std::string& targetParamId);
    void clearMidiMappings();
    
    // Internal routing for MIDI engine
    void processMidiLearn(int ccNumber, int value);
    void processMidiClockTick();
    void processMidiClockStart();
    void processMidiClockStop();
    void processMidiClockContinue();
    void sendMidiEventToTrack(int trackId, const MidiEvent& event);

    // Transport API
    void play();
    void stopPlayback(); // Named to avoid conflict with engine stop()
    void pausePlayback();
    void setBpm(double bpm);
    void seekToBeat(double beat);
    void setTransportLooping(bool loop);
    void setTransportLoopPoints(double startBeat, double endBeat);
    void setTimeSignature(int numerator, int denominator);
    void setMetronomeEnabled(bool enabled);
    void setMetronomeVolume(float volume);
    void setMetronomeSoundType(int type);
    void setMetronomePlayDuringPlayback(bool play);
    void setMetronomePlayDuringRecording(bool play);
    void setMetronomeLatencyCompensation(float ms);
    void startCountIn(int bars);
    
    // Recording API
    bool startRecording(const std::string& path);
    void stopRecording();
    void armTrack(int trackId, bool armed);
    void enableMonitoring(int trackId, bool monitor);
    
    // Offline Export API
    bool renderOffline(const std::string& path, double startBeat, double endBeat, int format);
    void setExportConfig(int sampleRate, int bitDepth, int quality);
    void setExportGraphCallback(std::function<void(float)> cb) { mExportProgressCb = cb; }
    bool exportMidiFile(const std::string& path, double bpm);
    
    class NativePerformanceEngine* getPerformanceEngine() const { return mPerformanceEngine; }
    class NativePluginRackEngine* getPluginRackEngine() const { return mPluginRackEngine; }
    
    void createTestSequence();
    void clearClips();
    void beginClipSync();
    void commitClipSync();
    void addMidiClip(int trackId, double startBeat, double endBeat, const std::vector<float>& notesData);
    void addAudioClip(int trackId, const std::string& path, int fd, double startBeat, double durationBeats, double sourceStartBeat, double fadeInBeats, double fadeOutBeats);
    double getPlayheadPosition() const;
    std::vector<float> getTrackLevels() const;
    std::vector<float> getMasteringAnalysis() const;
    
    std::vector<float> getPluginAnalysis(int trackId, int fxIndex, bool isOutput) const;
    std::vector<float> getTrackAnalysis(int trackId) const;

    void updateMasteringPreset(float limiterCeiling, float eqLow, float eqHigh, float stereoWidth, float saturation);
    
    // Sampler Engine API
    void loadSample(int trackId, const std::string& path, int fd = -1);
    void triggerSample(int trackId, float pitchOffset, float velocity);
    void setSamplePitch(int trackId, float pitch);
    void setLoopMode(int trackId, bool loop);
    void setTimestretch(int trackId, bool enabled, float ratio);
    void setDrumChopMode(int trackId, bool enabled);

    // Automation Engine API
    void setAutomationPoint(int trackId, int paramTarget, double beatPos, float value, float tension);
    void removeAutomationPoint(int trackId, int paramTarget, double beatPos);

    double getLatency() const;
    float getCpuLoad() const;
    int32_t getSampleRate() const;
    int getUnderruns() const;
    int getSpikeCount() const;
    int getAudioApi() const;
    bool isMmap() const;
    int getBufferSizeInFrames() const;

    // Device Management
    void setInputDeviceId(int deviceId);
    void setOutputDeviceId(int deviceId);
    void setSampleRate(int sampleRate);
    void setAudioApi(int api);
    
    int getInputDeviceId() const { return mInputDeviceId; }
    int getOutputDeviceId() const { return mOutputDeviceId; }

    // Performance Settings
    void setLatencyMode(int mode);
    void setBufferSize(int size);
    void setPolyphonyLimit(int limit);
    void setSmartVoiceSleeping(bool enable);
    void setDspQuality(int quality);

    // Called by Input Callback
    void processInputAudio(const float* data, int32_t numFrames);

    // Performance API
    void setQuantization(double beats);
    void launchClip(int trackId, int clipId);
    void stopTrack(int trackId);
    void stopAllClips();
    void setPerformanceXY(float x, float y);

private:
    std::shared_ptr<oboe::AudioStream> mStream;
    std::shared_ptr<oboe::AudioStream> mInputStream;
    std::shared_ptr<AudioEngineCallback> mCallback;
    std::shared_ptr<AudioInputCallback> mInputCallback;
    mutable std::mutex mStreamMutex;
    
    int mExportSampleRate = 48000;
    int mExportBitDepth = 16;
    int mExportQuality = 100;
    std::function<void(float)> mExportProgressCb;
    
    int mLatencyMode = 1; // 1 = Balanced
    int mFramesPerBurst = 256;
    int mPolyphonyLimit = 16;
    bool mSmartVoiceSleeping = true;
    int mDspQuality = 1; // 1 = Balanced

    int mInputDeviceId = 0; // oboe::kUnspecified
    int mOutputDeviceId = 0; // oboe::kUnspecified
    int mSampleRate = 48000;
    int mAudioApi = 0; // Unspecified

    class NativePerformanceEngine* mPerformanceEngine = nullptr;
    class NativePluginRackEngine* mPluginRackEngine = nullptr;
    
    std::unique_ptr<MidiDeviceManager> mMidiDeviceManager;
    std::unique_ptr<MidiLearnEngine> mMidiLearnEngine;
    std::unique_ptr<MidiClockEngine> mMidiClockEngine;

    bool mIsSyncing = false;
    std::mutex mSyncMutex;
    std::vector<std::shared_ptr<class MidiClip>> mSyncMidiClips;
    std::map<int, std::vector<std::shared_ptr<class AudioRegion>>> mSyncAudioRegions;
};
