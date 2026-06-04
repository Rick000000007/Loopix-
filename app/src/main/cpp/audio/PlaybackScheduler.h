#pragma once

#include "MidiClip.h"
#include "MidiEvent.h"
#include "TransportEngine.h"
#include <vector>
#include <memory>
#include <cmath>

class PlaybackScheduler {
public:
    PlaybackScheduler() = default;

    void addMidiClip(std::shared_ptr<MidiClip> clip) {
        std::lock_guard<std::mutex> lock(mMutex);
        mClips.push_back(clip);
        updateSnapshot();
    }
    
    void clearClips() {
        std::lock_guard<std::mutex> lock(mMutex);
        mClips.clear();
        updateSnapshot();
    }
    
    std::vector<std::shared_ptr<MidiClip>> getClipsSnapshot() const {
        std::lock_guard<std::mutex> lock(mMutex);
        return mClips; // Used by UI
    }

    void setClipsSnapshot(const std::vector<std::shared_ptr<MidiClip>>& clips) {
        std::lock_guard<std::mutex> lock(mMutex);
        mClips = clips;
        updateSnapshot();
    }

    struct ActiveNote {
        int trackId;
        int channel;
        int note;
        double actualOff;
    };

    void process(double currentBeat, double beatsPerSample, int32_t frames, std::vector<MidiEvent>& outEvents, bool looping, double loopStart, double loopEnd) {
        auto* snapshot = mSnapshot.load(std::memory_order_acquire);
        if (!snapshot) return;

        double blockEnd = currentBeat + (beatsPerSample * frames);
        
        // --- Note Chasing logic ---
        if (snapshot != mLastSnapshot) {
            // A live arrangement edit just occurred! 
            // 1. Send Note Off for all currently active notes to prevent hanging notes.
            for (auto& it : mActiveNotes) {
                MidiEvent ev;
                ev.type = MidiEventType::NoteOff;
                ev.note = it.note;
                ev.velocity = 0.0f;
                ev.trackId = it.trackId;
                ev.channel = it.channel;
                ev.isMpe = (it.channel > 0);
                outEvents.push_back(ev);
            }
            mActiveNotes.clear();
            
            // 2. Chase notes that should be playing right now
            for (const auto& clip : *snapshot) {
                for (const auto& schedEv : clip->getEvents()) {
                    double clipStart = clip->getStartBeat();
                    double clipEnd = clip->getEndBeat();
                    double actualOn = std::max(schedEv.startBeat, clipStart);
                    double actualOff = std::min(schedEv.endBeat, clipEnd);
                    
                    if (actualOn >= actualOff) continue;
                    
                    bool isPlaying = false;
                    if (!looping && currentBeat >= actualOn && currentBeat < actualOff) {
                       isPlaying = true;
                    } else if (looping) {
                       double relBeat = std::fmod(currentBeat - loopStart, loopEnd - loopStart) + loopStart;
                       if (relBeat >= actualOn && relBeat < actualOff) isPlaying = true;
                    }
                    
                    if (isPlaying) {
                        MidiEvent ev;
                        ev.type = MidiEventType::NoteOn;
                        ev.note = schedEv.note;
                        ev.velocity = schedEv.velocity;
                        ev.trackId = schedEv.trackId;
                        ev.channel = schedEv.channel;
                        ev.isMpe = (schedEv.channel > 0);
                        outEvents.push_back(ev);
                        mActiveNotes.push_back({schedEv.trackId, schedEv.channel, schedEv.note, actualOff});
                    }
                }
            }
            mLastSnapshot = snapshot;
        }
        // --- End Note Chasing loop ---
        
        // Process Active Notes for Note Offs
        for (auto it = mActiveNotes.begin(); it != mActiveNotes.end(); ) {
            bool shouldEnd = false;
            
            if (it->actualOff >= currentBeat && it->actualOff < blockEnd) {
                shouldEnd = true;
            } else if (looping && blockEnd > loopEnd) {
                double wrappedEnd = loopStart + (blockEnd - loopEnd);
                if (it->actualOff >= loopStart && it->actualOff < wrappedEnd) {
                    shouldEnd = true;
                }
            } else if (it->actualOff < currentBeat) {
                // Failsafe in case we missed it
                shouldEnd = true;
            }
            
            if (shouldEnd) {
                MidiEvent ev;
                ev.type = MidiEventType::NoteOff;
                ev.note = it->note;
                ev.velocity = 0.0f;
                ev.trackId = it->trackId;
                ev.channel = it->channel;
                ev.isMpe = (it->channel > 0);
                outEvents.push_back(ev);
                
                it = mActiveNotes.erase(it);
            } else {
                ++it;
            }
        }
        
        for (const auto& clip : *snapshot) {
            for (const auto& schedEv : clip->getEvents()) {
                // In Kotlin, note.startBeat is already absolute.
                // schedEv.startBeat is therefore already an absolute time.
                double evStart = schedEv.startBeat;
                double evEnd = schedEv.endBeat;

                double clipStart = clip->getStartBeat();
                double clipEnd = clip->getEndBeat();

                double actualOn = std::max(evStart, clipStart);
                double actualOff = std::min(evEnd, clipEnd);

                if (actualOn >= actualOff) continue;

                auto emitOn = [&]() {
                    MidiEvent ev;
                    ev.type = MidiEventType::NoteOn;
                    ev.note = schedEv.note;
                    ev.velocity = schedEv.velocity;
                    ev.trackId = schedEv.trackId;
                    ev.channel = schedEv.channel;
                    ev.isMpe = (schedEv.channel > 0);
                    outEvents.push_back(ev);
                    
                    // Track this note
                    mActiveNotes.push_back({schedEv.trackId, schedEv.channel, schedEv.note, actualOff});
                };
                
                // We no longer rely on the clip's iterator to emit Offs to avoid hanging notes if the clip is mutated/deleted
                // The global list will handle it.
                // However, if the note off falls exactly in this block, we should not emit it twice.
                // The global list handles it smoothly below.

                // Check normal range using bound-checked actual times
                if (actualOn >= currentBeat && actualOn < blockEnd) emitOn();
                
                // Check wrapped range 
                if (looping && blockEnd > loopEnd) {
                    double wrappedEnd = loopStart + (blockEnd - loopEnd);
                    if (actualOn >= loopStart && actualOn < wrappedEnd) emitOn();
                }

                // Process Expression Curves for currently playing note
                bool isPlaying = false;
                if (!looping && currentBeat >= actualOn && currentBeat < actualOff) {
                   isPlaying = true;
                } else if (looping) {
                   double relBeat = std::fmod(currentBeat - loopStart, loopEnd - loopStart) + loopStart;
                   if (relBeat >= actualOn && relBeat < actualOff) isPlaying = true;
                }

                if (isPlaying) {
                    auto processCurve = [&](const std::vector<AutomationPoint>& curve, MidiEventType type, int noteOrCC) {
                        for (const auto& pt : curve) {
                            double ptAbsBeat = clip->getStartBeat() + pt.beatPos;
                            if (ptAbsBeat < clipStart || ptAbsBeat >= clipEnd) continue; // Boundary check!

                            bool triggers = false;
                            if (ptAbsBeat >= currentBeat && ptAbsBeat < blockEnd) {
                                triggers = true;
                            } else if (looping && blockEnd > loopEnd) {
                                double wrappedEnd = loopStart + (blockEnd - loopEnd);
                                if (ptAbsBeat >= loopStart && ptAbsBeat < wrappedEnd) triggers = true;
                            }

                            if (triggers) {
                                MidiEvent curveEv;
                                curveEv.type = type;
                                curveEv.note = noteOrCC;
                                curveEv.value = pt.value;
                                curveEv.trackId = schedEv.trackId;
                                curveEv.channel = schedEv.channel;
                                curveEv.isMpe = (schedEv.channel > 0);
                                outEvents.push_back(curveEv);
                            }
                        }
                    };
                    
                    processCurve(schedEv.pitchBendCurve, MidiEventType::PitchBend, 0); // note unused for bend
                    processCurve(schedEv.pressureCurve, MidiEventType::PolyAftertouch, schedEv.note);
                    processCurve(schedEv.timbreCurve, MidiEventType::ControlChange, 74); // CC74
                }
            }
        }
    }

private:
    void updateSnapshot() {
        auto next = std::make_shared<std::vector<std::shared_ptr<MidiClip>>>(mClips);
        mHistory.push_back(next);
        if (mHistory.size() > 16) mHistory.erase(mHistory.begin());
        mSnapshot.store(next.get(), std::memory_order_release);
    }

    std::vector<std::shared_ptr<MidiClip>> mClips;
    std::atomic<std::vector<std::shared_ptr<MidiClip>>*> mSnapshot{nullptr};
    std::vector<std::shared_ptr<MidiClip>>* mLastSnapshot{nullptr};
    std::vector<std::shared_ptr<std::vector<std::shared_ptr<MidiClip>>>> mHistory;
    mutable std::mutex mMutex;
    std::vector<ActiveNote> mActiveNotes;
};
