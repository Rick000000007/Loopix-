#pragma once
#include <vector>
#include <cmath>
#include <algorithm>
#include <atomic>
#include "BiquadFilter.h"
#include "BrickwallLimiter.h"
#include "MultibandNode.h"
#include "StereoImagingEngine.h"
#include "FFTAnalysisEngine.h"
#include "LUFSMeter.h"
#include "PhaseCorrelationAnalyzer.h"

class MasterEqNode {
public:
    MasterEqNode() {}
    
    void process(float& left, float& right) {
        float ldb = mLowDb.load(std::memory_order_relaxed);
        float hdb = mHighDb.load(std::memory_order_relaxed);
        
        if (mCurrentLowDb != ldb) {
            mCurrentLowDb = ldb;
            mLowShelfL.setParameters(FilterType::LowShelf, 100.0f, 0.707f, mCurrentLowDb);
            mLowShelfR.setParameters(FilterType::LowShelf, 100.0f, 0.707f, mCurrentLowDb);
        }
        if (mCurrentHighDb != hdb) {
            mCurrentHighDb = hdb;
            mHighShelfL.setParameters(FilterType::HighShelf, 8000.0f, 0.707f, mCurrentHighDb);
            mHighShelfR.setParameters(FilterType::HighShelf, 8000.0f, 0.707f, mCurrentHighDb);
        }

        left = mLowShelfL.process(left);
        right = mLowShelfR.process(right);
        left = mHighShelfL.process(left);
        right = mHighShelfR.process(right);
    }

    void setLowGain(float db) { mLowDb.store(db, std::memory_order_relaxed); }
    void setHighGain(float db) { mHighDb.store(db, std::memory_order_relaxed); }
    
    void prepare(int sampleRate) {
        mLowShelfL.prepare(sampleRate);
        mLowShelfR.prepare(sampleRate);
        mHighShelfL.prepare(sampleRate);
        mHighShelfR.prepare(sampleRate);
        
        mLowShelfL.setParameters(FilterType::LowShelf, 100.0f, 0.707f, 0.0f);
        mLowShelfR.setParameters(FilterType::LowShelf, 100.0f, 0.707f, 0.0f);
        mHighShelfL.setParameters(FilterType::HighShelf, 8000.0f, 0.707f, 0.0f);
        mHighShelfR.setParameters(FilterType::HighShelf, 8000.0f, 0.707f, 0.0f);
    }
private:
    BiquadFilter mLowShelfL, mLowShelfR;
    BiquadFilter mHighShelfL, mHighShelfR;
    std::atomic<float> mLowDb{0.0f};
    std::atomic<float> mHighDb{0.0f};
    float mCurrentLowDb = 0.0f;
    float mCurrentHighDb = 0.0f;
};

class SaturationNode {
public:
    void process(float& left, float& right) {
        float amt = mAmount.load(std::memory_order_relaxed);
        if (amt < 0.01f) return;
        
        float drive = 1.0f + amt * 4.0f;
        left = std::tanh(left * drive) / drive;
        right = std::tanh(right * drive) / drive;
    }
    void setAmount(float amt) { mAmount.store(amt, std::memory_order_relaxed); }
private:
    std::atomic<float> mAmount{0.0f};
};

class MasteringChain {
public:
    MasteringChain() : mLimiter(48000), mLufsMeter(48000) {}
    
    void prepare(int sampleRate) {
        mEq.prepare(sampleRate);
        mMultiband.prepare(sampleRate, 256);
        mLimiter = BrickwallLimiter(sampleRate);
        mLufsMeter = LUFSMeter(sampleRate);
        mMasterFilterL.prepare(sampleRate);
        mMasterFilterR.prepare(sampleRate);
        setFilterTarget(1.0f, 0.0f); // Default open
    }

    void process(float& left, float& right) {
        mEq.process(left, right);
        
        // Single sample wrap for block-based tools
        float l = left;
        float r = right;
        DspContext dummyCtx;
        mMultiband.process(&l, &r, 1, dummyCtx);
        left = l; right = r;
        
        mSaturation.process(left, right);
        mImager.process(left, right);
        
        left = mMasterFilterL.process(left);
        right = mMasterFilterR.process(right);
        
        l = left; r = right;
        mLimiter.processBlock(&l, &r, 1);
        left = l; right = r;
        
        // Analysis
        float mono = (left + right) * 0.5f;
        mAnalyzer.process(mono);
        mLufsMeter.process(left, right);
        mPhaseAnalyzer.process(left, right);
        
        float peak = std::max(std::abs(left), std::abs(right));
        float currentPeak = mPeak.load(std::memory_order_relaxed);
        if (peak > currentPeak) {
            mPeak.store(peak, std::memory_order_relaxed);
        } else {
            mPeak.store(currentPeak * 0.9999f + peak * 0.0001f, std::memory_order_relaxed);
        }
    }
    
    void setFilterTarget(float cutoffNorm, float resNorm) {
        float cutoff = 20.0f * std::pow(1000.0f, cutoffNorm);
        float q = 0.707f + (resNorm * 10.0f);
        mMasterFilterL.setParameters(FilterType::Lowpass, cutoff, q);
        mMasterFilterR.setParameters(FilterType::Lowpass, cutoff, q);
    }
    
    // Engine parts
    BrickwallLimiter mLimiter;
    MultibandNode mMultiband;
    MasterEqNode mEq;
    StereoImagingEngine mImager;
    SaturationNode mSaturation;
    BiquadFilter mMasterFilterL, mMasterFilterR;
    
    FFTAnalysisEngine mAnalyzer;
    LUFSMeter mLufsMeter;
    PhaseCorrelationAnalyzer mPhaseAnalyzer;
    std::atomic<float> mPeak{0.0f};
};
