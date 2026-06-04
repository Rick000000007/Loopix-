#include "MultibandNode.h"
#include "BiquadFilter.h"
#include "Utils.h"
#include <cmath>

// ---- CompressorBandEngine ----

void CompressorBandEngine::prepare(float sampleRate) {
    mSampleRate = sampleRate;
    mEnv = 0.0f;
}

void CompressorBandEngine::setParameters(float thresh, float ratio, float att, float rel, float makeup, bool bypass, bool solo) {
    mThresh = thresh;
    mRatio = ratio;
    mAtt = att;
    mRel = rel;
    mMakeup = std::pow(10.0f, makeup / 20.0f);
    mBypass = bypass;
    mSolo = solo;
}

void CompressorBandEngine::process(float& left, float& right) {
    if (mBypass) {
        mCurrentGainReduction = 1.0f;
        left *= mMakeup;
        right *= mMakeup;
        return;
    }
    
    float attCoef = std::exp(-1.0f / (mAtt * mSampleRate));
    float relCoef = std::exp(-1.0f / (mRel * mSampleRate));
    float maxEnv = std::fmax(std::fabs(left), std::fabs(right));
    
    if (maxEnv > mEnv) mEnv = attCoef * mEnv + (1.0f - attCoef) * maxEnv;
    else mEnv = relCoef * mEnv + (1.0f - relCoef) * maxEnv;
    
    mEnv = Utils::preventDenormal(mEnv);
    float envDb = 20.0f * std::log10(std::fmax(mEnv, 1e-5f));
    float gain = 1.0f;
    
    if (envDb > mThresh) {
        float overDb = envDb - mThresh;
        float targetDb = mThresh + overDb / mRatio;
        gain = std::pow(10.0f, (targetDb - envDb) / 20.0f);
    }
    
    mCurrentGainReduction = gain;
    left = Utils::preventDenormal(left * gain * mMakeup);
    right = Utils::preventDenormal(right * gain * mMakeup);
}


// ---- LinkwitzRileyCrossover ----

LinkwitzRileyCrossover::LinkwitzRileyCrossover() {
    mLowPass1L = new BiquadFilter();
    mLowPass2L = new BiquadFilter();
    mHighPass1L = new BiquadFilter();
    mHighPass2L = new BiquadFilter();
    mLowPass1R = new BiquadFilter();
    mLowPass2R = new BiquadFilter();
    mHighPass1R = new BiquadFilter();
    mHighPass2R = new BiquadFilter();
}

LinkwitzRileyCrossover::~LinkwitzRileyCrossover() {
    delete mLowPass1L; delete mLowPass2L; delete mHighPass1L; delete mHighPass2L;
    delete mLowPass1R; delete mLowPass2R; delete mHighPass1R; delete mHighPass2R;
}

void LinkwitzRileyCrossover::prepare(float sampleRate) {
    mLowPass1L->prepare(sampleRate); mLowPass2L->prepare(sampleRate);
    mHighPass1L->prepare(sampleRate); mHighPass2L->prepare(sampleRate);
    mLowPass1R->prepare(sampleRate); mLowPass2R->prepare(sampleRate);
    mHighPass1R->prepare(sampleRate); mHighPass2R->prepare(sampleRate);
}

void LinkwitzRileyCrossover::setFrequency(float freq) {
    mLowPass1L->setParameters(FilterType::Lowpass, freq, 0.7071f);
    mLowPass2L->setParameters(FilterType::Lowpass, freq, 0.7071f);
    mHighPass1L->setParameters(FilterType::Highpass, freq, 0.7071f);
    mHighPass2L->setParameters(FilterType::Highpass, freq, 0.7071f);
    mLowPass1R->setParameters(FilterType::Lowpass, freq, 0.7071f);
    mLowPass2R->setParameters(FilterType::Lowpass, freq, 0.7071f);
    mHighPass1R->setParameters(FilterType::Highpass, freq, 0.7071f);
    mHighPass2R->setParameters(FilterType::Highpass, freq, 0.7071f);
}

void LinkwitzRileyCrossover::process(float inL, float inR, float& lowL, float& lowR, float& highL, float& highR) {
    lowL = mLowPass2L->process(Utils::preventDenormal(mLowPass1L->process(inL)));
    lowR = mLowPass2R->process(Utils::preventDenormal(mLowPass1R->process(inR)));
    
    // Phase inversion needed for summing LR4
    highL = -mHighPass2L->process(Utils::preventDenormal(mHighPass1L->process(inL)));
    highR = -mHighPass2R->process(Utils::preventDenormal(mHighPass1R->process(inR)));
}


