#include "Envelope.h"

#include "Utils.h"

void Envelope::prepare(float sampleRate) {
    mSampleRate = sampleRate;
    mTempo = 120.0f;
    mValue = 0.0f;
    mCurrentStage = -1;
    mIsReleasing = false;
}

void Envelope::setTempo(float tempo) {
    if (tempo > 20.0f && tempo < 300.0f) {
        mTempo = tempo;
    }
}

void Envelope::setLegacyADSR(float a, float d, float s, float r) {
    if (mMode != 0) return; // If we are in MSEG mode, don't overwrite with legacy params
    
    // Check if changed
    if (a == mLastAttack && d == mLastDecay && s == mLastSustain && r == mLastRelease) {
        return;
    }
    
    mLastAttack = a; mLastDecay = d; mLastSustain = s; mLastRelease = r;
    buildLegacyADSR(a, d, s, r);
}

void Envelope::buildLegacyADSR(float a, float d, float s, float r) {
    mNumStages = 4;

    a = std::max(a, 0.001f);
    d = std::max(d, 0.001f);
    s = std::clamp(s, 0.0f, 1.0f);
    r = std::max(r, 0.001f);

    // Stage 0: Attack
    mStages[0].targetLevel = 1.0f;
    mStages[0].duration = a;
    mStages[0].curve = EnvCurveType::Linear; 

    // Stage 1: Decay
    mStages[1].targetLevel = s;
    mStages[1].duration = d;
    mStages[1].curve = EnvCurveType::Exponential;

    // Stage 2: Sustain (Hold)
    mStages[2].targetLevel = s;
    mStages[2].duration = 0.0f; // Infinite
    mStages[2].curve = EnvCurveType::Linear;
    
    // Stage 3: Release
    mStages[3].targetLevel = 0.0f;
    mStages[3].duration = r;
    mStages[3].curve = EnvCurveType::Exponential;

    mSustainStage = 2;
    mReleaseStage = 3;
    mLoopMode = EnvLoopMode::NoLoop;
    mTriggerMode = EnvTriggerMode::Normal;
}

void Envelope::setMSEGParameters(const MSEGParameters& params) {
    mMode = params.mode;
    if (mMode == 0) return; 
    
    mLoopMode = static_cast<EnvLoopMode>(params.loopMode);
    mTriggerMode = static_cast<EnvTriggerMode>(params.triggerMode);
    mLoopStart = std::max(0, params.loopStart);
    mLoopEnd = std::max(0, std::min(params.loopEnd, params.numStages - 1));
    mSustainStage = params.sustainStage;
    mReleaseStage = params.releaseStage;
    
    mNumStages = std::clamp(params.numStages, 1, 8);
    
    for (int i = 0; i < mNumStages; ++i) {
        mStages[i].targetLevel = params.stageTarget[i];
        mStages[i].duration = params.stageDuration[i];
        mStages[i].curve = static_cast<EnvCurveType>(params.stageCurve[i]);
        mStages[i].tension = params.stageTension[i];
        mStages[i].syncType = params.stageSync[i];
    }
}

void Envelope::trigger(bool isLegato) {
    // If legato, and we are still active, keep going (or retrigger smoothly)
    if (isLegato && mTriggerMode == EnvTriggerMode::Legato && mCurrentStage != -1) {
        // Legato usually smooths transition, for now just stay where we are or restart stage 0 with current value
        mCurrentStage = 0;
        mStageStartValue = mValue;
        mStagePhaseSamples = 0.0f;
        mIsReleasing = false;
        mPingPongForward = true;
        if (mNumStages > 0) {
            mStageDurationSamples = getSamplesForDuration(mStages[0].duration, mStages[0].syncType);
        }
        return;
    }

    mCurrentStage = 0;
    // DO NOT hard reset to 0. Preserve mValue for smooth interpolation.
    mStageStartValue = mValue;
    mStagePhaseSamples = 0.0f;
    mIsReleasing = false;
    mPingPongForward = true;
    
    if (mNumStages == 0) {
        mCurrentStage = -1;
    } else {
        mStageDurationSamples = getSamplesForDuration(mStages[0].duration, mStages[0].syncType);
    }
}

