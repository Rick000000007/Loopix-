#pragma once
#include "SynthNode.h"
#include "SampleVoice.h"
#include "TimeStretchEngine.h"
#include "SliceEngine.h"
#include <array>
#include <vector>

class SamplePlayerNode : public SynthNode {
public:
    SamplePlayerNode() {
        for(auto& v : mVoices) v = std::make_unique<SampleVoice>();
    }
    
    std::vector<std::shared_ptr<AudioBuffer>> setPointers(std::shared_ptr<AudioBuffer> buffer, std::shared_ptr<std::vector<SampleSlice>> slices) {
        std::vector<std::shared_ptr<AudioBuffer>> oldBuffers;
        oldBuffers.push_back(mOrigBuffer);
        oldBuffers.push_back(mBuffer);
        mOrigBuffer = buffer;
        mBuffer = buffer;
        mSlices = slices;
        for (auto& v : mVoices) {
            oldBuffers.push_back(v->setBuffer(buffer));
        }
        return oldBuffers;
    }

    void setBuffer(std::shared_ptr<AudioBuffer> buffer) {
        // Manager Thread ONLY
        mOrigBuffer = buffer;
        mBuffer = buffer;
        updateSlices();
        for (auto& v : mVoices) {
            v->setBuffer(buffer);
        }
    }
    
    void setTimestretch(bool stretch, float stretchRatio) {
        mUseTimestretch = stretch;
        stretchRatio = std::clamp(stretchRatio, 0.1f, 10.0f);
        mStretchRatio = stretchRatio;
        if (mUseTimestretch && mOrigBuffer) {
            mBuffer = TimeStretchEngine::processGranular(mOrigBuffer, stretchRatio, 1.0f); // Stretch without pitch shift
            for (auto& v : mVoices) {
                v->setBuffer(mBuffer);
            }
        } else if (!mUseTimestretch && mOrigBuffer) {
            mBuffer = mOrigBuffer;
            for (auto& v : mVoices) {
                v->setBuffer(mBuffer);
            }
        }
    }

    void setDrumChopMode(bool chop) {
        mChopMode = chop;
        updateSlices();
    }
    
    void updateSlices() {
        if (!mOrigBuffer) return;
        auto newSlices = std::make_shared<std::vector<SampleSlice>>(SliceEngine::detectTransients(mOrigBuffer, 0.05f));
        mSlices = newSlices;
    }
    
    void process(float* left, float* right, int32_t frames, DspContext& context) override {
        // Evaluate block modulation
        mPatch.modMatrix.updateCache();
        
        float p_attack = mPatch.attack.load(std::memory_order_relaxed);
        float p_decay = mPatch.decay.load(std::memory_order_relaxed);
        float p_sustain = mPatch.sustain.load(std::memory_order_relaxed);
        float p_release = mPatch.release.load(std::memory_order_relaxed);

        FilterType fType = static_cast<FilterType>(mPatch.filterMode.load(std::memory_order_relaxed) % 4);
        float cutoffBase = mPatch.cutoff.load(std::memory_order_relaxed);
        float resonance = mPatch.resonance.load(std::memory_order_relaxed);
        
        // Evaluate global LFOs
        float globalModSources[(int)ModMatrixSource::COUNT] = {0.0f};
        for (int i = 0; i < 4; ++i) {
            LfoParameters p;
            if (i == 0) { p.rate = mPatch.multiLfoRate0.load(); p.waveform = mPatch.multiLfoWaveform0.load(); }
            else if (i == 1) { p.rate = mPatch.multiLfoRate1.load(); p.waveform = mPatch.multiLfoWaveform1.load(); }
            else if (i == 2) { p.rate = mPatch.multiLfoRate2.load(); p.waveform = mPatch.multiLfoWaveform2.load(); }
            else if (i == 3) { p.rate = mPatch.multiLfoRate3.load(); p.waveform = mPatch.multiLfoWaveform3.load(); }
            p.depth = 1.0f;
            mGlobalLfos[i].setParameters(p);
            mGlobalLfos[i].setTempo(context.tempo);
            globalModSources[(int)ModMatrixSource::LFO1 + i] = mGlobalLfos[i].process();
        }
        
        // Use simplified LFO system from sampler patch
        float lfoRate = mPatch.lfoRate.load(std::memory_order_relaxed);
        int lfoWave = mPatch.lfoWaveform.load(std::memory_order_relaxed);
        float lfoDepth = mPatch.lfoDepthCutoff.load(std::memory_order_relaxed);
        int lfoDest = mPatch.samplerLfoDest.load(std::memory_order_relaxed);
        
        LfoParameters sp;
        sp.rate = lfoRate;
        sp.waveform = lfoWave;
        sp.depth = 1.0f;
        mGlobalLfos[0].setParameters(sp);
        float samplerLfo = mGlobalLfos[0].process(); // -1 to 1
        
        float cutoffLfo = (lfoDest == 2) ? samplerLfo * lfoDepth * 10000.0f : 0.0f;
        float pitchLfo = (lfoDest == 1) ? samplerLfo * lfoDepth * 24.0f : 0.0f;
        float ampLfo = (lfoDest == 3) ? (1.0f - (samplerLfo * 0.5f + 0.5f) * lfoDepth) : 1.0f; // VCA dimming
        // pan can be done at voice level or mix out. Since it's a stereo output from process, doing it at mix is easier
        float panLfo = (lfoDest == 4) ? samplerLfo * lfoDepth : 0.0f;
        
        float cutoff = std::clamp(cutoffBase + cutoffLfo, 20.0f, 20000.0f);
        
        float tune = mPatch.oscADetune.load(std::memory_order_relaxed);     // Coarse tune mapped here
        float fineTune = mPatch.oscBDetune.load(std::memory_order_relaxed); // Fine tune
        
        for (auto& v : mVoices) {
            if (v->isActive()) {
                v->setADSR(p_attack, p_decay, p_sustain, p_release);
                v->setFilter(fType, cutoff, resonance);
                v->setTuning(tune + pitchLfo, fineTune);
                v->process(left, right, frames);
            }
        }
        
        // Apply Global Amp / Pan modifiers
        if (lfoDest == 3 || lfoDest == 4) {
            float panL = std::clamp(1.0f - panLfo, 0.0f, 1.0f);
            float panR = std::clamp(1.0f + panLfo, 0.0f, 1.0f);
            for (int i = 0; i < frames; ++i) {
                left[i] = left[i] * ampLfo * panL;
                right[i] = right[i] * ampLfo * panR;
            }
        }
        
        // Output FX
        for (int i = 0; i < 16; ++i) {
            int fxId = mPatch.fxOrder[i].load(std::memory_order_relaxed);
            if (fxId > 0 && fxId < 14 && mStudioFxRack[fxId]) {
                FxNode* fx = mStudioFxRack[fxId].get();
                // Map a few
                if (fxId == 1) {
                    fx->setParameter(0, std::clamp(mPatch.distortionDrive.load(), 0.0f, 1.0f));
                    fx->setParameter(1, std::clamp(mPatch.distortionMix.load(), 0.0f, 1.0f));
                } else if (fxId == 2) {
                    fx->setParameter(0, std::clamp(mPatch.chorusRate.load(), 0.1f, 10.0f));
                    fx->setParameter(1, std::clamp(mPatch.chorusDepth.load(), 0.1f, 1.0f));
                    fx->setParameter(2, std::clamp(mPatch.chorusMix.load(), 0.0f, 1.0f));
                } else if (fxId == 3) {
                    fx->setParameter(1, std::clamp(mPatch.delayFeedback.load(), 0.0f, 0.99f));
                    fx->setParameter(2, std::clamp(mPatch.delayMix.load(), 0.0f, 1.0f));
                } else if (fxId == 4) {
                    fx->setParameter(0, std::clamp(mPatch.reverbDecay.load(), 0.1f, 10.0f));
                    fx->setParameter(1, std::clamp(mPatch.reverbMix.load(), 0.0f, 1.0f));
                }
                fx->process(left, right, frames, context);
            }
        }
    }
    
