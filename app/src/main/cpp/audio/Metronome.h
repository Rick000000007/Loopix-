#pragma once

#include <vector>
#include <atomic>
#include <cmath>
#include <algorithm>
#include <cstdlib>
#include "TransportEngine.h"

#ifndef M_PI
#define M_PI 3.14159265358979323846
#endif

enum class MetronomeSoundType {
    ClassicWoodblock = 0,
    ModernBeep = 1,
    RetroRimshot = 2,
    HighContrastDigital = 3
};

class Metronome {
public:
    Metronome() {
        mEnabled.store(false, std::memory_order_relaxed);
        mVolume.store(0.8f, std::memory_order_relaxed);
        mSoundType.store(static_cast<int>(MetronomeSoundType::ModernBeep), std::memory_order_relaxed);
        mPlayDuringPlayback.store(true, std::memory_order_relaxed);
        mPlayDuringRecording.store(true, std::memory_order_relaxed);
        mLatencyCompensationMs.store(0.0f, std::memory_order_relaxed);
    }

    void prepare(int32_t sampleRate) {
        mSampleRate = sampleRate;
        mClickIndex = 0;
        mClickActive = false;
        mClickLength = 0;
        mLastStepIndex = -1;
    }

    void setEnabled(bool enabled) { mEnabled.store(enabled, std::memory_order_relaxed); }
    bool isEnabled() const { return mEnabled.load(std::memory_order_relaxed); }

    void setVolume(float volume) { mVolume.store(volume, std::memory_order_relaxed); }
    float getVolume() const { return mVolume.load(std::memory_order_relaxed); }

    void setSoundType(int type) { mSoundType.store(type, std::memory_order_relaxed); }
    int getSoundType() const { return mSoundType.load(std::memory_order_relaxed); }

    void setPlayDuringPlayback(bool play) { mPlayDuringPlayback.store(play, std::memory_order_relaxed); }
    bool getPlayDuringPlayback() const { return mPlayDuringPlayback.load(std::memory_order_relaxed); }

    void setPlayDuringRecording(bool play) { mPlayDuringRecording.store(play, std::memory_order_relaxed); }
    bool getPlayDuringRecording() const { return mPlayDuringRecording.load(std::memory_order_relaxed); }

    void setLatencyCompensation(float ms) { mLatencyCompensationMs.store(ms, std::memory_order_relaxed); }
    float getLatencyCompensation() const { return mLatencyCompensationMs.load(std::memory_order_relaxed); }

    // Sample-accurate click generation and mixing
    void process(float* left, float* right, int32_t frames, const TransportEngine& transport) {
        bool enabled = mEnabled.load(std::memory_order_relaxed);
        if (!enabled) {
            // Keep updating last step index so we don't trigger clicks on toggle on
            mLastStepIndex = -1;
            mClickActive = false;
            return;
        }

        // Check playback & recording conditions
        PlaybackState state = transport.getState();
        bool isRecording = (state == PlaybackState::Recording);
        bool isPlaying = (state == PlaybackState::Playing);
        bool isCountingIn = transport.isCountingIn();
        
        bool playPB = mPlayDuringPlayback.load(std::memory_order_relaxed);
        bool playRec = mPlayDuringRecording.load(std::memory_order_relaxed);

        bool shouldPlay = isCountingIn || (isRecording && playRec) || (isPlaying && playPB);
        if (!shouldPlay) {
            mLastStepIndex = -1;
            mClickActive = false;
            return;
        }

        double bpm = transport.getBpm();
        if (bpm <= 0.001) return;

        double sampleRateDouble = static_cast<double>(mSampleRate);
        double beatsPerSample = 1.0 / ((60.0 / bpm) * sampleRateDouble);

        double beatLength = transport.getBeatLength();
        int numerator = transport.getNumerator();

        // Calculate latency offset in beats
        double latencyOffsetBeats = (mLatencyCompensationMs.load(std::memory_order_relaxed) / 1000.0) * (bpm / 60.0);

        // We process sample-by-sample for sample-accurate click synthesis triggers
        float vol = mVolume.load(std::memory_order_relaxed);
        MetronomeSoundType soundType = static_cast<MetronomeSoundType>(mSoundType.load(std::memory_order_relaxed));

        double startBeat = transport.getProcessedBeat();

        for (int32_t s = 0; s < frames; ++s) {
            double sampleBeat = startBeat + s * beatsPerSample + latencyOffsetBeats;
            int64_t stepIndex = static_cast<int64_t>(std::floor(sampleBeat / beatLength));

            if (mLastStepIndex == -1) {
                mLastStepIndex = stepIndex;
            } else if (stepIndex != mLastStepIndex) {
                // Determine downbeat vs upbeat
                bool isDownbeat = (stepIndex % numerator == 0);
                triggerClick(isDownbeat);
                mLastStepIndex = stepIndex;
            }

            if (mClickActive) {
                float s_val = generateSample(soundType, mClickIndex, mClickLength, mClickFundamental, mSampleRate);
                left[s] += s_val * vol;
                right[s] += s_val * vol;
                mClickIndex++;
                if (mClickIndex >= mClickLength) {
                    mClickActive = false;
                }
            }
        }
    }

private:
    void triggerClick(bool isDownbeat) {
        mClickActive = true;
        mClickIndex = 0;
        mIsDownbeatClick = isDownbeat;

        MetronomeSoundType soundType = static_cast<MetronomeSoundType>(mSoundType.load(std::memory_order_relaxed));
        float durationSec = 0.05f; // default 50ms

        if (soundType == MetronomeSoundType::ClassicWoodblock) {
            durationSec = 0.06f;
            mClickFundamental = isDownbeat ? 1000.0f : 750.0f;
        } else if (soundType == MetronomeSoundType::ModernBeep) {
            durationSec = 0.05f;
            mClickFundamental = isDownbeat ? 1200.0f : 800.0f;
        } else if (soundType == MetronomeSoundType::RetroRimshot) {
            durationSec = 0.04f;
            mClickFundamental = isDownbeat ? 1500.0f : 1000.0f;
        } else if (soundType == MetronomeSoundType::HighContrastDigital) {
            durationSec = 0.015f; // 15ms
            mClickFundamental = isDownbeat ? 2500.0f : 1800.0f;
        }

        mClickLength = static_cast<int>(durationSec * mSampleRate);
    }