void Envelope::release() {
    if (mTriggerMode == EnvTriggerMode::OneShot || mTriggerMode == EnvTriggerMode::FreeRunning) {
        // Ignore release
        return;
    }
    
    if (mCurrentStage != -1 && !mIsReleasing) {
        mIsReleasing = true;
        
        if (mReleaseStage >= 0 && mReleaseStage < mNumStages) {
            mCurrentStage = mReleaseStage;
            mStageStartValue = mValue;
            mStagePhaseSamples = 0.0f;
            mStageDurationSamples = getSamplesForDuration(mStages[mCurrentStage].duration, mStages[mCurrentStage].syncType);
            mPingPongForward = true;
        } else {
            // No release stage defined, kill it
            mCurrentStage = -1;
            mValue = 0.0f;
        }
    }
}

void Envelope::kill() {
    mCurrentStage = -1;
    mValue = 0.0f;
    mIsReleasing = false;
}

float Envelope::process() {
    if (mCurrentStage == -1 || mNumStages == 0) {
        mValue = 0.0f; // Force 0 if dead
        return 0.0f;
    }

    EnvStage& stage = mStages[mCurrentStage];
    
    // Check sustain
    if (!mIsReleasing && mCurrentStage == mSustainStage) {
        // We are sustaining. If we have a loop, we handle it instead.
        if (mLoopMode != EnvLoopMode::NoLoop && mLoopStart <= mLoopEnd && mCurrentStage >= mLoopStart && mCurrentStage <= mLoopEnd) {
            // It's part of a loop, so don't lock at sustain unless loop time is infinite
        } else {
            mValue = stage.targetLevel;
            return mValue;
        }
    }

    if (mStageDurationSamples <= 0.0f) {
        mValue = stage.targetLevel;
        advanceStage();
        return mValue;
    }

    mStagePhaseSamples += 1.0f;
    float t = mStagePhaseSamples / mStageDurationSamples;
    
    if (t >= 1.0f) {
        mValue = stage.targetLevel;
        advanceStage();
        // Return boundary value
    } else {
        mValue = evaluateCurve(mStageStartValue, stage.targetLevel, t, stage.curve, stage.tension);
    }

    mValue = Utils::preventDenormal(mValue);
    
    // Terminate voice if practically silent during release tail
    if (mIsReleasing && std::abs(mValue) < 1e-4f) {
        kill();
    }
    
    return mValue;
}

void Envelope::advanceStage() {
    if (mIsReleasing) {
        mCurrentStage++;
        if (mCurrentStage >= mNumStages) {
            mCurrentStage = -1; // Finished
        } else {
            mStageStartValue = mValue;
            mStagePhaseSamples = 0.0f;
            mStageDurationSamples = getSamplesForDuration(mStages[mCurrentStage].duration, mStages[mCurrentStage].syncType);
        }
        return;
    }

    // Handle Looping
    if (mLoopMode != EnvLoopMode::NoLoop && mCurrentStage == mLoopEnd && mPingPongForward) {
        if (mLoopMode == EnvLoopMode::ForwardLoop) {
            mCurrentStage = mLoopStart;
            mStageStartValue = mValue;
            mStagePhaseSamples = 0.0f;
            mStageDurationSamples = getSamplesForDuration(mStages[mCurrentStage].duration, mStages[mCurrentStage].syncType);
            return;
        } else if (mLoopMode == EnvLoopMode::PingPongLoop) {
            mPingPongForward = false;
            if (mCurrentStage > mLoopStart) {
                mCurrentStage--;
                mStageStartValue = mValue;
                mStagePhaseSamples = 0.0f;
                mStageDurationSamples = getSamplesForDuration(mStages[mCurrentStage].duration, mStages[mCurrentStage].syncType);
            } else {
                mPingPongForward = true;
                mCurrentStage++;
            }
            return;
        }
    }
    
    if (mLoopMode == EnvLoopMode::PingPongLoop && !mPingPongForward) {
        if (mCurrentStage == mLoopStart) {
            mPingPongForward = true;
            mCurrentStage++;
        } else {
            mCurrentStage--;
        }
        mStageStartValue = mValue;
        mStagePhaseSamples = 0.0f;
        mStageDurationSamples = getSamplesForDuration(mStages[mCurrentStage].duration, mStages[mCurrentStage].syncType);
        return;
    }

    // Normal forward progression
    mCurrentStage++;
    
    // If we hit sustain stage and not releasing, we stop advancing
    if (!mIsReleasing && mCurrentStage == mSustainStage && mLoopMode == EnvLoopMode::NoLoop && mTriggerMode == EnvTriggerMode::Normal) {
        // We stick at sustain stage
        mStageStartValue = mValue;
        mStagePhaseSamples = 0.0f;
        mStageDurationSamples = 1.0f; // Infinite
        return;
    }
    
    // If one shot, we just keep going through sustain and release
    if (mCurrentStage >= mNumStages) {
        mCurrentStage = -1; // Finished
    } else {
        mStageStartValue = mValue;
        mStagePhaseSamples = 0.0f;
        mStageDurationSamples = getSamplesForDuration(mStages[mCurrentStage].duration, mStages[mCurrentStage].syncType);
    }
}

