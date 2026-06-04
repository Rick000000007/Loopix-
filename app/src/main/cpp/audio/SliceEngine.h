#pragma once
#include <vector>
#include <memory>
#include "AudioBuffer.h"

struct SampleSlice {
    int startFrame;
    int endFrame;
};

class SliceEngine {
public:
    static std::vector<SampleSlice> detectTransients(std::shared_ptr<AudioBuffer> buffer, float threshold = 0.1f, int minSilenceFrames = 4410) {
        std::vector<SampleSlice> slices;
        if (!buffer || buffer->getNumFrames() == 0) return slices;

        int frames = buffer->getNumFrames();
        float* data = buffer->getWritePointer(0); // Analyze first channel

        bool inTransient = false;
        int lastSliceStart = 0;
        int silenceFrames = 0;

        for (int i = 0; i < frames; ++i) {
            float env = std::abs(data[i]);
            
            if (env > threshold) {
                if (!inTransient && silenceFrames > minSilenceFrames) {
                    if (lastSliceStart < i) {
                        slices.push_back({lastSliceStart, i});
                    }
                    lastSliceStart = i;
                    inTransient = true;
                }
                silenceFrames = 0;
            } else {
                silenceFrames++;
                if (silenceFrames > minSilenceFrames) {
                    inTransient = false;
                }
            }
        }
        
        if (lastSliceStart < frames) {
            slices.push_back({lastSliceStart, frames - 1});
        }

        return slices;
    }
};
