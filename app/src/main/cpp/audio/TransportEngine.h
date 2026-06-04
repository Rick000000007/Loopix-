#pragma once
#include <atomic>
#include <cstdint>
#include <cmath>

enum class PlaybackState {
    Stopped,
    Playing,
    Paused,
    Recording
};

class TransportEngine {
public:
    TransportEngine() = default;

    void prepare(int32_t sampleRate) {
        mSampleRate = sampleRate;
        mSampleRateDouble = static_cast<double>(sampleRate);
    }

    void play() {
        mState.store(PlaybackState::Playing, std::memory_order_relaxed);
    }

    void stop() {
        mState.store(PlaybackState::Stopped, std::memory_order_relaxed);
        seekToBeat(0.0);
    }

    void pause() {
        mState.store(PlaybackState::Paused, std::memory_order_relaxed);
    }

    void setBpm(double bpm) {
        mBpm.store(bpm, std::memory_order_relaxed);
    }

    double getBpm() const {
        return mBpm.load(std::memory_order_relaxed);
    }

    void seekToBeat(double beat) {
        mCurrentBeat.store(beat, std::memory_order_relaxed);
        if (mSampleRateDouble > 0.0) {
            double bpm = mBpm.load(std::memory_order_relaxed);
            double samplesPerBeat = (60.0 / bpm) * mSampleRateDouble;
            mCurrentSample.store(static_cast<uint64_t>(beat * samplesPerBeat), std::memory_order_relaxed);
        }
    }

    void setLooping(bool loop) {
        mLooping.store(loop, std::memory_order_relaxed);
    }

    void setLoopPoints(double startBeat, double endBeat) {
        mLoopStartBeat.store(startBeat, std::memory_order_relaxed);
        mLoopEndBeat.store(endBeat, std::memory_order_relaxed);
    }

    bool isLooping() const {
        return mLooping.load(std::memory_order_relaxed);
    }
    
    double getLoopStartBeat() const {
        return mLoopStartBeat.load(std::memory_order_relaxed);
    }
    
    double getLoopEndBeat() const {
        return mLoopEndBeat.load(std::memory_order_relaxed);
    }

    // Process a block of frames, return whether we are playing
    bool process(int32_t frames) {
        PlaybackState state = mState.load(std::memory_order_relaxed);
        bool countingIn = mIsCountingIn.load(std::memory_order_relaxed);
        
        if (state != PlaybackState::Playing && state != PlaybackState::Recording && !countingIn) {
            return false;
        }

        double bpm = mBpm.load(std::memory_order_relaxed);
        double samplesPerBeat = (60.0 / bpm) * mSampleRateDouble;
        double beatsPerSample = 1.0 / samplesPerBeat;

        if (countingIn) {
            double countInBeats = mCountInBars.load(std::memory_order_relaxed) * getBeatsPerBar();
            double countInElapsed = mCountInBeatsElapsed.load(std::memory_order_relaxed);
            countInElapsed += frames * beatsPerSample;
            
            if (countInElapsed >= countInBeats) {
                // Count-in finished! Transition to normal playback/recording
                mIsCountingIn.store(false, std::memory_order_relaxed);
                mCountInBeatsElapsed.store(0.0, std::memory_order_relaxed);
                
                // If it was Stopped, transition to appropriate playback/recording state
                if (state == PlaybackState::Stopped) {
                    mState.store(PlaybackState::Playing, std::memory_order_relaxed);
                }
            } else {
                mCountInBeatsElapsed.store(countInElapsed, std::memory_order_relaxed);
            }
            return true;
        }

        double currentBeat = mCurrentBeat.load(std::memory_order_relaxed);
        
        bool looping = mLooping.load(std::memory_order_relaxed);
        double loopStart = mLoopStartBeat.load(std::memory_order_relaxed);
        double loopEnd = mLoopEndBeat.load(std::memory_order_relaxed);

        // Advance playhead
        currentBeat += frames * beatsPerSample;
        
        uint64_t currentSample = mCurrentSample.load(std::memory_order_relaxed);
        currentSample += frames;

        if (looping && currentBeat >= loopEnd) {
            double loopLength = loopEnd - loopStart;
            if (loopLength > 0.001) {
                double overflow = currentBeat - loopEnd;
                currentBeat = loopStart + std::fmod(overflow, loopLength);
                currentSample = static_cast<uint64_t>(currentBeat * samplesPerBeat);
            }
        }

        mCurrentBeat.store(currentBeat, std::memory_order_relaxed);
        mCurrentSample.store(currentSample, std::memory_order_relaxed);

        return true;
    }