    float generateSample(MetronomeSoundType soundType, int sampleIndex, int totalSamples, float fundamental, int32_t sampleRate) {
        float t = static_cast<float>(sampleIndex) / sampleRate;
        float ampEnv = std::max(0.0f, 1.0f - (static_cast<float>(sampleIndex) / totalSamples));

        if (soundType == MetronomeSoundType::ClassicWoodblock) {
            ampEnv = ampEnv * ampEnv; // exponential feel
            float phase1 = 2.0f * static_cast<float>(M_PI) * fundamental * t;
            float phase2 = 2.0f * static_cast<float>(M_PI) * (fundamental * 1.46f) * t;
            float phase3 = 2.0f * static_cast<float>(M_PI) * (fundamental * 2.2f) * t;
            float s = 1.0f * sinf(phase1) + 
                      0.4f * sinf(phase2) * expf(-50.0f * t) + 
                      0.2f * sinf(phase3) * expf(-100.0f * t);
            return std::atan(s * 1.5f) / 1.5f * ampEnv;
        } else if (soundType == MetronomeSoundType::ModernBeep) {
            ampEnv = std::pow(ampEnv, 3.0f); // Fast exponential curve
            return sinf(2.0f * static_cast<float>(M_PI) * fundamental * t) * ampEnv;
        } else if (soundType == MetronomeSoundType::RetroRimshot) {
            ampEnv = std::pow(ampEnv, 4.0f); // Tighter envelope
            float noise = (static_cast<float>(rand()) / RAND_MAX) * 2.0f - 1.0f;
            float noiseAmp = noise * expf(-200.0f * t) * 0.4f;
            float s = sinf(2.0f * static_cast<float>(M_PI) * fundamental * t) * expf(-80.0f * t) + noiseAmp;
            return s * ampEnv;
        } else { // HighContrastDigital
            ampEnv = ampEnv * ampEnv;
            float s = sinf(2.0f * static_cast<float>(M_PI) * fundamental * t);
            s = s + 0.5f * sinf(2.0f * static_cast<float>(M_PI) * (fundamental * 2.0f) * t);
            return (s > 0.0f ? 1.0f : -1.0f) * 0.5f * ampEnv;
        }
    }

    std::atomic<bool> mEnabled{false};
    std::atomic<float> mVolume{0.8f};
    std::atomic<int> mSoundType{1}; // 1 = ModernBeep
    std::atomic<bool> mPlayDuringPlayback{true};
    std::atomic<bool> mPlayDuringRecording{true};
    std::atomic<float> mLatencyCompensationMs{0.0f};

    int32_t mSampleRate = 48000;

    // Click playback state (running on audio thread)
    bool mClickActive = false;
    int mClickIndex = 0;
    int mClickLength = 0;
    float mClickFundamental = 1000.0f;
    bool mIsDownbeatClick = false;
    int64_t mLastStepIndex = -1;
};
