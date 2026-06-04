#pragma once
#include "FxNode.h"
#include <atomic>

class ExciterNode : public FxNode {
public:
    ExciterNode();
    void prepare(int32_t sampleRate, int32_t bufferSize) override;
    void process(float* left, float* right, int32_t frames, DspContext& context) override;
    void setParameter(int index, float value) override; // 0=Drive, 1=Freq, 2=Mix, 3=Mode (0=Warm, 1=Tube, 2=Tape)
    float getParameter(int index) override;

private:
    float mSampleRate = 48000.0f;
    std::atomic<float> mDrive{0.0f}; // dB
    std::atomic<float> mFreq{3000.0f}; // Hz
    std::atomic<float> mMix{0.5f}; // 0.0 to 1.0
    std::atomic<float> mMode{0.0f}; // 0..2

    class BiquadFilter* mHpL;
    class BiquadFilter* mHpR;
};
