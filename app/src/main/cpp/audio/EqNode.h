#pragma once
#include "FxNode.h"
#include "BiquadFilter.h"
#include <atomic>

struct EqBand {
    std::atomic<float> freq{1000.0f};
    std::atomic<float> gain{0.0f};
    std::atomic<float> q{1.0f};
    std::atomic<int> type{3}; // 0:LP, 1:HP, 2:BP, 3:Peak, 4:LS, 5:HS, 6:Notch
    std::atomic<bool> enabled{false};
    std::atomic<bool> solo{false};
    
    BiquadFilter filterL;
    BiquadFilter filterR;
};

class EqNode : public FxNode {
public:
    EqNode();
    void prepare(int32_t sampleRate, int32_t bufferSize) override;
    void process(float* left, float* right, int32_t frames, DspContext& context) override;
    void setParameter(int index, float value) override;
    float getParameter(int index) override;

private:
    float mSampleRate = 48000.0f;
    EqBand mBands[8];
};
