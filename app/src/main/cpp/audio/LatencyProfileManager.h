#pragma once
#include <oboe/Oboe.h>

enum class LatencyMode {
    UltraLow = 0,
    Balanced = 1,
    Safe = 2
};

class LatencyProfileManager {
public:
    static void applyProfile(oboe::AudioStreamBuilder& builder, LatencyMode mode);
};
