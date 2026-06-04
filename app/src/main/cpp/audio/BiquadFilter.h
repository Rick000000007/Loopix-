#pragma once
#include <cstdint>

enum class FilterType {
    Lowpass,
    Highpass,
    Bandpass,
    Peaking,
    LowShelf,
    HighShelf,
    Notch
};

class BiquadFilter {
public:
    void prepare(float sampleRate);
    void reset();
    void setParameters(FilterType type, float cutoff, float resonance, float gainDb = 0.0f);
    float process(float input);

private:
    float mSampleRate = 48000.0f;
    float mCutoff = -1.0f;
    float mResonance = -1.0f;
    float mGainDb = 0.0f;
    FilterType mType = FilterType::Lowpass;

    float z1 = 0.0f, z2 = 0.0f;
    float a1 = 0.0f, a2 = 0.0f;
    float b0 = 1.0f, b1 = 0.0f, b2 = 0.0f;
    
    void updateCoefficients();
};
