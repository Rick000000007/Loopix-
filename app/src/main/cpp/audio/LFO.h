#pragma once
#include <cstdint>
#include <cmath>
#include <cstdlib>

struct LfoParameters {
    float rate = 5.0f;
    float depth = 1.0f;          
    int waveform = 0;            // 0: Sine, 1: Tri, 2: SawUp, 3: SawDown, 4: Square, 5: Random, 6: S&H
    bool sync = false;
    int syncRate = 4;            // 0: 1/64, 1: 1/32, 2: 1/16, 3: 1/8, 4: 1/4, 5: 1/2, 6: 1Bar, 7: 2Bars, 8: 4Bars
    float phaseOffset = 0.0f;    
    int retriggerMode = 0;       // 0: Retrigger, 1: Free Running, 2: Legato
    float fadeInTime = 0.0f;
    bool bipolar = true;
};

class LFO {
public:
    void prepare(float sampleRate);
    void setParameters(const LfoParameters& params);
    void setTempo(float bpm);
    void trigger(bool isLegato);
    float process();
    float getPhase() const { return mPhase; }
    void setPhase(float phase) { mPhase = phase; }
    void syncToGlobal(const LFO& globalLfo);
    float getLastValue() const { return mLastValue; }

private:
    float mSampleRate = 48000.0f;
    float mBpm = 120.0f;
    float mPhase = 0.0f;
    float mActualRate = 0.0f; 
    float mCurrentFade = 1.0f;
    float mSampleAndHoldValue = 0.0f;
    float mPreviousRandomValue = 0.0f;
    float mNextRandomValue = 0.0f;
    float mLastValue = 0.0f;
    LfoParameters mParams;

    void updateRate();
    float generateRandom();
};
