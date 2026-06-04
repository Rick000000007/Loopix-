#pragma once

#include "AudioBuffer.h"
#include "VocalNote.h"
#include <vector>
#include <memory>
#include <map>
#include <cmath>
#include <algorithm>

enum class FadeType {
    Linear,
    Exponential,
    Logarithmic,
    EqualPower
};

struct WarpMarker {
    double sourceBeats;
    double targetBeats;
};

class AudioRegion {
public:
    AudioRegion(std::shared_ptr<AudioBuffer> buffer, double startBeat, double durationBeats)
        : mBuffer(buffer), mStartBeat(startBeat), mDurationBeats(durationBeats) {
    }

    // Timeline positions
    double getStartBeat() const { return mStartBeat; }
    void setStartBeat(double beat) { mStartBeat = beat; }
    
    double getDurationBeats() const { return mDurationBeats; }
    void setDurationBeats(double beats) { mDurationBeats = beats; }
    
    double getEndBeat() const { return mStartBeat + mDurationBeats; }

    // Source offset (Slip editing)
    double getSourceStartBeat() const { return mSourceStartBeat; }
    void setSourceStartBeat(double offsetBeats) { mSourceStartBeat = offsetBeats; }

    // Clip Gain
    float getClipGain() const { return mClipGain; }
    void setClipGain(float gain) { mClipGain = gain; }

    // Fades
    void setFadeIn(double lengthBeats, FadeType type = FadeType::Linear) {
        mFadeInLength = lengthBeats;
        mFadeInType = type;
    }
    
    void setFadeOut(double lengthBeats, FadeType type = FadeType::Linear) {
        mFadeOutLength = lengthBeats;
        mFadeOutType = type;
    }

    double getFadeInLength() const { return mFadeInLength; }
    double getFadeOutLength() const { return mFadeOutLength; }

    // Warp markers (Elastic Audio)
    void addWarpMarker(double source, double target) {
        mWarpMarkers.push_back({source, target});
    }
    void clearWarpMarkers() { mWarpMarkers.clear(); }
    std::vector<WarpMarker> getWarpMarkers() const { return mWarpMarkers; }

    // Pitch & Time
    double getPitchShift() const { return mPitchShift; }
    void setPitchShift(double semitones) { mPitchShift = semitones; }

    // Vocal Production Notes
    void addVocalNote(const VocalNote& note) { mVocalNotes.push_back(note); }
    void clearVocalNotes() { mVocalNotes.clear(); }
    std::vector<VocalNote>& getVocalNotesRef() { return mVocalNotes; }
    const std::vector<VocalNote>& getVocalNotes() const { return mVocalNotes; }
    void setVocalNotes(const std::vector<VocalNote>& notes) { mVocalNotes = notes; }

    std::shared_ptr<AudioBuffer> getAudioBuffer() const { return mBuffer; }

    // Computes sample-accurate gain including fades and clip gain for a specific relative position (0 to mDurationBeats)
    float getGainAt(double relativeBeat) const {
        float gain = mClipGain;
        
        // Fade in
        if (mFadeInLength > 0.0 && relativeBeat < mFadeInLength) {
            float t = static_cast<float>(relativeBeat / mFadeInLength);
            gain *= calculateFade(t, mFadeInType);
        }
        
        // Fade out
        if (mFadeOutLength > 0.0 && relativeBeat > (mDurationBeats - mFadeOutLength)) {
            double timeFromEnd = mDurationBeats - relativeBeat;
            float t = static_cast<float>(timeFromEnd / mFadeOutLength);
            gain *= calculateFade(t, mFadeOutType);
        }
        
        return gain;
    }

private:
    float calculateFade(float t, FadeType type) const {
        t = std::clamp(t, 0.0f, 1.0f);
        switch (type) {
            case FadeType::Linear:
                return t;
            case FadeType::Exponential:
                return std::pow(t, 2.0f);
            case FadeType::Logarithmic:
                return std::sqrt(t);
            case FadeType::EqualPower:
                return std::sin(t * 1.57079632679f); // t * PI/2
            default:
                return t;
        }
    }

    std::shared_ptr<AudioBuffer> mBuffer;
    
    // Timeline
    double mStartBeat = 0.0;
    double mDurationBeats = 0.0;
    
    // Slip / Source window
    double mSourceStartBeat = 0.0;
    
    // Gain
    float mClipGain = 1.0f;
    
    // Fades
    double mFadeInLength = 0.0;
    FadeType mFadeInType = FadeType::Linear;
    double mFadeOutLength = 0.0;
    FadeType mFadeOutType = FadeType::Linear;

    // Elastic audio
    std::vector<WarpMarker> mWarpMarkers;
    double mPitchShift = 0.0;
    
    // Vocal notes
    std::vector<VocalNote> mVocalNotes;
};
