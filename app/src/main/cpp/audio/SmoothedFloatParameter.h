#pragma once
#include <cmath>

class SmoothedFloatParameter {
public:
    SmoothedFloatParameter() : mTarget(0.0f), mCurrent(0.0f), mCoefficient(0.005f) {}
    
    void init(float target, float smoothingMs, float sampleRate) {
        mTarget = target;
        mCurrent = target;
        float denominator = smoothingMs * 0.001f * sampleRate;
        if (denominator > 0.0f) {
            mCoefficient = 1.0f - std::exp(-1.0f / denominator);
        } else {
            mCoefficient = 1.0f;
        }
    }
    
    void setTarget(float target) {
        mTarget = target;
    }
    
    void setImmediate(float target) {
        mTarget = target;
        mCurrent = target;
    }
    
    float getCurrent() {
        mCurrent += (mTarget - mCurrent) * mCoefficient;
        return mCurrent;
    }
    
    float peek() const {
        return mCurrent;
    }

private:
    float mTarget;
    float mCurrent;
    float mCoefficient;
};