    void setTimeSignature(int numerator, int denominator) {
        mNumerator.store(numerator, std::memory_order_relaxed);
        mDenominator.store(denominator, std::memory_order_relaxed);
    }

    int getNumerator() const {
        return mNumerator.load(std::memory_order_relaxed);
    }

    int getDenominator() const {
        return mDenominator.load(std::memory_order_relaxed);
    }

    double getBeatsPerBar() const {
        return mNumerator.load(std::memory_order_relaxed) * (4.0 / mDenominator.load(std::memory_order_relaxed));
    }

    double getBeatLength() const {
        return 4.0 / mDenominator.load(std::memory_order_relaxed);
    }

    void startCountIn(int bars) {
        mCountInBars.store(bars, std::memory_order_relaxed);
        mIsCountingIn.store(bars > 0, std::memory_order_relaxed);
        mCountInBeatsElapsed.store(0.0, std::memory_order_relaxed);
    }

    bool isCountingIn() const {
        return mIsCountingIn.load(std::memory_order_relaxed);
    }

    double getProcessedBeat() const {
        if (mIsCountingIn.load(std::memory_order_relaxed)) {
            return mCountInBeatsElapsed.load(std::memory_order_relaxed);
        }
        return mCurrentBeat.load(std::memory_order_relaxed);
    }

    double getCurrentBeat() const {
        return mCurrentBeat.load(std::memory_order_relaxed);
    }

    PlaybackState getState() const {
        return mState.load(std::memory_order_relaxed);
    }
    
    bool isPlaying() const {
        auto state = mState.load(std::memory_order_relaxed);
        bool countingIn = mIsCountingIn.load(std::memory_order_relaxed);
        return state == PlaybackState::Playing || state == PlaybackState::Recording || countingIn;
    }

    double samplesToBeats(int32_t samples) const {
        double bpm = mBpm.load(std::memory_order_relaxed);
        double samplesPerBeat = (60.0 / bpm) * mSampleRateDouble;
        return static_cast<double>(samples) / samplesPerBeat;
    }
    
    int32_t beatsToSamples(double beats) const {
        double bpm = mBpm.load(std::memory_order_relaxed);
        double samplesPerBeat = (60.0 / bpm) * mSampleRateDouble;
        return static_cast<int32_t>(beats * samplesPerBeat);
    }

private:
    std::atomic<PlaybackState> mState{PlaybackState::Stopped};
    std::atomic<double> mBpm{120.0};
    
    std::atomic<int> mNumerator{4};
    std::atomic<int> mDenominator{4};
    std::atomic<int> mCountInBars{0};
    std::atomic<bool> mIsCountingIn{false};
    std::atomic<double> mCountInBeatsElapsed{0.0};
    std::atomic<bool> mInCountInStateCompleted{false};

    std::atomic<double> mCurrentBeat{0.0};
    std::atomic<uint64_t> mCurrentSample{0};

    std::atomic<bool> mLooping{false};
    std::atomic<double> mLoopStartBeat{0.0};
    std::atomic<double> mLoopEndBeat{4.0}; // 1 bar loop by default

    int32_t mSampleRate = 48000;
    double mSampleRateDouble = 48000.0;
};
