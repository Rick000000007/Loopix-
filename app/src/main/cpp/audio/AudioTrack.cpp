#include "AudioTrack.h"
#include "Utils.h"
#include "SynthNode.h"
#include <string.h>
#include <cmath>

#ifndef M_PI
#define M_PI 3.14159265358979323846
#endif

AudioTrack::AudioTrack(int id) : mId(id) {
    mPluginGraph = std::make_shared<PluginGraph>();
    mRegionEngine = std::make_shared<AudioRegionEngine>();
    mRack = std::make_unique<PluginRack>(mMidiFxChain, mSynthChain, *mPluginGraph); // We'd have to update PluginRack as well!
    mOutputAnalyzer = std::make_shared<Analyzer>();
}

void AudioTrack::prepare(int32_t sampleRate, int32_t bufferSize) {
    int32_t allocSize = std::max(bufferSize, 8192);
    mScratchLeft.resize(allocSize, 0.0f);
    mScratchRight.resize(allocSize, 0.0f);
    mPostFaderLeft.resize(allocSize, 0.0f);
    mPostFaderRight.resize(allocSize, 0.0f);
    mMixInputLeft.resize(allocSize, 0.0f);
    mMixInputRight.resize(allocSize, 0.0f);
    mMixSidechainLeft.resize(allocSize, 0.0f);
    mMixSidechainRight.resize(allocSize, 0.0f);
    mInputLeft.resize(allocSize, 0.0f);
    mInputRight.resize(allocSize, 0.0f);
    
    mMidiFxChain.prepare(sampleRate, bufferSize);
    mSynthChain.prepare(sampleRate, bufferSize);
    
    if (mPluginGraph) {
        mPluginGraph->prepare(sampleRate, bufferSize);
    }
    
    mVolumeParam.init(mVolumeTarget.load(), 20.0f, sampleRate);
    mPanParam.init(mPanTarget.load(), 20.0f, sampleRate);
}

void AudioTrack::processMidi(const MidiEvent& event) {
    mMidiInputBuffer.push_back(event);
}

void AudioTrack::processEvent(const AudioEvent& event) {
    mSynthChain.processEvent(event);
}

void AudioTrack::processInput(const float* interleavedData, int32_t count) {
    int maxFrames = std::min(count, (int32_t)mInputLeft.size());
    for (int i = 0; i < maxFrames; ++i) {
        mInputLeft[i] = interleavedData[i * 2];
        mInputRight[i] = interleavedData[i * 2 + 1];
    }
    mInputFramesAvailable = maxFrames;
}

void AudioTrack::addMixInput(const float* left, const float* right, int32_t frames) {
    int maxFrames = std::min(frames, (int32_t)mMixInputLeft.size());
    for (int i = 0; i < maxFrames; ++i) {
        mMixInputLeft[i] += left[i];
        mMixInputRight[i] += right[i];
    }
}

void AudioTrack::clearMixInput(int32_t frames) {
    int maxFrames = std::min(frames, (int32_t)mMixInputLeft.size());
    memset(mMixInputLeft.data(), 0, maxFrames * sizeof(float));
    memset(mMixInputRight.data(), 0, maxFrames * sizeof(float));
}

void AudioTrack::addSidechainInput(const float* left, const float* right, int32_t frames) {
    int maxFrames = std::min(frames, (int32_t)mMixSidechainLeft.size());
    for (int i = 0; i < maxFrames; ++i) {
        mMixSidechainLeft[i] += left[i];
        mMixSidechainRight[i] += right[i];
    }
}

void AudioTrack::clearSidechainInput(int32_t frames) {
    int maxFrames = std::min(frames, (int32_t)mMixSidechainLeft.size());
    memset(mMixSidechainLeft.data(), 0, maxFrames * sizeof(float));
    memset(mMixSidechainRight.data(), 0, maxFrames * sizeof(float));
}

void AudioTrack::updateSendsSnapshot() {
    auto next = std::make_shared<std::vector<AudioSend>>(mSends);
    mSendsHistory.push_back(next);
    if (mSendsHistory.size() > 16) mSendsHistory.erase(mSendsHistory.begin());
    mSendsSnapshot.store(next.get(), std::memory_order_release);
}

void AudioTrack::addSend(int targetTrackId) {
    std::lock_guard<std::mutex> lock(mSendsMutex);
    for (auto& send : mSends) {
        if (send.targetTrackId == targetTrackId) return;
    }
    mSends.emplace_back(targetTrackId);
    updateSendsSnapshot();
}

void AudioTrack::setSendLevel(int targetTrackId, float level) {
    std::lock_guard<std::mutex> lock(mSendsMutex);
    for (auto& send : mSends) {
        if (send.targetTrackId == targetTrackId) {
            send.sendLevel = level;
            updateSendsSnapshot();
            break;
        }
    }
}

