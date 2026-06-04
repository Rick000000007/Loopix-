#pragma once

class FormantProcessor {
public:
    FormantProcessor(int sampleRate);
    
    // Process formants while preserving pitch
    void processFormants(float* left, float* right, int frames, float shiftSemitones);

private:
    int mSampleRate;
    // Internal FFT state and phase information goes here
};
