#include "DynamicEqNode.h"
#include "BiquadFilter.h"
#include "Utils.h"
#include <cmath>

DynamicEqBand::DynamicEqBand() {
    mFilterL = new BiquadFilter();
    mFilterR = new BiquadFilter();
    mDetectFilterL = new BiquadFilter();
    mDetectFilterR = new BiquadFilter();
}

void DynamicEqBand::prepare(float sampleRate) {
    mSampleRate = sampleRate;
    mFilterL->prepare(sampleRate);
    mFilterR->prepare(sampleRate);
    mDetectFilterL->prepare(sampleRate);
    mDetectFilterR->prepare(sampleRate);
    mEnv = 0.0f;
}

void DynamicEqBand::setParameters(int type, float freq, float q, float gain, float thresh, float ratio, float att, float rel) {
    mType = type;
    mFreq = freq;
    mQ = q;
    mGain = gain;
    mThresh = thresh;
    mRatio = ratio;
    mAtt = att;
    mRel = rel;
}

void DynamicEqBand::process(float& left, float& right) {
    // 1. Filter the sidechain to detect only the band's frequency
    // Simplified detection using bandpass
    mDetectFilterL->setParameters(FilterType::Bandpass, mFreq, mQ);
    mDetectFilterR->setParameters(FilterType::Bandpass, mFreq, mQ);
    
    float scL = mDetectFilterL->process(left);
    float scR = mDetectFilterR->process(right);
    
    float attCoef = std::exp(-1.0f / (mAtt * mSampleRate));
    float relCoef = std::exp(-1.0f / (mRel * mSampleRate));
    
    float maxEnv = std::fmax(std::fabs(scL), std::fabs(scR));
    if (maxEnv > mEnv) {
        mEnv = attCoef * mEnv + (1.0f - attCoef) * maxEnv;
    } else {
        mEnv = relCoef * mEnv + (1.0f - relCoef) * maxEnv;
    }
    mEnv = Utils::preventDenormal(mEnv);
    
    float envDb = 20.0f * std::log10(std::fmax(mEnv, 1e-5f));
    float dynReduction = 0.0f;
    
    if (envDb > mThresh) {
        float overDb = envDb - mThresh;
        dynReduction = overDb - (overDb / mRatio);
        // dynReduction is a positive number indicating how much dB to reduce
    }
    
    mCurrentGainReduction = std::pow(10.0f, -dynReduction / 20.0f);
    
    // Apply EQ change
    float currentGain = mGain;
    if (mGain > 0.0f) { // If boosting, act as dynamic cut
        currentGain -= dynReduction;
        if (currentGain < 0.0f) currentGain = 0.0f;
    } else { // If cutting, act as dynamic boost
        currentGain += dynReduction; // Actually, dynamic reduction when cutting? Usually pushes further down.
        currentGain -= dynReduction; // Push further down
    }
    
    FilterType ftype = FilterType::Peaking;
    if (mType == 1) ftype = FilterType::LowShelf;
    else if (mType == 2) ftype = FilterType::HighShelf;
    
    mFilterL->setParameters(ftype, mFreq, mQ, currentGain);
    mFilterR->setParameters(ftype, mFreq, mQ, currentGain);
    
    left = Utils::preventDenormal(mFilterL->process(left));
    right = Utils::preventDenormal(mFilterR->process(right));
}

DynamicEqNode::DynamicEqNode() : FxNode(FxType::Eq) {
    for (int i=0; i<4; i++) {
        mBands[i] = new DynamicEqBand();
        mBandGain[i].store(0.0f);
        mBandFreq[i].store(1000.0f * (i+1));
        mBandQ[i].store(0.707f);
        mBandType[i].store(0.0f);
        mBandThresh[i].store(0.0f);
        mBandRatio[i].store(2.0f);
        mBandAttack[i].store(0.01f);
        mBandRelease[i].store(0.1f);
    }
}

DynamicEqNode::~DynamicEqNode() {
    for (int i=0; i<4; i++) delete mBands[i];
}

void DynamicEqNode::prepare(int32_t sampleRate, int32_t bufferSize) {
    for (int i=0; i<4; i++) mBands[i]->prepare((float)sampleRate);
}

void DynamicEqNode::setParameter(int index, float value) {
    int bandIdx = index / 8;
    int paramIdx = index % 8;
    if (bandIdx > 3) return;
    
    if (paramIdx == 0) mBandGain[bandIdx].store(value);
    else if (paramIdx == 1) mBandFreq[bandIdx].store(value);
    else if (paramIdx == 2) mBandQ[bandIdx].store(value);
    else if (paramIdx == 3) mBandType[bandIdx].store(value);
    else if (paramIdx == 4) mBandThresh[bandIdx].store(value);
    else if (paramIdx == 5) mBandRatio[bandIdx].store(value);
    else if (paramIdx == 6) mBandAttack[bandIdx].store(value);
    else if (paramIdx == 7) mBandRelease[bandIdx].store(value);
}

float DynamicEqNode::getParameter(int index) {
    int bandIdx = index / 8;
    int paramIdx = index % 8;
    
    // Special case for gain reduction meters (indices 32, 33, 34, 35)
    if (index >= 32 && index <= 35) {
        return mBands[index - 32]->getGainReduction();
    }
    
    if (bandIdx > 3) return 0.0f;
    
    if (paramIdx == 0) return mBandGain[bandIdx].load();
    else if (paramIdx == 1) return mBandFreq[bandIdx].load();
    else if (paramIdx == 2) return mBandQ[bandIdx].load();
    else if (paramIdx == 3) return mBandType[bandIdx].load();
    else if (paramIdx == 4) return mBandThresh[bandIdx].load();
    else if (paramIdx == 5) return mBandRatio[bandIdx].load();
    else if (paramIdx == 6) return mBandAttack[bandIdx].load();
    else if (paramIdx == 7) return mBandRelease[bandIdx].load();
    return 0.0f;
}

void DynamicEqNode::process(float* left, float* right, int32_t frames, DspContext& context) {
    if (isBypassed()) return;
    
    for (int b=0; b<4; b++) {
        mBands[b]->setParameters(
            (int)mBandType[b].load(),
            mBandFreq[b].load(),
            mBandQ[b].load(),
            mBandGain[b].load(),
            mBandThresh[b].load(),
            mBandRatio[b].load(),
            mBandAttack[b].load(),
            mBandRelease[b].load()
        );
    }
    
    for (int i=0; i<frames; i++) {
        float l = left[i], r = right[i];
        for (int b=0; b<4; b++) mBands[b]->process(l, r);
        left[i] = l;
        right[i] = r;
    }
}
