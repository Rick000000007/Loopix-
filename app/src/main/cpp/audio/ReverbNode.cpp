#include "ReverbNode.h"
#include "Utils.h"

void CombFilter::prepare(int maxSamples) {
    mBuffer.assign(maxSamples + 1, 0.0f);
    mIndex = 0;
    mStore = 0.0f;
}

float CombFilter::process(float input) {
    if (mBuffer.empty()) return 0.0f;
    float output = mBuffer[mIndex];
    mStore = (output * (1.0f - mDamp)) + (mStore * mDamp);
    mBuffer[mIndex] = Utils::preventDenormal(input + mStore * mFeedback);
    mIndex++;
    if (mIndex >= mBuffer.size()) mIndex = 0;
    return output;
}

void AllpassFilter::prepare(int maxSamples) {
    mBuffer.assign(maxSamples + 1, 0.0f);
    mIndex = 0;
}

float AllpassFilter::process(float input) {
    if (mBuffer.empty()) return 0.0f;
    float bufOut = mBuffer[mIndex];
    float output = -input + bufOut;
    mBuffer[mIndex] = Utils::preventDenormal(input + bufOut * mFeedback);
    mIndex++;
    if (mIndex >= mBuffer.size()) mIndex = 0;
    return output;
}

ReverbNode::ReverbNode() : FxNode(FxType::Reverb) {}

void ReverbNode::prepare(int32_t sampleRate, int32_t bufferSize) {
    mSampleRate = (float)sampleRate;
    if (mSampleRate < 1000.0f) mSampleRate = 48000.0f; // safety
    
    float sRScale = mSampleRate / 44100.0f;

    int combLengths[numCombs] = {1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617};
    int allpassLengths[numAllpasses] = {225, 341, 441, 556};
    int stereoSpread = 23;

    for (int i = 0; i < numCombs; ++i) {
        mCombsL[i].prepare(combLengths[i] * sRScale);
        mCombsR[i].prepare((combLengths[i] + stereoSpread) * sRScale);
    }

    for (int i = 0; i < numAllpasses; ++i) {
        mAllpassesL[i].prepare(allpassLengths[i] * sRScale);
        mAllpassesR[i].prepare((allpassLengths[i] + stereoSpread) * sRScale);
        mAllpassesL[i].setFeedback(0.5f);
        mAllpassesR[i].setFeedback(0.5f);
    }
}

void ReverbNode::setParameter(int index, float value) {
    if (index == 0) mRoomSize.store(value);
    else if (index == 1) mDamping.store(value);
    else if (index == 2) mMix.store(value);
    else if (index == 3) mWidth.store(value); // optional
}

void ReverbNode::process(float* left, float* right, int32_t frames, DspContext& context) {
    if (isBypassed()) return;
    
    if (checkIdleBypass(left, right, frames, context)) return;

    float rs = std::clamp((mRoomSize.load() * 0.28f) + 0.7f, 0.0f, 0.98f);
    float damp = mDamping.load() * 0.4f;
    
    for (int i = 0; i < numCombs; ++i) {
        mCombsL[i].setFeedback(rs);
        mCombsR[i].setFeedback(rs);
        mCombsL[i].setDamping(damp);
        mCombsR[i].setDamping(damp);
    }

    float mix = mMix.load();
    float width = mWidth.load();
    float wet1 = mix * (width / 2.0f + 0.5f);
    float wet2 = mix * ((1.0f - width) / 2.0f);
    float dry = 1.0f - mix;

    if (mCombsL[0].getBufferSize() == 0) return; // not prepared
    
    for (int i = 0; i < frames; ++i) {
        float inL = left[i] * 0.015f;
        float inR = right[i] * 0.015f;
        
        float outL = 0.0f;
        float outR = 0.0f;

        for (int c = 0; c < numCombs; ++c) {
            outL += mCombsL[c].process(inL);
            outR += mCombsR[c].process(inR);
        }

        for (int a = 0; a < numAllpasses; ++a) {
            outL = mAllpassesL[a].process(outL);
            outR = mAllpassesR[a].process(outR);
        }

        left[i] = Utils::preventDenormal(left[i] * dry + outL * wet1 + outR * wet2);
        right[i] = Utils::preventDenormal(right[i] * dry + outR * wet1 + outL * wet2);
    }
    
    updateTailRMS(left, right, frames);
}
