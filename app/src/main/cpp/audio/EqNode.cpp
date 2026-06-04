#include "EqNode.h"
#include "Utils.h"
#include <cmath>

EqNode::EqNode() : FxNode(FxType::Eq) {
    // Default presets for the 8 bands
    float freqs[8] = { 60.0f, 150.0f, 400.0f, 1000.0f, 2500.0f, 6000.0f, 10000.0f, 15000.0f };
    int types[8] = { 1, 4, 3, 3, 3, 3, 5, 0 }; // HP, LS, Peak, Peak, Peak, Peak, HS, LP
    for (int i=0; i<8; i++) {
        mBands[i].freq.store(freqs[i]);
        mBands[i].type.store(types[i]);
        if (i == 3 || i == 4) mBands[i].enabled.store(true); // Basic init
    }
}

void EqNode::prepare(int32_t sampleRate, int32_t bufferSize) {
    mSampleRate = (float)sampleRate;
    for (int i=0; i<8; i++) {
        mBands[i].filterL.prepare(mSampleRate);
        mBands[i].filterR.prepare(mSampleRate);
    }
}

void EqNode::setParameter(int index, float value) {
    int bandIdx = index / 6;
    int paramIdx = index % 6;
    if (bandIdx >= 8) return;
    
    switch (paramIdx) {
        case 0: mBands[bandIdx].enabled.store(value > 0.5f); break;
        case 1: mBands[bandIdx].type.store((int)value); break;
        case 2: mBands[bandIdx].freq.store(value); break;
        case 3: mBands[bandIdx].gain.store(value); break;
        case 4: mBands[bandIdx].q.store(value); break;
        case 5: mBands[bandIdx].solo.store(value > 0.5f); break;
    }
}

float EqNode::getParameter(int index) {
    int bandIdx = index / 6;
    int paramIdx = index % 6;
    if (bandIdx >= 8) return 0.0f;
    
    switch (paramIdx) {
        case 0: return mBands[bandIdx].enabled.load() ? 1.0f : 0.0f;
        case 1: return (float)mBands[bandIdx].type.load();
        case 2: return mBands[bandIdx].freq.load();
        case 3: return mBands[bandIdx].gain.load();
        case 4: return mBands[bandIdx].q.load();
        case 5: return mBands[bandIdx].solo.load() ? 1.0f : 0.0f;
    }
    return 0.0f;
}

void EqNode::process(float* left, float* right, int32_t frames, DspContext& context) {
    if (isBypassed()) return;

    bool anySolo = false;
    for (int b=0; b<8; b++) {
        if (mBands[b].solo.load() && mBands[b].enabled.load()) {
            anySolo = true;
            break;
        }
    }

    for (int b=0; b<8; b++) {
        if (!mBands[b].enabled.load() || (anySolo && !mBands[b].solo.load())) continue;
        
        FilterType type = static_cast<FilterType>(mBands[b].type.load());
        float freq = mBands[b].freq.load();
        float q = std::fmax(0.1f, mBands[b].q.load());
        float gain = mBands[b].gain.load();
        
        mBands[b].filterL.setParameters(type, freq, q, gain);
        mBands[b].filterR.setParameters(type, freq, q, gain);
        
        for (int i = 0; i < frames; ++i) {
            left[i] = mBands[b].filterL.process(left[i]);
            right[i] = mBands[b].filterR.process(right[i]);
        }
    }
}
