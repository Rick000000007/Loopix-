#pragma once

struct VocalNote {
    double startBeat = 0.0;
    double durationBeats = 0.0;
    float originalPitchHz = 0.0f;
    float correctedPitchHz = 0.0f; // Target pitch
    float pitchDrift = 1.0f;       // 0 to 1 amount of original drift to preserve
    float vibratoAmount = 1.0f;    // 0 to 1 scaling of original vibrato
    float formantShift = 0.0f;     // Semitones
};