float Envelope::getSamplesForDuration(float duration, int syncType) {
    if (syncType == 0) {
        // Free Time (Seconds)
        return duration * mSampleRate;
    } else {
        // Sync to Tempo
        // 1=1/64, 2=1/32, 3=1/16, 4=1/8, 5=1/4, 6=1/2, 7=1/1, 8=2/1
        float beats = 0.0f;
        switch(syncType) {
            case 1: beats = 0.0625f; break; // 1/64
            case 2: beats = 0.125f; break;  // 1/32
            case 3: beats = 0.25f; break;   // 1/16
            case 4: beats = 0.5f; break;    // 1/8
            case 5: beats = 1.0f; break;    // 1/4 (quarter note)
            case 6: beats = 2.0f; break;    // 1/2
            case 7: beats = 4.0f; break;    // 1 bar (4 quarter notes)
            case 8: beats = 8.0f; break;    // 2 bars
            default: beats = 1.0f;
        }
        float secondsPerBeat = 60.0f / mTempo;
        float totalSeconds = secondsPerBeat * beats;
        return totalSeconds * mSampleRate;
    }
}

float Envelope::evaluateCurve(float start, float end, float t, EnvCurveType curve, float tension) {
    if (t <= 0.0f) return start;
    if (t >= 1.0f) return end;
    
    float range = end - start;
    
    switch (curve) {
        case EnvCurveType::Linear:
            return start + range * t;
            
        case EnvCurveType::Exponential: {
            // Adjust exponential curve using tension
            // Use fast polynomial approximations instead of std::pow
            float e;
            if (tension <= 0.25f) e = t * t;
            else if (tension <= 0.5f) e = t * t * t;
            else if (tension <= 0.75f) e = t * t * t * t;
            else e = t * t * t * t * t;
            return start + range * e;
        }
        case EnvCurveType::Logarithmic: {
            float invT = 1.0f - t;
            float l;
            if (tension <= 0.25f) l = 1.0f - invT * invT;
            else if (tension <= 0.5f) l = 1.0f - invT * invT * invT;
            else if (tension <= 0.75f) l = 1.0f - invT * invT * invT * invT;
            else l = 1.0f - invT * invT * invT * invT * invT;
            return start + range * l;
        }
        case EnvCurveType::Bezier: {
            // Basic cubic bezier mapping using tension as control point pull
            // For simplicity, we just use a smoothstep variation
            float b = t * t * (3.0f - 2.0f * t);
            return start + range * b;
        }
    }
    return start + range * t;
}

bool Envelope::isActive() const {
    return mCurrentStage != -1;
}

float Envelope::getValue() const {
    return mValue;
}
