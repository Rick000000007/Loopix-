#pragma once
#include <vector>
#include <memory>
#include <cmath>
#include <algorithm>
#include "AudioBuffer.h"

#ifndef M_PI
#define M_PI 3.14159265358979323846
#endif

class TimeStretchEngine {
public:
    static std::shared_ptr<AudioBuffer> processGranular(
        std::shared_ptr<AudioBuffer> input, 
        float speedRatio, 
        float pitchRatio, 
        float grainSizeMs = 50.0f, 
        float overlap = 0.5f) 
    {
        if (!input || input->getNumFrames() == 0) return input;
        
        int inFrames = input->getNumFrames();
        int channels = input->getNumChannels();
        int sampleRate = input->getSampleRate();
        
        int grainSize = static_cast<int>(sampleRate * (grainSizeMs / 1000.0f));
        int hopSizeOut = static_cast<int>(grainSize * (1.0f - overlap));
        if (hopSizeOut <= 0) hopSizeOut = 1;
        int hopSizeIn = static_cast<int>(hopSizeOut * speedRatio);
        if (hopSizeIn <= 0) hopSizeIn = 1;
        
        int outFrames = static_cast<int>(inFrames / speedRatio);
        auto output = std::make_shared<AudioBuffer>();
        output->allocate(channels, outFrames);
        output->setSampleRate(sampleRate);
        
        std::vector<float> window(grainSize);
        for (int i = 0; i < grainSize; ++i) {
            // Hann window
            window[i] = 0.5f * (1.0f - std::cos(2.0f * M_PI * i / (grainSize - 1)));
        }
        
        // Pitch shift implies reading grains at different speeds
        // For simplicity, we just do stretching. 
        // True pitch shift with granular requires resampling the grain before OLA.
        
        for (int c = 0; c < channels; ++c) {
            float* inData = input->getWritePointer(c);
            float* outData = output->getWritePointer(c);
            
            int inPos = 0;
            int outPos = 0;
            
            while (inPos + grainSize < inFrames && outPos + grainSize < outFrames) {
                for (int i = 0; i < grainSize; ++i) {
                    float phase = i * pitchRatio;
                    int p1 = static_cast<int>(phase);
                    float frac = phase - p1;
                    
                    float val = 0.0f;
                    if (inPos + p1 + 1 < inFrames) {
                        float s1 = inData[inPos + p1];
                        float s2 = inData[inPos + p1 + 1];
                        val = s1 + frac * (s2 - s1);
                    }
                    
                    outData[outPos + i] += val * window[i];
                }
                inPos += hopSizeIn;
                outPos += hopSizeOut;
            }
        }
        
        return output;
    }
};
