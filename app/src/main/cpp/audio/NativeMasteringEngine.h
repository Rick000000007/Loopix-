#pragma once

#include "FFTAnalysisEngine.h"
#include "LUFSMeter.h"
#include "PhaseCorrelationAnalyzer.h"
#include "StereoImagingEngine.h"
#include "BrickwallLimiter.h"
#include "MultibandNode.h"
#include <memory>

class NativeMasteringEngine {
public:
    NativeMasteringEngine(int sampleRate = 48000);
    ~NativeMasteringEngine();

    void processBlock(float* left, float* right, int frames);

    // Analyzers
    std::vector<float> getSpectrum();
    float getMomentaryLUFS() const;
    float getShortTermLUFS() const;
    float getIntegratedLUFS() const;
    float getPhaseCorrelation() const;

    // Controls
    void setStereoWidth(float width);
    void setLimiterCeiling(float ceilingDb);
    void setLimiterThreshold(float thresholdDb);

private:
    int mSampleRate;
    
    std::unique_ptr<MultibandNode> mMultiband;
    std::unique_ptr<StereoImagingEngine> mStereoImage;
    std::unique_ptr<BrickwallLimiter> mLimiter;

    std::unique_ptr<FFTAnalysisEngine> mFftAnalyzer;
    std::unique_ptr<LUFSMeter> mLufsMeter;
    std::unique_ptr<PhaseCorrelationAnalyzer> mPhaseAnalyzer;
};
