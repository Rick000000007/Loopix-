#include "AudioRegionEngine.h"
#include "DspContext.h"
#include <algorithm>

void AudioRegionEngine::updateSnapshot() {
    auto next = std::make_shared<std::vector<std::shared_ptr<AudioRegion>>>(mRegions);
    mHistory.push_back(next);
    if (mHistory.size() > 16) mHistory.erase(mHistory.begin());
    mSnapshot.store(next.get(), std::memory_order_release);
}

void AudioRegionEngine::addRegion(std::shared_ptr<AudioRegion> region) {
    if (!region) return;
    std::lock_guard<std::mutex> lock(mMutex);
    mRegions.push_back(region);
    updateSnapshot();
}

void AudioRegionEngine::removeRegion(int index) {
    std::lock_guard<std::mutex> lock(mMutex);
    if (index >= 0 && (size_t)index < mRegions.size()) {
        mRegions.erase(mRegions.begin() + index);
        updateSnapshot();
    }
}

void AudioRegionEngine::clearRegions() {
    std::lock_guard<std::mutex> lock(mMutex);
    mRegions.clear();
    updateSnapshot();
}

bool AudioRegionEngine::splitRegion(int index, double splitBeat) {
    std::lock_guard<std::mutex> lock(mMutex);
    if (index < 0 || (size_t)index >= mRegions.size()) return false;
    
    auto region = mRegions[index];
    if (splitBeat <= region->getStartBeat() || splitBeat >= region->getEndBeat()) {
        return false; // Split point out of bounds
    }

    double firstHalfDuration = splitBeat - region->getStartBeat();
    double secondHalfDuration = region->getEndBeat() - splitBeat;

    // Create the second region sharing the same underlying buffer (non-destructive)
    auto region2 = std::make_shared<AudioRegion>(region->getAudioBuffer(), splitBeat, secondHalfDuration);
    
    // Calculate the source start offset for the second clip
    double originalSourceStart = region->getSourceStartBeat();
    region2->setSourceStartBeat(originalSourceStart + firstHalfDuration);
    region2->setClipGain(region->getClipGain());

    // Adjust the duration of the first region
    region->setDurationBeats(firstHalfDuration);

    // Insert the new region immediately after the original
    mRegions.insert(mRegions.begin() + index + 1, region2);
    
    updateSnapshot();
    return true;
}

bool AudioRegionEngine::mergeRegions(int index1, int index2) {
    // Basic implementation: if they share the same source buffer and are adjacent, we can merge
    std::lock_guard<std::mutex> lock(mMutex);
    if (index1 >= mRegions.size() || index2 >= mRegions.size() || index1 == index2) return false;
    
    // Sort so r1 is before r2
    int i1 = std::min(index1, index2);
    int i2 = std::max(index1, index2);
    
    auto r1 = mRegions[i1];
    auto r2 = mRegions[i2];
    
    if (r1->getAudioBuffer() != r2->getAudioBuffer()) return false; // Need actual render bounce to merge different buffers
    if (std::abs(r1->getEndBeat() - r2->getStartBeat()) > 0.001) return false; // Must be adjacent

    double expectedR2Source = r1->getSourceStartBeat() + r1->getDurationBeats();
    if (std::abs(r2->getSourceStartBeat() - expectedR2Source) > 0.001) return false; // Must be contiguous in source
    
    // Perform merge
    r1->setDurationBeats(r1->getDurationBeats() + r2->getDurationBeats());
    
    // Remove r2
    mRegions.erase(mRegions.begin() + i2);
    updateSnapshot();
    return true;
}

std::vector<std::shared_ptr<AudioRegion>> AudioRegionEngine::getRegionsSnapshot() const {
    std::lock_guard<std::mutex> lock(mMutex);
    return mRegions;
}

void AudioRegionEngine::setRegionsSnapshot(const std::vector<std::shared_ptr<AudioRegion>>& regions) {
    std::lock_guard<std::mutex> lock(mMutex);
    mRegions = regions;
    updateSnapshot();
}

void AudioRegionEngine::applyCrossfade(int leftRegionIndex, int rightRegionIndex, double overlapBeats, FadeType fadeType) {
    std::lock_guard<std::mutex> lock(mMutex);
    if (leftRegionIndex >= mRegions.size() || rightRegionIndex >= mRegions.size()) return;
    
    auto left = mRegions[leftRegionIndex];
    auto right = mRegions[rightRegionIndex];
    
    // Make sure right starts before left ends, overlapping exactly by overlapBeats
    // Normally, the timeline handles the positioning. For an edit, the user aligns them and requests crossfade.
    // We just set the fades lengths.
    left->setFadeOut(overlapBeats, fadeType);
    right->setFadeIn(overlapBeats, fadeType);
    updateSnapshot();
}