    void processMidi(const MidiEvent& event) override {
        if (event.type == MidiEventType::NoteOn && event.velocity > 0.0f) {
            int maxPoly = std::clamp(mPatch.maxPolyphony.load(), 1, 64);
            int activeCount = 0;
            SampleVoice* oldestVoice = nullptr;
            float oldestEnvelope = 2.0f;
            
            for (auto& v : mVoices) {
                if (v->isActive()) {
                    activeCount++;
                    // Basic heuristic: lowest envelope is closest to dying, or steal lowest
                    if (v->getEnvelope() < oldestEnvelope) {
                        oldestEnvelope = v->getEnvelope();
                        oldestVoice = v.get();
                    }
                }
            }
            
            SampleVoice* targetVoice = nullptr;
            if (activeCount >= maxPoly) {
                targetVoice = oldestVoice;
            } else {
                for (auto& v : mVoices) {
                    if (!v->isActive()) {
                        targetVoice = v.get();
                        break;
                    }
                }
                if (!targetVoice && !mVoices.empty()) targetVoice = mVoices[0].get(); // Failsafe
            }
            
            if (targetVoice) {
                targetVoice->setNote(event.note);
                if (mChopMode && mSlices && !mSlices->empty()) {
                    int sliceIdx = event.note % mSlices->size();
                    auto& slice = (*mSlices)[sliceIdx];
                    targetVoice->setRegion(slice.startFrame, slice.endFrame, false);
                    targetVoice->start(0.0f, event.velocity); // No pitch shift for chops
                } else {
                    float pitchOffset = static_cast<float>(event.note - 60); // Assuming root is C4
                    targetVoice->setRegion(0.0, mBuffer ? mBuffer->getNumFrames() : 0.0, mLoopMode);
                    targetVoice->start(pitchOffset, event.velocity);
                }
            }
        } else if (event.type == MidiEventType::NoteOff) {
            if (!mChopMode) {
                 for (auto& v : mVoices) {
                     if (v->isActive() && v->getNote() == event.note) {
                         v->stop();
                     }
                 }
            }
        }
    }

    void processEvent(const AudioEvent& event) override {
        SynthNode::processEvent(event);
    }

    void reset() override {
        for (auto& v : mVoices) {
            v->stop();
        }
    }

    void setLoopMode(bool loop) {
        mLoopMode = loop;
    }

private:
    std::array<std::unique_ptr<SampleVoice>, 64> mVoices;
    std::shared_ptr<AudioBuffer> mOrigBuffer;
    std::shared_ptr<AudioBuffer> mBuffer;
    std::shared_ptr<std::vector<SampleSlice>> mSlices;
    
    bool mChopMode = false;
    bool mLoopMode = false;
    bool mUseTimestretch = false;
    float mStretchRatio = 1.0f;
};

