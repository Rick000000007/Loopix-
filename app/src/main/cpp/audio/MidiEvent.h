#pragma once
#include <cstdint>

enum class MidiEventType {
    NoteOn,
    NoteOff,
    PitchBend,
    ControlChange,
    ChannelAftertouch,
    PolyAftertouch
};

struct MidiEvent {
    MidiEventType type;
    int note;
    float velocity;
    float value;
    int channel;
    bool isMpe = false;
    uint64_t sampleTime;
    int trackId = -1; // Default -1 for unbound events
};