void AudioRegionEngine::process(float* left, float* right, int32_t frames, const DspContext& context) {
    if (!context.isPlaying) return;

    auto* snapshot = mSnapshot.load(std::memory_order_acquire);
    if (!snapshot) return;
    
    double blockStartBeat = context.currentBeat;
    double blockEndBeat = blockStartBeat + (context.beatsPerSample * frames);

    auto renderRegionSlice = [&](std::shared_ptr<AudioRegion>& region, double playStartBeat, double playEndBeat, int frameOffset, int numFrames) {
        if (!region || !region->getAudioBuffer()) return;
        
        double regionStartBeat = region->getStartBeat();
        double sourceStartBeat = region->getSourceStartBeat();
        double pitchShift = region->getPitchShift();

        auto buffer = region->getAudioBuffer();
        int numChannels = buffer->getNumChannels();
        const float* srcL = buffer->getReadPointer(0);
        const float* srcR = buffer->getReadPointer(numChannels > 1 ? 1 : 0);
        int bufferSamples = buffer->getNumFrames();
        int sampleRate = buffer->getSampleRate();
        
        // Ensure valid sample rate to prevent division by zero
        if (sampleRate <= 0) sampleRate = 48000;

        double currentBeat = playStartBeat;
        double speedRatio = std::pow(2.0, pitchShift / 12.0);
        
        // A naive conversion: 
        // Samples per beat in the original file: sampleRate * (60.0 / context.tempo).
        // Let's abstract sourceSample.
        double samplesPerBeat = sampleRate * (60.0 / context.tempo);

        for (int i = 0; i < numFrames; i++) {
            double relativeBeat = currentBeat - regionStartBeat;
            double sourceBeat = sourceStartBeat + relativeBeat * speedRatio;

            float sampleL = 0.0f;
            float sampleR = 0.0f;

            // Simple nearest neighbor or linear interpolation.
            double sourceSampleIdxd = sourceBeat * samplesPerBeat;
            int sampleIndex = static_cast<int>(sourceSampleIdxd);

            if (sampleIndex >= 0 && sampleIndex < bufferSamples) {
                sampleL = srcL[sampleIndex];
                sampleR = srcR[sampleIndex];
            }

            float gain = region->getGainAt(relativeBeat);
            left[frameOffset + i] += sampleL * gain;
            right[frameOffset + i] += sampleR * gain;

            currentBeat += context.beatsPerSample;
        }
    };

    for (auto& region : *snapshot) {
        double rStart = region->getStartBeat();
        double rEnd = region->getEndBeat();

        if (rEnd > blockStartBeat && rStart < blockEndBeat) {
            double playStartBeat = std::max(rStart, blockStartBeat);
            double playEndBeat = std::min(rEnd, blockEndBeat);
            
            int frameOffset = static_cast<int>((playStartBeat - blockStartBeat) / context.beatsPerSample);
            int framesToRender = static_cast<int>((playEndBeat - playStartBeat) / context.beatsPerSample);
            
            if (frameOffset < 0) { framesToRender += frameOffset; frameOffset = 0; }
            if (frameOffset + framesToRender > frames) framesToRender = frames - frameOffset;

            if (framesToRender > 0) {
                renderRegionSlice(region, playStartBeat, playEndBeat, frameOffset, framesToRender);
            }
        }

        if (context.isLooping && blockEndBeat > context.loopEndBeat) {
            double wrappedEndBeat = context.loopStartBeat + (blockEndBeat - context.loopEndBeat);
            if (rEnd > context.loopStartBeat && rStart < wrappedEndBeat) {
                double playStartBeat = std::max(rStart, context.loopStartBeat);
                double playEndBeat = std::min(rEnd, wrappedEndBeat);
                
                int frameOffset = static_cast<int>((context.loopEndBeat - blockStartBeat) / context.beatsPerSample) 
                                + static_cast<int>((playStartBeat - context.loopStartBeat) / context.beatsPerSample);
                                
                int framesToRender = static_cast<int>((playEndBeat - playStartBeat) / context.beatsPerSample);

                if (frameOffset < 0) { framesToRender += frameOffset; frameOffset = 0; }
                if (frameOffset + framesToRender > frames) framesToRender = frames - frameOffset;

                if (framesToRender > 0) {
                    renderRegionSlice(region, playStartBeat, playEndBeat, frameOffset, framesToRender);
                }
            }
        }
    }
}

