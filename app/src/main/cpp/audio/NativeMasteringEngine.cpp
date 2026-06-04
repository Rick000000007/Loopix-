#include "NativeMasteringEngine.h"

NativeMasteringEngine::NativeMasteringEngine(int sampleRate) : mSampleRate(sampleRate) {
    mMultiband = std::make_unique<MultibandNode>();
    mMultiband->prepare(sampleRate, 256);
    mStereoImage = std::make_unique<StereoImagingEngine>();
    mLimiter = std::make_unique<BrickwallLimiter>(sampleRate);
    
    mFftAnalyzer = std::make_unique<FFTAnalysisEngine>();
    mLufsMeter = std::make_unique<LUFSMeter>(sampleRate);
    mPhaseAnalyzer = std::make_unique<PhaseCorrelationAnalyzer>();
}

NativeMasteringEngine::~NativeMasteringEngine() {}

void NativeMasteringEngine::processBlock(float* left, float* right, int frames) {
    // 1. Multiband compression
    DspContext dummyCtx;
    mMultiband->process(left, right, frames, dummyCtx);
    
    // 2. Stereo Imaging
    for (int i = 0; i < frames; ++i) {
        mStereoImage->process(left[i], right[i]);
    }
    
    // 3. Brickwall limiting
    mLimiter->processBlock(left, right, frames);
    
    // 4. Analysis
    for (int i = 0; i < frames; ++i) {
        float l = left[i];
        float r = right[i];
        float mono = (l + r) * 0.5f;
        
        mFftAnalyzer->process(mono);
        mLufsMeter->process(l, r);
        mPhaseAnalyzer->process(l, r);
    }
}

std::vector<float> NativeMasteringEngine::getSpectrum() {
    return mFftAnalyzer->getSpectrum();
}

float NativeMasteringEngine::getMomentaryLUFS() const {
    return mLufsMeter->getMomentaryLUFS();
}

float NativeMasteringEngine::getShortTermLUFS() const {
    return mLufsMeter->getShortTermLUFS();
}

float NativeMasteringEngine::getIntegratedLUFS() const {
    return mLufsMeter->getIntegratedLUFS();
}

float NativeMasteringEngine::getPhaseCorrelation() const {
    return mPhaseAnalyzer->getCorrelation();
}

void NativeMasteringEngine::setStereoWidth(float width) {
    mStereoImage->setWidth(width);
}

void NativeMasteringEngine::setLimiterCeiling(float ceilingDb) {
    mLimiter->setCeiling(ceilingDb);
}

void NativeMasteringEngine::setLimiterThreshold(float thresholdDb) {
    mLimiter->setThreshold(thresholdDb);
}
