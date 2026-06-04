#pragma once

#include "AudioBuffer.h"
#include <vector>
#include <memory>

class AudioClip {
public:
    AudioClip(double startBeat, double durationBeats)
        : mStartBeat(startBeat), mDurationBeats(durationBeats) {}

    double getStartBeat() const { return mStartBeat; }
    double getDurationBeats() const { return mDurationBeats; }
    double getEndBeat() const { return mStartBeat + mDurationBeats; }

    void setAudioBuffer(std::shared_ptr<AudioBuffer> buffer) {
        mBuffer = buffer;
    }
    
    std::shared_ptr<AudioBuffer> getAudioBuffer() const { return mBuffer; }

private:
    double mStartBeat;
    double mDurationBeats;
    std::shared_ptr<AudioBuffer> mBuffer;
};