// ---- MultibandNode ----

MultibandNode::MultibandNode() : FxNode(FxType::Compressor) {
    mCross1 = new LinkwitzRileyCrossover();
    mCross2 = new LinkwitzRileyCrossover();
    mCross3 = new LinkwitzRileyCrossover();
    
    mFreqs[0].store(200.0f);
    mFreqs[1].store(1000.0f);
    mFreqs[2].store(5000.0f);
    
    for (int i=0; i<4; i++) {
        mBandParams[i][0].store(-20.0f); // thresh
        mBandParams[i][1].store(4.0f);   // ratio
        mBandParams[i][2].store(0.01f);  // att
        mBandParams[i][3].store(0.1f);   // rel
        mBandParams[i][4].store(0.0f);   // makeup
        mBandParams[i][5].store(0.0f);   // solo
        mBandParams[i][6].store(0.0f);   // bypass
    }
}

MultibandNode::~MultibandNode() {
    delete mCross1; delete mCross2; delete mCross3;
}

void MultibandNode::prepare(int32_t sampleRate, int32_t bufferSize) {
    mCross1->prepare(sampleRate);
    mCross2->prepare(sampleRate);
    mCross3->prepare(sampleRate);
    for (int i=0; i<4; i++) mBands[i].prepare(sampleRate);
}

void MultibandNode::setParameter(int index, float value) {
    if (index < 3) {
        mFreqs[index].store(value);
    } else {
        int bandIndex = (index - 3) / 7;
        int paramIndex = (index - 3) % 7;
        if (bandIndex < 4) mBandParams[bandIndex][paramIndex].store(value);
    }
}

float MultibandNode::getParameter(int index) {
    if (index < 3) return mFreqs[index].load();
    
    // gain reduction indices: 31, 32, 33, 34
    if (index >= 31 && index <= 34) return mBands[index-31].getGainReduction();
    
    int bandIndex = (index - 3) / 7;
    int paramIndex = (index - 3) % 7;
    if (bandIndex < 4) return mBandParams[bandIndex][paramIndex].load();
    return 0.0f;
}

void MultibandNode::process(float* left, float* right, int32_t frames, DspContext& context) {
    if (isBypassed()) return;
    
    mCross1->setFrequency(mFreqs[0].load());
    mCross2->setFrequency(mFreqs[1].load());
    mCross3->setFrequency(mFreqs[2].load());
    
    for (int b=0; b<4; b++) {
        mBands[b].setParameters(
            mBandParams[b][0].load(),
            mBandParams[b][1].load(),
            mBandParams[b][2].load(),
            mBandParams[b][3].load(),
            mBandParams[b][4].load(),
            mBandParams[b][6].load() > 0.5f,
            mBandParams[b][5].load() > 0.5f
        );
    }
    
    bool anySolo = false;
    for (int b=0; b<4; b++) if (mBands[b].isSolo()) anySolo = true;
    
    for (int i=0; i<frames; i++) {
        float inL = left[i], inR = right[i];
        
        float lowL, lowR, highCrossL, highCrossR;
        mCross1->process(inL, inR, lowL, lowR, highCrossL, highCrossR);
        
        float lowMidL, lowMidR, highCross2L, highCross2R;
        mCross2->process(highCrossL, highCrossR, lowMidL, lowMidR, highCross2L, highCross2R);
        
        float highMidL, highMidR, highL, highR;
        mCross3->process(highCross2L, highCross2R, highMidL, highMidR, highL, highR);
        
        mBands[0].process(lowL, lowR);
        mBands[1].process(lowMidL, lowMidR);
        mBands[2].process(highMidL, highMidR);
        mBands[3].process(highL, highR);
        
        if (anySolo) {
            left[i] = Utils::preventDenormal((mBands[0].isSolo() ? lowL : 0.0f) + (mBands[1].isSolo() ? lowMidL : 0.0f) + (mBands[2].isSolo() ? highMidL : 0.0f) + (mBands[3].isSolo() ? highL : 0.0f));
            right[i] = Utils::preventDenormal((mBands[0].isSolo() ? lowR : 0.0f) + (mBands[1].isSolo() ? lowMidR : 0.0f) + (mBands[2].isSolo() ? highMidR : 0.0f) + (mBands[3].isSolo() ? highR : 0.0f));
        } else {
            left[i] = Utils::preventDenormal(lowL + lowMidL + highMidL + highL);
            right[i] = Utils::preventDenormal(lowR + lowMidR + highMidR + highR);
        }
    }
}
