#pragma once
#include "AudioBuffer.h"
#include <memory>
#include <math.h>
#include <algorithm>
#include "BiquadFilter.h"

class SampleVoice {
public:
    SampleVoice() {}

    std::shared_ptr<AudioBuffer> setBuffer(std::shared_ptr<AudioBuffer> buffer) {
        auto old = mBuffer;
        mBuffer = buffer;
        return old;
    }
    
    void setRegion(double startPos, double endPos, bool loop) {
        mStartPos = startPos;
        mEndPos = endPos;
        mLoop = loop;
    }

    void setADSR(float a, float d, float s, float r) {
        mAttackTime = std::max(0.001f, a);
        mDecayTime = std::max(0.001f, d);
        mSustainLevel = std::clamp(s, 0.0f, 1.0f);
        mReleaseTime = std::max(0.001f, r);
    }

    void setFilter(FilterType type, float cutoff, float resonance) {
        if (mFilterType != type || cutoff != mFilterCutoff || resonance != mFilterResonance) {
            mFilterType = type;
            mFilterCutoff = std::max(10.0f, cutoff);
            mFilterResonance = std::max(0.1f, resonance);
            mFilterL.setParameters(type, mFilterCutoff, mFilterResonance);
            mFilterR.setParameters(type, mFilterCutoff, mFilterResonance);
        }
    }

    void setTuning(float tune, float fineTune) {
        mTune = tune;
        mFineTune = fineTune;
    }
    
    void start(float pitchOffsetSemitones, float velocity, float startOffset = 0.0f) {
        if (std::isnan(pitchOffsetSemitones) || std::isinf(pitchOffsetSemitones)) pitchOffsetSemitones = 0.0f;
        mPosition = mStartPos + startOffset;
        if (std::isnan(mPosition) || std::isinf(mPosition)) mPosition = 0.0;
        
        float totalPitch = pitchOffsetSemitones + mTune + (mFineTune / 100.0f);
        mSpeed = pow(2.0, totalPitch / 12.0);
        if (std::isnan(mSpeed) || std::isinf(mSpeed)) mSpeed = 1.0;
        
        mActive = true;
        mVelocity = velocity;
        
        mEnvelope = 0.0f; 
        mEnvState = EnvState::Attack;
        mFilterL.reset();
        mFilterR.reset();
    }
    
    void stop() {
        mEnvState = EnvState::Release;
        mEnvReleaseBase = mEnvelope;
    }
    
    bool isActive() const { return mActive; }
    
    void process(float* left, float* right, int32_t frames) {
        if (!mActive || !mBuffer) return;
        
        int32_t bufferFrames = mBuffer->getNumFrames();
        if (bufferFrames <= 1) return;
        
        const float* leftIn = mBuffer->getReadPointer(0);
        const float* rightIn = mBuffer->getNumChannels() > 1 ? mBuffer->getReadPointer(1) : leftIn;
        
        double endLmt = (mEndPos > mStartPos && mEndPos < bufferFrames) ? mEndPos : bufferFrames - 1;
        float sampleRate = 48000.0f;
        
        float atkRate = 1.0f / (sampleRate * mAttackTime);
        float decRate = (1.0f - mSustainLevel) / (sampleRate * mDecayTime);
        float relRate = mEnvReleaseBase / (sampleRate * mReleaseTime);
        
        for (int i = 0; i < frames; ++i) {
            if (!mActive) break;
            
            // Envelope update
            if (mEnvState == EnvState::Attack) {
                mEnvelope += atkRate;
                if (mEnvelope >= 1.0f) {
                    mEnvelope = 1.0f;
                    mEnvState = EnvState::Decay;
                }
            } else if (mEnvState == EnvState::Decay) {
                mEnvelope -= decRate;
                if (mEnvelope <= mSustainLevel) {
                    mEnvelope = mSustainLevel;
                    mEnvState = EnvState::Sustain;
                }
            } else if (mEnvState == EnvState::Release) {
                mEnvelope -= relRate;
                if (mEnvelope <= 0.0f) {
                    mEnvelope = 0.0f;
                    mActive = false;
                    break;
                }
            }
            
            int32_t posInt = static_cast<int32_t>(mPosition);
            float frac = static_cast<float>(mPosition - posInt);
            
            if (mPosition >= endLmt) {
                if (mLoop) {
                    mPosition = mStartPos + fmod(mPosition - mStartPos, static_cast<double>(endLmt - mStartPos));
                    if (mPosition < mStartPos) mPosition = mStartPos;
                    posInt = static_cast<int32_t>(mPosition);
                } else {
                    mActive = false;
                    break;
                }
            }
            
            int32_t nextPos = (posInt + 1 <= endLmt) ? posInt + 1 : (mLoop ? mStartPos : posInt);
            
            float l0 = leftIn[posInt];
            float l1 = leftIn[nextPos];
            float outL = l0 + frac * (l1 - l0);
            
            float r0 = rightIn[posInt];
            float r1 = rightIn[nextPos];
            float outR = r0 + frac * (r1 - r0);
            
            if (mFilterCutoff < 20000.0f || mFilterType != FilterType::Lowpass) {
                outL = mFilterL.process(outL);
                outR = mFilterR.process(outR);
            }
            
            left[i] += outL * mVelocity * mEnvelope;
            right[i] += outR * mVelocity * mEnvelope;
            
            mPosition += mSpeed;
            if (std::isnan(mPosition) || std::isinf(mPosition)) {
                mPosition = mStartPos; 
                mActive = false;
            }
        }
    }

    float getEnvelope() const { return mEnvelope; }
    int getNote() const { return mActiveNote; }
    void setNote(int note) { mActiveNote = note; }

private:
    std::shared_ptr<AudioBuffer> mBuffer;
    double mPosition = 0.0;
    double mSpeed = 1.0;
    double mStartPos = 0.0;
    double mEndPos = -1.0;
    int mActiveNote = -1;
    
    float mVelocity = 1.0f;
    float mEnvelope = 1.0f;
    float mEnvReleaseBase = 1.0f;
    float mTune = 0.0f, mFineTune = 0.0f;
    
    float mAttackTime = 0.01f;
    float mDecayTime = 0.1f;
    float mSustainLevel = 1.0f;
    float mReleaseTime = 0.1f;
    
    float mFilterCutoff = 20000.0f;
    float mFilterResonance = 0.707f;
    FilterType mFilterType = FilterType::Lowpass;
    BiquadFilter mFilterL;
    BiquadFilter mFilterR;
    
    enum class EnvState { Attack, Decay, Sustain, Release } mEnvState = EnvState::Attack;
    bool mActive = false;
    bool mLoop = false;
};
