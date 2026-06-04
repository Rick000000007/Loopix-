#pragma once

#include "ScheduledMidiEvent.h"
#include <vector>

class MidiClip {
public:
    MidiClip(double startBeat, double durationBeats) 
        : mStartBeat(startBeat), mDurationBeats(durationBeats) {}

    void addEvent(const ScheduledMidiEvent& event) {
        mEvents.push_back(event);
    }

    double getStartBeat() const { return mStartBeat; }
    double getDurationBeats() const { return mDurationBeats; }
    double getEndBeat() const { return mStartBeat + mDurationBeats; }

    const std::vector<ScheduledMidiEvent>& getEvents() const {
        return mEvents;
    }

private:
    double mStartBeat;
    double mDurationBeats;
    std::vector<ScheduledMidiEvent> mEvents;
};