void AudioTrack::setSendSidechain(int targetTrackId, bool isSidechain) {
    std::lock_guard<std::mutex> lock(mSendsMutex);
    for (auto& send : mSends) {
        if (send.targetTrackId == targetTrackId) {
            send.isSidechain = isSidechain;
            updateSendsSnapshot();
            break;
        }
    }
}

void AudioTrack::removeSend(int targetTrackId) {
    std::lock_guard<std::mutex> lock(mSendsMutex);
    for (auto it = mSends.begin(); it != mSends.end(); ++it) {
        if (it->targetTrackId == targetTrackId) {
            mSends.erase(it);
            updateSendsSnapshot();
            break;
        }
    }
}

void AudioTrack::reset() {
    mSynthChain.reset();
    mMidiInputBuffer.clear();
    mInputFramesAvailable = 0;
}

void AudioTrack::process(float* left, float* right, int32_t frames, DspContext& context) {
    if (mScratchLeft.size() < frames) return;
    
    DspContext localContext = context;
    localContext.activeVoices = mTrackType == TrackType::Normal ? 0 : 1;
    
    bool mute = mMute.load(std::memory_order_relaxed);
    if (mute) {
        memset(left, 0, frames * sizeof(float));
        memset(right, 0, frames * sizeof(float));
        memset(mPostFaderLeft.data(), 0, frames * sizeof(float));
        memset(mPostFaderRight.data(), 0, frames * sizeof(float));
        memset(mScratchLeft.data(), 0, frames * sizeof(float));
        memset(mScratchRight.data(), 0, frames * sizeof(float));
        mMidiInputBuffer.clear();
        mInputFramesAvailable = 0;
        return;
    }

    memset(mScratchLeft.data(), 0, frames * sizeof(float));
    memset(mScratchRight.data(), 0, frames * sizeof(float));

    if (mTrackType == TrackType::Normal) {
        // Process MIDI FX Chain
        mProcessedMidiEvents.clear();
        mMidiFxChain.processMidi(mMidiInputBuffer, mProcessedMidiEvents);
        mMidiInputBuffer.clear();

        // Route MIDI to synths
        for (const auto& ev : mProcessedMidiEvents) {
            mSynthChain.processMidi(ev);
        }

        // Process Synths
        mSynthChain.process(mScratchLeft.data(), mScratchRight.data(), frames, localContext);
        
        // Add audio input for monitoring / recording
        if (mInputFramesAvailable > 0) {
            int processInFrames = std::min(frames, mInputFramesAvailable);
            for (int i = 0; i < processInFrames; ++i) {
                mScratchLeft[i] += mInputLeft[i];
                mScratchRight[i] += mInputRight[i];
            }
            mInputFramesAvailable = 0; // Reset for next callback
        }
    }

    // Add Mix Inputs (Sends, Group routing)
    for (int i = 0; i < frames; ++i) {
        mScratchLeft[i] += mMixInputLeft[i];
        mScratchRight[i] += mMixInputRight[i];
    }
    
    // Process FX Graph
    if (mPluginGraph) {
        mPluginGraph->process(mScratchLeft.data(), mScratchRight.data(), frames, localContext);
    }
    
    // Mix Audio Regions into the track
    if (mRegionEngine) {
        mRegionEngine->process(mScratchLeft.data(), mScratchRight.data(), frames, localContext);
    }

    // Gain and Pan
    float volTarget = mVolumeTarget.load(std::memory_order_relaxed);
    float panTarget = mPanTarget.load(std::memory_order_relaxed);
    
    mVolumeParam.setTarget(volTarget);
    mPanParam.setTarget(panTarget);

    float maxL = 0.0f;
    float maxR = 0.0f;

    for (int i = 0; i < frames; ++i) {
        float vol = mVolumeParam.getCurrent();
        float pan = mPanParam.getCurrent();

        float p = (pan + 1.0f) * 0.5f; 
        float panLeft = std::cos(p * (float)M_PI * 0.5f);
        float panRight = std::sin(p * (float)M_PI * 0.5f);

        float pL = Utils::preventDenormal(mScratchLeft[i] * vol * panLeft);
        float pR = Utils::preventDenormal(mScratchRight[i] * vol * panRight);
        
        left[i] = pL;
        right[i] = pR;
        mPostFaderLeft[i] = pL;
        mPostFaderRight[i] = pR;
        
        float aL = std::abs(pL);
        float aR = std::abs(pR);
        if (aL > maxL) maxL = aL;
        if (aR > maxR) maxR = aR;
    }
    
    float currentPeakL = mPeakL.load(std::memory_order_relaxed);
    float currentPeakR = mPeakR.load(std::memory_order_relaxed);
    
    currentPeakL = maxL > currentPeakL ? maxL : currentPeakL * 0.9f;
    currentPeakR = maxR > currentPeakR ? maxR : currentPeakR * 0.9f;

    for (int i = 0; i < frames; ++i) {
        mOutputAnalyzer->process(left[i], right[i]);
    }

    mPeakL.store(currentPeakL, std::memory_order_relaxed);
    mPeakR.store(currentPeakR, std::memory_order_relaxed);
}
