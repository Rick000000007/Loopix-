#pragma once
#include <vector>
#include "AutomationEngine.h"

struct ScheduledMidiEvent {
    int note;
    float velocity;
    double startBeat;
    double endBeat;
    int trackId;
    int channel = 0; // 0 means default/global, >0 means MPE specific channel

    // True MPE: Per-note expression curves (time is in beats, relative to clip start)
    std::vector<AutomationPoint> pitchBendCurve;
    std::vector<AutomationPoint> pressureCurve;
    std::vector<AutomationPoint> timbreCurve;
};
