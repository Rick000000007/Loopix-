#pragma once

#include "DspNode.h"
#include "Voice.h"
#include "SynthPatch.h"
#include "LFO.h"
#include "FxNode.h"
#include "FFTAnalysisEngine.h"
#include <vector>
#include <memory>
#include <mutex>
#include <array>

class DistortionNode;
class DelayNode;
class ReverbNode;

// Visual State Struct to pass to JNI
struct SynthVisualState {
    float oscALevel = 0.0f;
    float oscBLevel = 0.0f;
    float subLevel = 0.0f;
    float noiseLevel = 0.0f;
    float ampEnvLevel = 0.0f;
    float filterEnvLevel = 0.0f;
    float modEnvLevel = 0.0f;
    float lfo1Value = 0.0f;
    float lfo2Value = 0.0f;
    float lfo3Value = 0.0f;
    float lfo4Value = 0.0f;
    int activeVoices = 0;
    std::vector<float> spectrum;
    std::array<float, 512> oscilloscope = {0.0f};
    int oscWriteIdx = 0;
};

class SynthChorus {
public:
    void prepare(float sampleRate) {
        mSampleRate = sampleRate;
        bufferL.resize(2048, 0.0f);
        bufferR.resize(2048, 0.0f);
        writeIdx = 0;
        lfoPhase = 0.0f;
    }

    void process(float& left, float& right, float wetMix, float rateHz, float depthSamples = 30.0f) {
        if (wetMix <= 0.01f) return;
        bufferL[writeIdx] = left;
        bufferR[writeIdx] = right;

        lfoPhase += rateHz / mSampleRate;
        if (lfoPhase >= 1.0f) lfoPhase -= 1.0f;

        float wave = std::sin(lfoPhase * 2.0f * M_PI);
        int maxDelay = 2048;
        
        float baseDelay = mSampleRate * 0.015f;
        if (baseDelay > maxDelay / 2.0f) baseDelay = maxDelay / 2.0f;
        float delayL = baseDelay + wave * depthSamples;
        float delayR = baseDelay - wave * depthSamples;
        if (std::isnan(delayL) || std::isinf(delayL)) delayL = baseDelay;
        if (std::isnan(delayR) || std::isinf(delayR)) delayR = baseDelay;

        int readIdxL = (writeIdx - (int)delayL) % maxDelay;
        if (readIdxL < 0) readIdxL += maxDelay;
        int readIdxR = (writeIdx - (int)delayR) % maxDelay;
        if (readIdxR < 0) readIdxR += maxDelay;

        float wetL = bufferL[readIdxL];
        float wetR = bufferR[readIdxR];

        writeIdx = (writeIdx + 1) % maxDelay;

        left = left * (1.0f - wetMix) + wetL * wetMix;
        right = right * (1.0f - wetMix) + wetR * wetMix;
    }

private:
    float mSampleRate = 48000.0f;
    std::vector<float> bufferL;
    std::vector<float> bufferR;
    int writeIdx = 0;
    float lfoPhase = 0.0f;
};

class SynthNode : public DspNode {
public:
    SynthNode();
    ~SynthNode() override;
    void prepare(int32_t sampleRate, int32_t bufferSize) override;
    void process(float* __restrict left, float* __restrict right, int32_t frames, DspContext& context) override;
    void processMidi(const MidiEvent& event) override;
    void processEvent(const AudioEvent& event) override;
    void reset() override;

    SynthVisualState getVisualState();

protected:
    void handleNoteOn(int note, float velocity, int channel);
    void handleNoteOff(int note, int channel);

    std::vector<Voice> mVoices;
    SynthPatch mPatch;
    LFO mGlobalLfos[4];

    std::vector<std::unique_ptr<FxNode>> mStudioFxRack;

    std::vector<float> mTmpL;
    std::vector<float> mTmpR;

    std::unique_ptr<FFTAnalysisEngine> mFftAnalyzer;
    
    uint64_t mNoteOnCounter = 0;
    std::atomic<int> mStealCount{0};
    float mPolyGainSmoothed = 1.0f;
    std::atomic<int> mRetriggerCount{0};
    std::atomic<int> mReuseCount{0};

    std::mutex mVisMutex;
    SynthVisualState mVisState;
};
