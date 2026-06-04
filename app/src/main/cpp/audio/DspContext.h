#pragma once

#include <cstdint>

struct DspContext {
    int32_t sampleRate = 48000;
    int32_t bufferSize = 256;
    uint64_t currentFrame = 0;
    float tempo = 120.0f;
    double currentBeat = 0.0;
    double beatsPerSample = 0.0;
    bool isPlaying = false;
    bool isLooping = false;
    double loopStartBeat = 0.0;
    double loopEndBeat = 0.0;
    int activeVoices = 0;
};
