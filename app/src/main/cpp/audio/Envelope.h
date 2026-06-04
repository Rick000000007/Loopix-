#pragma once
#include <vector>
#include <cmath>
#include <algorithm>

enum class EnvCurveType {
    Linear = 0,
    Exponential = 1,
    Logarithmic = 2,
    Bezier = 3
};

enum class EnvLoopMode {
    NoLoop = 0,
    ForwardLoop = 1,
    PingPongLoop = 2
};

enum class EnvTriggerMode {
    Normal = 0,
    Retrigger = 1,
    Legato = 2,
    OneShot = 3,
    FreeRunning = 4
};

struct EnvStage {
    float startLevel = 0.0f;
    float targetLevel = 1.0f;
    float duration = 0.0f; 
    int syncType = 0; 
    EnvCurveType curve = EnvCurveType::Exponential;
    float tension = 0.5f; 
};

struct MSEGParameters {
    int mode = 0; // 0=Legacy ADSR, 1=Advanced MSEG
    int loopMode = 0;
    int triggerMode = 0;
    int numStages = 4;
    int loopStart = 1;
    int loopEnd = 2;
    int sustainStage = 2;
    int releaseStage = 3;
    
    // Up to 8 stages 
    float stageTarget[8] = {1.0f, 0.7f, 0.7f, 0.0f};
    float stageDuration[8] = {0.01f, 0.15f, 0.0f, 0.3f};
    int stageCurve[8] = {1, 1, 1, 1}; // 1 = Exponential
    float stageTension[8] = {0.5f, 0.5f, 0.5f, 0.5f};
    int stageSync[8] = {0, 0, 0, 0};
};

class Envelope {
public:
    void prepare(float sampleRate);
    void setTempo(float tempo);
    
    // Configures from either Legacy ADSR values OR advanced MSEG parameters
    void setLegacyADSR(float a, float d, float s, float r);
    void setParameters(float a, float d, float s, float r) { setLegacyADSR(a, d, s, r); }
    void setMSEGParameters(const MSEGParameters& params);
    
    void trigger(bool isLegato = false);
    void release();
    void kill();
    
    float process();
    bool isActive() const;
    bool isReleasing() const { return mIsReleasing; }
    float getValue() const;

private:
    float mSampleRate = 48000.0f;
    float mTempo = 120.0f;
    float mValue = 0.0f;
    
    EnvStage mStages[16];
    int mNumStages = 0;
    int mCurrentStage = -1;
    float mStagePhaseSamples = 0.0f; 
    float mStageDurationSamples = 1.0f;
    float mStageStartValue = 0.0f;
    bool mIsReleasing = false;
    
    int mSustainStage = 2;
    int mReleaseStage = 3;

    EnvLoopMode mLoopMode = EnvLoopMode::NoLoop;
    int mLoopStart = 0;
    int mLoopEnd = 0;
    bool mPingPongForward = true;
    
    EnvTriggerMode mTriggerMode = EnvTriggerMode::Normal;
    int mMode = 0; // 0=Legacy, 1=Advanced
    
    // Legacy mapping support
    float mLastAttack = -1.0f;
    float mLastDecay = -1.0f;
    float mLastSustain = -1.0f;
    float mLastRelease = -1.0f;

    void advanceStage();
    void buildLegacyADSR(float a, float d, float s, float r);
    float getSamplesForDuration(float duration, int syncType);
    float evaluateCurve(float start, float end, float t, EnvCurveType curve, float tension);
};
