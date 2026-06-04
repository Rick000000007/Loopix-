#include "BiquadFilter.h"
#include "Utils.h"
#include <cmath>
#include <algorithm>

#ifndef M_PI
#define M_PI 3.14159265358979323846
#endif

void BiquadFilter::prepare(float sampleRate) {
    mSampleRate = sampleRate;
    z1 = z2 = 0.0f;
}

void BiquadFilter::reset() {
    z1 = 0.0f;
    z2 = 0.0f;
}

void BiquadFilter::setParameters(FilterType type, float cutoff, float resonance, float gainDb) {
    cutoff = std::clamp(cutoff, 20.0f, mSampleRate * 0.49f);
    resonance = std::clamp(resonance, 0.1f, 10.0f);
    
    if (mType == type && std::abs(mCutoff - cutoff) < 2.0f && std::abs(mResonance - resonance) < 0.01f && std::abs(mGainDb - gainDb) < 0.1f) return;
    
    mType = type;
    mCutoff = cutoff;
    mResonance = resonance;
    mGainDb = gainDb;
    updateCoefficients();
}

void BiquadFilter::updateCoefficients() {
    float omega = 2.0f * (float)M_PI * mCutoff / mSampleRate;
    float sin_omega = std::sin(omega);
    float cos_omega = std::cos(omega);
    float alpha = sin_omega / (2.0f * mResonance);
    float A = std::pow(10.0f, mGainDb / 40.0f);

    float a0 = 1.0f + alpha;
    float a0_inv = 1.0f / a0;

    if (mType == FilterType::Lowpass) {
        b0 = ((1.0f - cos_omega) / 2.0f) * a0_inv;
        b1 = (1.0f - cos_omega) * a0_inv;
        b2 = ((1.0f - cos_omega) / 2.0f) * a0_inv;
        a1 = (-2.0f * cos_omega) * a0_inv;
        a2 = (1.0f - alpha) * a0_inv;
    } else if (mType == FilterType::Highpass) {
        b0 = ((1.0f + cos_omega) / 2.0f) * a0_inv;
        b1 = -(1.0f + cos_omega) * a0_inv;
        b2 = ((1.0f + cos_omega) / 2.0f) * a0_inv;
        a1 = (-2.0f * cos_omega) * a0_inv;
        a2 = (1.0f - alpha) * a0_inv;
    } else if (mType == FilterType::Bandpass) {
        b0 = (sin_omega / 2.0f) * a0_inv;
        b1 = 0.0f;
        b2 = -(sin_omega / 2.0f) * a0_inv;
        a1 = (-2.0f * cos_omega) * a0_inv;
        a2 = (1.0f - alpha) * a0_inv;
    } else if (mType == FilterType::Peaking) {
        a0 = 1.0f + alpha / A;
        a0_inv = 1.0f / a0;
        b0 = (1.0f + alpha * A) * a0_inv;
        b1 = (-2.0f * cos_omega) * a0_inv;
        b2 = (1.0f - alpha * A) * a0_inv;
        a1 = (-2.0f * cos_omega) * a0_inv;
        a2 = (1.0f - alpha / A) * a0_inv;
    } else if (mType == FilterType::LowShelf) {
        a0 = (A + 1.0f) + (A - 1.0f) * cos_omega + 2.0f * std::sqrt(A) * alpha;
        a0_inv = 1.0f / a0;
        b0 = A * ((A + 1.0f) - (A - 1.0f) * cos_omega + 2.0f * std::sqrt(A) * alpha) * a0_inv;
        b1 = 2.0f * A * ((A - 1.0f) - (A + 1.0f) * cos_omega) * a0_inv;
        b2 = A * ((A + 1.0f) - (A - 1.0f) * cos_omega - 2.0f * std::sqrt(A) * alpha) * a0_inv;
        a1 = -2.0f * ((A - 1.0f) + (A + 1.0f) * cos_omega) * a0_inv;
        a2 = ((A + 1.0f) + (A - 1.0f) * cos_omega - 2.0f * std::sqrt(A) * alpha) * a0_inv;
    } else if (mType == FilterType::HighShelf) {
        a0 = (A + 1.0f) - (A - 1.0f) * cos_omega + 2.0f * std::sqrt(A) * alpha;
        a0_inv = 1.0f / a0;
        b0 = A * ((A + 1.0f) + (A - 1.0f) * cos_omega + 2.0f * std::sqrt(A) * alpha) * a0_inv;
        b1 = -2.0f * A * ((A - 1.0f) + (A + 1.0f) * cos_omega) * a0_inv;
        b2 = A * ((A + 1.0f) + (A - 1.0f) * cos_omega - 2.0f * std::sqrt(A) * alpha) * a0_inv;
        a1 = 2.0f * ((A - 1.0f) - (A + 1.0f) * cos_omega) * a0_inv;
        a2 = ((A + 1.0f) - (A - 1.0f) * cos_omega - 2.0f * std::sqrt(A) * alpha) * a0_inv;
    } else if (mType == FilterType::Notch) {
        a0 = 1.0f + alpha;
        a0_inv = 1.0f / a0;
        b0 = 1.0f * a0_inv;
        b1 = (-2.0f * cos_omega) * a0_inv;
        b2 = 1.0f * a0_inv;
        a1 = (-2.0f * cos_omega) * a0_inv;
        a2 = (1.0f - alpha) * a0_inv;
    }
}

float BiquadFilter::process(float input) {
    if (std::isnan(input) || std::isinf(input)) return 0.0f;
    float out = input * b0 + z1;
    z1 = Utils::preventDenormal(input * b1 - out * a1 + z2);
    z2 = Utils::preventDenormal(input * b2 - out * a2);
    return Utils::preventDenormal(out);
}
