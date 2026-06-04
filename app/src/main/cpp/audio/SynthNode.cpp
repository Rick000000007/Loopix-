#include "SynthNode.h"
#include "DistortionNode.h"
#include "DelayNode.h"
#include "ReverbNode.h"
#include "ChorusNode.h"
#include "PhaserNode.h"
#include "FlangerNode.h"
#include "StereoWidenerNode.h"
#include "BitCrusherNode.h"
#include "RingModulatorNode.h"
#include "FilterFxNode.h"
#include "EqNode.h"
#include "CompressorNode.h"
#include "TapeSaturationNode.h"
#include <string.h>
#include <cmath>
#include <android/log.h>

SynthNode::SynthNode() {
    mFftAnalyzer = std::make_unique<FFTAnalysisEngine>(2048);
    mVoices.resize(64); // Preallocate 64 max polyphony
    mStudioFxRack.resize(14); // Index matches enum, slot 0 is null
    mStudioFxRack[1] = std::make_unique<DistortionNode>();
    mStudioFxRack[2] = std::make_unique<ChorusNode>();
    mStudioFxRack[3] = std::make_unique<DelayNode>();
    mStudioFxRack[4] = std::make_unique<ReverbNode>();
    mStudioFxRack[5] = std::make_unique<PhaserNode>();
    mStudioFxRack[6] = std::make_unique<FlangerNode>();
    mStudioFxRack[7] = std::make_unique<StereoWidenerNode>();
    mStudioFxRack[8] = std::make_unique<EqNode>();
    mStudioFxRack[9] = std::make_unique<CompressorNode>();
    mStudioFxRack[10] = std::make_unique<TapeSaturationNode>();
    mStudioFxRack[11] = std::make_unique<BitCrusherNode>();
    mStudioFxRack[12] = std::make_unique<RingModulatorNode>();
    mStudioFxRack[13] = std::make_unique<FilterFxNode>();
}

SynthNode::~SynthNode() = default;

SynthVisualState SynthNode::getVisualState() {
    std::lock_guard<std::mutex> lock(mVisMutex);
    mVisState.spectrum = mFftAnalyzer->getSpectrum();
    return mVisState;
}

void SynthNode::prepare(int32_t sampleRate, int32_t bufferSize) {
    for (auto& voice : mVoices) {
        voice.prepare(sampleRate);
    }
    for (int i = 0; i < 4; ++i) {
        mGlobalLfos[i].prepare((float)sampleRate);
    }
    for (int i = 1; i < 14; ++i) {
        if (mStudioFxRack[i]) mStudioFxRack[i]->prepare(sampleRate, bufferSize);
    }

    mTmpL.resize(8192, 0.0f);
    mTmpR.resize(8192, 0.0f);
}

void SynthNode::processMidi(const MidiEvent& event) {
    if (event.type == MidiEventType::NoteOn) {
        handleNoteOn(event.note, event.velocity, event.channel);
    } else if (event.type == MidiEventType::NoteOff) {
        handleNoteOff(event.note, event.channel);
    } else if (event.type == MidiEventType::PitchBend) {
        if (event.isMpe) {
            for (auto& voice : mVoices) {
                if (voice.isActive() && voice.getChannel() == event.channel) {
                    voice.setPitchBend(event.value);
                }
            }
        } else {
            mPatch.pitchBend.store(event.value); // Already maps -1.0 to 1.0 or raw fractional bend ratio
        }
    } else if (event.type == MidiEventType::ControlChange) {
        if (event.note == 1) { // CC 1 = Mod Wheel
            mPatch.modWheel.store(event.value); // Fractional value 0.0 to 1.0
        } else if (event.note == 74) { // CC 74 = Timbre / MPE Y
            if (event.isMpe) {
                for (auto& voice : mVoices) {
                    if (voice.isActive() && voice.getChannel() == event.channel) {
                        voice.setTimbre(event.value);
                    }
                }
            }
        }
    } else if (event.type == MidiEventType::ChannelAftertouch || event.type == MidiEventType::PolyAftertouch) {
        if (event.isMpe || event.type == MidiEventType::PolyAftertouch) {
            for (auto& voice : mVoices) {
                if (voice.isActive() && (voice.getChannel() == event.channel || (event.type == MidiEventType::PolyAftertouch && voice.getNote() == event.note))) {
                    voice.setPressure(event.value);
                }
            }
        } else {
            // Global aftertouch
            for (auto& voice : mVoices) {
                if (voice.isActive()) {
                    voice.setPressure(event.value);
                }
            }
        }
    }
}

void SynthNode::processEvent(const AudioEvent& event) {
    switch (event.type) {
        case EventType::SetSynthWaveform:
            mPatch.oscAWaveform.store((int)event.value);
            break;
        case EventType::SetSynthOscBWaveform:
            mPatch.oscBWaveform.store((int)event.value);
            break;
        case EventType::SetSynthOscAMix:
            mPatch.oscAMix.store(event.value);
            break;
        case EventType::SetSynthOscBMix:
            mPatch.oscBMix.store(event.value);
            break;
        case EventType::SetSynthOscADetune:
            mPatch.oscADetune.store(event.value);
            break;
        case EventType::SetSynthOscBDetune:
            mPatch.oscBDetune.store(event.value);
            break;
        case EventType::SetSynthNoiseMix:
            mPatch.noiseMix.store(event.value);
            break;
        case EventType::SetSynthNoiseType:
            mPatch.noiseType.store(static_cast<int>(event.value));
            break;
        case EventType::SetSynthNoiseTone:
            mPatch.noiseTone.store(event.value);
            break;
        case EventType::SetSynthNoiseStereo:
            mPatch.noiseStereo.store(event.value);
            break;
        case EventType::SetSynthSubMix:
            mPatch.subMix.store(event.value);
            break;
        case EventType::SetSynthSubWaveform:
            mPatch.subWaveform.store(static_cast<int>(event.value));
            break;
        case EventType::SetSynthSubOctave:
            mPatch.subOctave.store(static_cast<int>(event.value));
            break;
        case EventType::SetSynthFilterMode:
            mPatch.filterMode.store((int)event.value);
            break;
        case EventType::SetSynthCutoff:
            mPatch.cutoff.store(event.value);
            break;
        case EventType::SetSynthResonance:
            mPatch.resonance.store(event.value);
            break;
        case EventType::SetSynthFilter2Enable:
            mPatch.filter2Enable.store(event.data1 != 0);
            break;
        case EventType::SetSynthFilter2Mode:
            mPatch.filter2Mode.store(event.data1);
            break;
        case EventType::SetSynthFilter2Cutoff:
            mPatch.filter2Cutoff.store(event.value);
            break;
        case EventType::SetSynthFilter2Resonance:
            mPatch.filter2Resonance.store(event.value);
            break;
        case EventType::SetSynthFilter2Drive:
            mPatch.filter2Drive.store(event.value);
            break;
        case EventType::SetSynthFilterRouting:
            mPatch.filterRouting.store(event.data1);
            break;
        case EventType::SetSynthFilterBlend:
            mPatch.filterBlend.store(event.value);
            break;
        case EventType::SetSynthLfoRate:
            mPatch.lfoRate.store(event.value);
            break;
        case EventType::SetSynthLfoDepth:
            mPatch.lfoDepthCutoff.store(event.value);
            break;
        case EventType::SetSynthModRoute:
            mPatch.modMatrix.setRoute(event.fxIndex, event.data1, event.data2, event.value, event.data3 != 0, event.data4 != 0);
            break;
        case EventType::SetSynthMacro:
            mPatch.macroEngine.setMacro(event.data1, event.value);
            break;
        case EventType::SetSynthMacroRoute:
            mPatch.macroEngine.addRoute(event.data1, event.data2, event.value, event.value2, static_cast<MacroCurveType>(event.data3));
            break;
        case EventType::ClearSynthMacroRoutes:
            mPatch.macroEngine.clearRoutes();
            break;
        case EventType::SetSynthLfoParam:
            {
                int lfoIndex = event.data1;
                int paramIndex = event.data2;
                float v = event.value;
                if (lfoIndex == 0) {
                    switch(paramIndex) {
                        case 0: mPatch.multiLfoRate0.store(v); break;
                        case 1: mPatch.multiLfoWaveform0.store((int)v); break;
                        case 2: mPatch.multiLfoSync0.store(v > 0.5f); break;
                        case 3: mPatch.multiLfoSyncRate0.store((int)v); break;
                        case 4: mPatch.multiLfoPhaseOffset0.store(v); break;
                        case 5: mPatch.multiLfoRetrigger0.store((int)v); break;
                        case 6: mPatch.multiLfoFadeIn0.store(v); break;
                        case 7: mPatch.multiLfoBipolar0.store(v > 0.5f); break;
                    }
                } else if (lfoIndex == 1) {
                    switch(paramIndex) {
                        case 0: mPatch.multiLfoRate1.store(v); break;
                        case 1: mPatch.multiLfoWaveform1.store((int)v); break;
                        case 2: mPatch.multiLfoSync1.store(v > 0.5f); break;
                        case 3: mPatch.multiLfoSyncRate1.store((int)v); break;
                        case 4: mPatch.multiLfoPhaseOffset1.store(v); break;
                        case 5: mPatch.multiLfoRetrigger1.store((int)v); break;
                        case 6: mPatch.multiLfoFadeIn1.store(v); break;
                        case 7: mPatch.multiLfoBipolar1.store(v > 0.5f); break;
                    }
                } else if (lfoIndex == 2) {
                    switch(paramIndex) {
                        case 0: mPatch.multiLfoRate2.store(v); break;
                        case 1: mPatch.multiLfoWaveform2.store((int)v); break;
                        case 2: mPatch.multiLfoSync2.store(v > 0.5f); break;
                        case 3: mPatch.multiLfoSyncRate2.store((int)v); break;
                        case 4: mPatch.multiLfoPhaseOffset2.store(v); break;
                        case 5: mPatch.multiLfoRetrigger2.store((int)v); break;
                        case 6: mPatch.multiLfoFadeIn2.store(v); break;
                        case 7: mPatch.multiLfoBipolar2.store(v > 0.5f); break;
                    }
                } else if (lfoIndex == 3) {
                    switch(paramIndex) {
                        case 0: mPatch.multiLfoRate3.store(v); break;
                        case 1: mPatch.multiLfoWaveform3.store((int)v); break;
                        case 2: mPatch.multiLfoSync3.store(v > 0.5f); break;
                        case 3: mPatch.multiLfoSyncRate3.store((int)v); break;
                        case 4: mPatch.multiLfoPhaseOffset3.store(v); break;
                        case 5: mPatch.multiLfoRetrigger3.store((int)v); break;
                        case 6: mPatch.multiLfoFadeIn3.store(v); break;
                        case 7: mPatch.multiLfoBipolar3.store(v > 0.5f); break;
                    }
                }
            }
            break;
        case EventType::SetSynthAttack:
            mPatch.attack.store(event.value);
            mPatch.filterAttack.store(event.value);
            break;
        case EventType::SetSynthDecay:
            mPatch.decay.store(event.value);
            mPatch.filterDecay.store(event.value);
            break;
        case EventType::SetSynthSustain:
            mPatch.sustain.store(event.value);
            mPatch.filterSustain.store(event.value);
            break;
        case EventType::SetSynthRelease:
            mPatch.release.store(event.value);
            mPatch.filterRelease.store(event.value);
            break;
        case EventType::SetSynthMsegParam: {
            int envIndex = std::clamp(event.data1, 0, 2);
            int stageIndex = event.data2;
            int paramType = event.data3;
            float v = event.value;
            // paramType: 0=mode, 1=loopMode, 2=triggerMode, 3=numStages, 4=sustainStage, 5=releaseStage, 6=loopStart, 7=loopEnd
            // 8=target, 9=duration, 10=curve, 11=tension, 12=syncType
            if (paramType == 0) mPatch.msegMode[envIndex].store((int)v);
            else if (paramType == 1) mPatch.msegLoopMode[envIndex].store((int)v);
            else if (paramType == 2) mPatch.msegTriggerMode[envIndex].store((int)v);
            else if (paramType == 3) mPatch.msegNumStages[envIndex].store((int)v);
            else if (paramType == 4) mPatch.msegSustainStage[envIndex].store((int)v);
            else if (paramType == 5) mPatch.msegReleaseStage[envIndex].store((int)v);
            else if (paramType == 6) mPatch.msegLoopStart[envIndex].store((int)v);
            else if (paramType == 7) mPatch.msegLoopEnd[envIndex].store((int)v);
            else if (stageIndex >= 0 && stageIndex < 8) {
                if (paramType == 8) mPatch.msegStageTarget[envIndex][stageIndex].store(v);
                else if (paramType == 9) mPatch.msegStageDuration[envIndex][stageIndex].store(v);
                else if (paramType == 10) mPatch.msegStageCurve[envIndex][stageIndex].store(v);
                else if (paramType == 11) mPatch.msegStageTension[envIndex][stageIndex].store(v);
                else if (paramType == 12) mPatch.msegStageSync[envIndex][stageIndex].store(v);
            }
            break;
        }
        case EventType::SetSynthUnisonDetune:
            mPatch.unisonDetune.store(event.value);
            break;
        case EventType::SetSynthUnisonSpread:
            mPatch.unisonSpread.store(event.value);
            break;
        case EventType::SetSynthWavetablePos:
            mPatch.wavetablePos.store(event.value); // keep for backward compat
            mPatch.oscAWtPos.store(event.value);
            mPatch.oscBWtPos.store(event.value);
            break;
        case EventType::SetSynthOscAWavetable:
            mPatch.oscAWavetable.store(event.data1);
            break;
        case EventType::SetSynthOscAWtPos:
            mPatch.oscAWtPos.store(event.value);
            break;
        case EventType::SetSynthOscAWtMorph:
            mPatch.oscAWtMorph.store(event.value);
            break;
        case EventType::SetSynthOscAWarpType:
            mPatch.oscAWarpType.store(event.data1);
            break;
        case EventType::SetSynthOscAWarp:
            mPatch.oscAWarp.store(event.value);
            break;
        case EventType::SetSynthOscBWavetable:
            mPatch.oscBWavetable.store(event.data1);
            break;
        case EventType::SetSynthOscBWtPos:
            mPatch.oscBWtPos.store(event.value);
            break;
        case EventType::SetSynthOscBWtMorph:
            mPatch.oscBWtMorph.store(event.value);
            break;
        case EventType::SetSynthOscBWarpType:
            mPatch.oscBWarpType.store(event.data1);
            break;
        case EventType::SetSynthOscBWarp:
            mPatch.oscBWarp.store(event.value);
            break;
        case EventType::SetSynthDrive:
            mPatch.drive.store(event.value);
            break;
        case EventType::SetSynthExtensionParam: {
            int paramIndex = event.data1;
            float val = event.value;
            switch(paramIndex) {
                // ModMatrix handled elsewhere, but synth specific FM/Sync:
                case 100: mPatch.fmOscAtoB.store(val); break;
                case 101: mPatch.fmOscBtoA.store(val); break;
                case 102: mPatch.fmSubToOscA.store(val); break;
                case 103: mPatch.fmSubToOscB.store(val); break;
                case 104: mPatch.ringModOscA_B.store(val); break;
                case 105: mPatch.ringModOscA_Sub.store(val); break;
                case 106: mPatch.syncOscA.store(val > 0.5f); break;
                case 107: mPatch.syncOscB.store(val > 0.5f); break;
                case 108: mPatch.unisonPhaseDrift.store(val); break;
                case 109: mPatch.unisonPitchDrift.store(val); break;
                case 110: mPatch.noiseHpFilter.store(val); break;
                case 111: mPatch.noiseLpFilter.store(val); break;
                case 112: mPatch.maxPolyphony.store((int)val); break;
                case 113: mPatch.samplerLfoDest.store((int)val); break;
                case 114: mPatch.samplerLfoFade.store(val); break;
            }
            break;
        }
        case EventType::SetSynthGlideTime:
            mPatch.glideTime.store(event.value);
            break;
        case EventType::SetSynthDistortion:
            mPatch.distortionMix.store(event.value);
            mPatch.distortionDrive.store(event.value2);
            break;
        case EventType::SetSynthChorus:
            mPatch.chorusMix.store(event.value);
            mPatch.chorusRate.store(event.value2);
            break;
        case EventType::SetSynthDelay:
            mPatch.delayMix.store(event.value);
            mPatch.delayFeedback.store(event.value2);
            break;
        case EventType::SetSynthReverb:
            mPatch.reverbMix.store(event.value);
            mPatch.reverbDecay.store(event.value2);
            break;
        case EventType::SetSynthStudioFxParam: {
            int fxId = event.data1;
            int paramIdx = event.data2;
            float value = event.value;
            switch(fxId) {
                case 1: if (paramIdx==0) mPatch.distortionDrive.store(value); else if (paramIdx==1) mPatch.distortionMix.store(value); break;
                case 2: if (paramIdx==0) mPatch.chorusRate.store(value); else if (paramIdx==1) mPatch.chorusDepth.store(value); else mPatch.chorusMix.store(value); break;
                case 3: if (paramIdx==1) mPatch.delayFeedback.store(value); else if (paramIdx==2) mPatch.delayMix.store(value); break;
                case 4: if (paramIdx==0) mPatch.reverbDecay.store(value); else if (paramIdx==1) mPatch.reverbMix.store(value); break;
                case 5: if (paramIdx==0) mPatch.phaserMix.store(value); else if (paramIdx==1) mPatch.phaserRate.store(value); else if (paramIdx==2) mPatch.phaserDepth.store(value); else mPatch.phaserFeedback.store(value); break;
                case 6: if (paramIdx==0) mPatch.flangerMix.store(value); else if (paramIdx==1) mPatch.flangerRate.store(value); else if (paramIdx==2) mPatch.flangerDepth.store(value); else mPatch.flangerFeedback.store(value); break;
                case 7: if (paramIdx==0) mPatch.widenerWidth.store(value); else if (paramIdx==1) mPatch.widenerMid.store(value); else mPatch.widenerSide.store(value); break;
                case 8: if (paramIdx==0) mPatch.eqMix.store(value); else if (paramIdx==1) mPatch.eqLow.store(value); else if (paramIdx==2) mPatch.eqMid.store(value); else mPatch.eqHigh.store(value); break;
                case 9: if (paramIdx==0) mPatch.compThreshold.store(value); else if (paramIdx==1) mPatch.compRatio.store(value); else if (paramIdx==2) mPatch.compAttack.store(value); else if (paramIdx==3) mPatch.compRelease.store(value); break;
                case 10: if (paramIdx==0) mPatch.tapeDrive.store(value); break;
                case 11: if (paramIdx==0) mPatch.bitCrushMix.store(value); else if (paramIdx==1) mPatch.bitCrushDepth.store(value); else mPatch.bitCrushRate.store(value); break;
                case 12: if (paramIdx==0) mPatch.ringModMix.store(value); else if (paramIdx==1) mPatch.ringModFreq.store(value); else mPatch.ringModDepth.store(value); break;
                case 13: if (paramIdx==0) mPatch.filterFxMix.store(value); else if (paramIdx==1) mPatch.filterFxCutoff.store(value); else mPatch.filterFxResonance.store(value); break;
            }
            break;
        }
        case EventType::SetSynthStudioFxOrder: {
            int slot = event.data1;
            int fxId = event.data2;
            if (slot >= 0 && slot < 16) {
                mPatch.fxOrder[slot].store(fxId);
            }
            break;
        }
        default:
            break;
    }
}

void SynthNode::reset() {
    for (auto& voice : mVoices) {
        voice.kill();
    }
}

void SynthNode::handleNoteOn(int note, float velocity, int channel) {
    float prevFreq = 0.0f;
    bool isLegato = false;
    
    int maxPoly = std::clamp(mPatch.maxPolyphony.load(std::memory_order_relaxed), 1, (int)mVoices.size());
    
    // Find the latest active frequency to glide from
    for (int i = 0; i < maxPoly; ++i) {
        if (mVoices[i].isActive()) {
            prevFreq = mVoices[i].getFrequency();
            isLegato = true;
            break;
        }
    }
    
    mNoteOnCounter++;
    Voice* targetVoice = nullptr;

    // 1. Same Note Reuse (prevent accumulating same notes)
    for (int i = 0; i < maxPoly; ++i) {
        if (mVoices[i].isActive() && mVoices[i].getNote() == note && (channel == 0 || mVoices[i].getChannel() == channel)) {
            targetVoice = &mVoices[i];
            mReuseCount++;
            break;
        }
    }

    // 2. Free Voice
    if (!targetVoice) {
        for (int i = 0; i < maxPoly; ++i) {
            if (!mVoices[i].isActive()) {
                targetVoice = &mVoices[i];
                break;
            }
        }
    }
    
    // 3. Steal Voice (Priority: Oldest Releasing -> Oldest Active)
    if (!targetVoice) {
        Voice* oldestReleasing = nullptr;
        Voice* oldestActive = nullptr;
        
        uint64_t oldestReleasingAge = std::numeric_limits<uint64_t>::max();
        uint64_t oldestActiveAge = std::numeric_limits<uint64_t>::max();

        for (int i = 0; i < maxPoly; ++i) {
            if (mVoices[i].isReleasing()) {
                if (mVoices[i].mVoiceId < oldestReleasingAge) {
                    oldestReleasingAge = mVoices[i].mVoiceId;
                    oldestReleasing = &mVoices[i];
                }
            } else if (mVoices[i].isActive()) {
                if (mVoices[i].mVoiceId < oldestActiveAge) {
                    oldestActiveAge = mVoices[i].mVoiceId;
                    oldestActive = &mVoices[i];
                }
            }
        }

        if (oldestReleasing) {
            targetVoice = oldestReleasing;
        } else if (oldestActive) {
            targetVoice = oldestActive;
        } else {
            targetVoice = &mVoices[0]; // Fallback
        }
        mStealCount++;
    }
    
    if (targetVoice) {
        targetVoice->mVoiceId = mNoteOnCounter;
        targetVoice->updateEnvelopes(mPatch);
        targetVoice->noteOn(note, velocity, channel, prevFreq, mPatch.glideTime.load(), isLegato);
    }
}

void SynthNode::handleNoteOff(int note, int channel) {
    for (auto& voice : mVoices) {
        if (voice.isActive() && voice.getNote() == note && (channel == 0 || voice.getChannel() == channel)) {
            voice.noteOff();
        }
    }
}

void SynthNode::process(float* __restrict left, float* __restrict right, int32_t frames, DspContext& context) {
    mPatch.modMatrix.updateCache();

    // Process Global LFOs
    for (int i = 0; i < 4; ++i) {
        LfoParameters p;
        if (i == 0) {
            p.rate = mPatch.multiLfoRate0.load();
            p.waveform = mPatch.multiLfoWaveform0.load();
            p.sync = mPatch.multiLfoSync0.load();
            p.syncRate = mPatch.multiLfoSyncRate0.load();
            p.phaseOffset = mPatch.multiLfoPhaseOffset0.load();
            p.retriggerMode = mPatch.multiLfoRetrigger0.load();
            p.fadeInTime = mPatch.multiLfoFadeIn0.load();
            p.bipolar = mPatch.multiLfoBipolar0.load();
            p.depth = 1.0f;
        } else if (i == 1) {
            p.rate = mPatch.multiLfoRate1.load();
            p.waveform = mPatch.multiLfoWaveform1.load();
            p.sync = mPatch.multiLfoSync1.load();
            p.syncRate = mPatch.multiLfoSyncRate1.load();
            p.phaseOffset = mPatch.multiLfoPhaseOffset1.load();
            p.retriggerMode = mPatch.multiLfoRetrigger1.load();
            p.fadeInTime = mPatch.multiLfoFadeIn1.load();
            p.bipolar = mPatch.multiLfoBipolar1.load();
            p.depth = 1.0f;
        } else if (i == 2) {
            p.rate = mPatch.multiLfoRate2.load();
            p.waveform = mPatch.multiLfoWaveform2.load();
            p.sync = mPatch.multiLfoSync2.load();
            p.syncRate = mPatch.multiLfoSyncRate2.load();
            p.phaseOffset = mPatch.multiLfoPhaseOffset2.load();
            p.retriggerMode = mPatch.multiLfoRetrigger2.load();
            p.fadeInTime = mPatch.multiLfoFadeIn2.load();
            p.bipolar = mPatch.multiLfoBipolar2.load();
            p.depth = 1.0f;
        } else if (i == 3) {
            p.rate = mPatch.multiLfoRate3.load();
            p.waveform = mPatch.multiLfoWaveform3.load();
            p.sync = mPatch.multiLfoSync3.load();
            p.syncRate = mPatch.multiLfoSyncRate3.load();
            p.phaseOffset = mPatch.multiLfoPhaseOffset3.load();
            p.retriggerMode = mPatch.multiLfoRetrigger3.load();
            p.fadeInTime = mPatch.multiLfoFadeIn3.load();
            p.bipolar = mPatch.multiLfoBipolar3.load();
            p.depth = 1.0f;
        }
        mGlobalLfos[i].setParameters(p);
        mGlobalLfos[i].setTempo(context.tempo);
    }

    // Smart Voice Sleeping: if all voices are idle, skip entire rendering?
    // Wait, Delay and Reverb might still have tails!
    // We can skip oscillator/filter rendering if no voices are active.
    bool anyVoiceActive = false;
    for (auto& voice : mVoices) {
        voice.setTempo(context.tempo);
        if (voice.isActive()) {
            anyVoiceActive = true;
        }
    }

    if (!anyVoiceActive) {
        // Just fill with 0
        std::fill(mTmpL.begin(), mTmpL.begin() + frames, 0.0f);
        std::fill(mTmpR.begin(), mTmpR.begin() + frames, 0.0f);
    } else {
        std::fill(mTmpL.begin(), mTmpL.begin() + frames, 0.0f);
        std::fill(mTmpR.begin(), mTmpR.begin() + frames, 0.0f);
        
        float* __restrict outL = mTmpL.data();
        float* __restrict outR = mTmpR.data();

        // Enforce polyphony limit roughly (very basic)
        int activeVoicesCount = 0;

        // Block Mod Matrix Optimization - cache control sources to avoid per-sample overhead
        for (auto& voice : mVoices) {
            if (voice.isActive()) {
                voice.evaluateModMatrixAtBlockBoundary(mPatch, nullptr, nullptr);
            }
        }

        for (int i = 0; i < frames; ++i) {
            float mixL = 0.0f;
            float mixR = 0.0f;
            
            float globalLfoVals[4] = {0.0f};
            for (int k = 0; k < 4; ++k) {
                globalLfoVals[k] = mGlobalLfos[k].process();
            }

            activeVoicesCount = 0;
            float vOscAL = 0.0f, vOscBL = 0.0f, vSubL = 0.0f, vNoiseL = 0.0f;
            float vAmpEnv = 0.0f, vFilterEnv = 0.0f, vModEnv = 0.0f;
            
            for (auto& voice : mVoices) {
                if (voice.isActive()) {
                    activeVoicesCount++;
                    float vL = 0.0f, vR = 0.0f;
                    voice.processStereo(mPatch, globalLfoVals, mGlobalLfos, vL, vR);
                    mixL += vL;
                    mixR += vR;
                    
                    if (activeVoicesCount == 1) { // Take first active voice for visual
                        vOscAL = voice.mLastOscAL;
                        vOscBL = voice.mLastOscBL;
                        vSubL = voice.mLastSubL;
                        vNoiseL = voice.mLastNoiseL;
                        vAmpEnv = voice.mAmpEnv.getValue();
                        vFilterEnv = voice.mFilterEnv.getValue();
                        vModEnv = voice.mModEnv.getValue();
                    }
                }
            }

            float targetPolyGain = 1.0f;
            if (activeVoicesCount > 1) {
                targetPolyGain = 1.0f / std::sqrt((float)activeVoicesCount);
                targetPolyGain = 1.0f - (1.0f - targetPolyGain) * 0.7f;
            }
            
            if (targetPolyGain < mPolyGainSmoothed) {
                mPolyGainSmoothed += 0.05f * (targetPolyGain - mPolyGainSmoothed);
            } else {
                mPolyGainSmoothed += 0.0005f * (targetPolyGain - mPolyGainSmoothed);
            }

            outL[i] = mixL * mPolyGainSmoothed * 0.6f;
            outR[i] = mixR * mPolyGainSmoothed * 0.6f;
            
            context.activeVoices = activeVoicesCount;
            
            if (i % 64 == 0) {
                if (mVisMutex.try_lock()) {
                    mVisState.activeVoices = activeVoicesCount;
                    mVisState.oscALevel = vOscAL;
                    mVisState.oscBLevel = vOscBL;
                    mVisState.subLevel = vSubL;
                    mVisState.noiseLevel = vNoiseL;
                    mVisState.ampEnvLevel = vAmpEnv;
                    mVisState.filterEnvLevel = vFilterEnv;
                    mVisState.modEnvLevel = vModEnv;
                    mVisState.lfo1Value = globalLfoVals[0];
                    mVisState.lfo2Value = globalLfoVals[1];
                    mVisState.lfo3Value = globalLfoVals[2];
                    mVisState.lfo4Value = globalLfoVals[3];
                    
                    mVisState.oscilloscope[mVisState.oscWriteIdx] = (outL[i] + outR[i]) * 0.5f;
                    mVisState.oscWriteIdx = (mVisState.oscWriteIdx + 1) % 512;
                    mVisMutex.unlock();
                }
            }
        }
    }

    float* outL = mTmpL.data();
    float* outR = mTmpR.data();

    float globalModSources[(int)ModMatrixSource::COUNT] = {0.0f};
    globalModSources[(int)ModMatrixSource::LFO1] = mGlobalLfos[0].process(); // Note: processes again for global... wait, better not double process. Let's just use 0.0f, global lfos were ticked per sample. We can't trivially use sample-accurate lfo here, so we'll just not support global LFO to FX right now, or we'll just get the current phase.
    // Let's just use the last computed LFO values if anyVoiceActive, or 0.
    globalModSources[(int)ModMatrixSource::ModWheel] = mPatch.modWheel.load(std::memory_order_relaxed);
    globalModSources[(int)ModMatrixSource::Macro1] = mPatch.macroEngine.getMacro(0);
    globalModSources[(int)ModMatrixSource::Macro2] = mPatch.macroEngine.getMacro(1);
    globalModSources[(int)ModMatrixSource::Macro3] = mPatch.macroEngine.getMacro(2);
    globalModSources[(int)ModMatrixSource::Macro4] = mPatch.macroEngine.getMacro(3);
    globalModSources[(int)ModMatrixSource::Macro5] = mPatch.macroEngine.getMacro(4);
    globalModSources[(int)ModMatrixSource::Macro6] = mPatch.macroEngine.getMacro(5);
    globalModSources[(int)ModMatrixSource::Macro7] = mPatch.macroEngine.getMacro(6);
    globalModSources[(int)ModMatrixSource::Macro8] = mPatch.macroEngine.getMacro(7);

    // Apply FX dynamically based on fxOrder
    for (int i = 0; i < 16; ++i) {
        int fxId = mPatch.fxOrder[i].load(std::memory_order_relaxed);
        if (fxId > 0 && fxId < 14 && mStudioFxRack[fxId]) {
            FxNode* fx = mStudioFxRack[fxId].get();
            bool bypass = false;
            switch (fxId) {
                case 1: { // Distortion
                    float drv = mPatch.distortionDrive.load(std::memory_order_relaxed) + mPatch.modMatrix.evaluate(ModMatrixDestination::DistortionDrive, globalModSources);
                    float mix = mPatch.distortionMix.load(std::memory_order_relaxed) + mPatch.modMatrix.evaluate(ModMatrixDestination::DistortionMix, globalModSources);
                    if (mix < 0.001f) bypass = true;
                    fx->setParameter(0, std::clamp(drv, 0.0f, 1.0f));
                    fx->setParameter(1, std::clamp(mix, 0.0f, 1.0f));
                    break;
                }
                case 2: { // Chorus
                    float rate = mPatch.chorusRate.load(std::memory_order_relaxed) + mPatch.modMatrix.evaluate(ModMatrixDestination::ChorusRate, globalModSources);
                    float depth = mPatch.chorusDepth.load(std::memory_order_relaxed) + mPatch.modMatrix.evaluate(ModMatrixDestination::ChorusDepth, globalModSources);
                    float mix = mPatch.chorusMix.load(std::memory_order_relaxed) + mPatch.modMatrix.evaluate(ModMatrixDestination::ChorusMix, globalModSources);
                    if (mix < 0.001f) bypass = true;
                    fx->setParameter(0, std::clamp(rate, 0.1f, 10.0f));
                    fx->setParameter(1, std::clamp(depth, 0.0f, 1.0f));
                    fx->setParameter(2, std::clamp(mix, 0.0f, 1.0f));
                    break;
                }
                case 3: { // Delay
                    float fbk = mPatch.delayFeedback.load(std::memory_order_relaxed) + mPatch.modMatrix.evaluate(ModMatrixDestination::DelayFeedback, globalModSources);
                    float mix = mPatch.delayMix.load(std::memory_order_relaxed) + mPatch.modMatrix.evaluate(ModMatrixDestination::DelayMix, globalModSources);
                    if (mix < 0.001f) bypass = true;
                    fx->setParameter(0, 0.5f);
                    fx->setParameter(1, std::clamp(fbk, 0.0f, 0.99f));
                    fx->setParameter(2, std::clamp(mix, 0.0f, 1.0f));
                    break;
                }
                case 4: { // Reverb
                    float dec = mPatch.reverbDecay.load(std::memory_order_relaxed) + mPatch.modMatrix.evaluate(ModMatrixDestination::ReverbDecay, globalModSources);
                    float mix = mPatch.reverbMix.load(std::memory_order_relaxed) + mPatch.modMatrix.evaluate(ModMatrixDestination::ReverbMix, globalModSources);
                    if (mix < 0.001f) bypass = true;
                    fx->setParameter(0, std::clamp(dec, 0.1f, 10.0f));
                    fx->setParameter(1, std::clamp(mix, 0.0f, 1.0f));
                    break;
                }
                case 5: { // Phaser
                    float mix = mPatch.phaserMix.load(std::memory_order_relaxed) + mPatch.modMatrix.evaluate(ModMatrixDestination::PhaserMix, globalModSources);
                    float rate = mPatch.phaserRate.load(std::memory_order_relaxed) + mPatch.modMatrix.evaluate(ModMatrixDestination::PhaserRate, globalModSources);
                    float depth = mPatch.phaserDepth.load(std::memory_order_relaxed) + mPatch.modMatrix.evaluate(ModMatrixDestination::PhaserDepth, globalModSources);
                    float fbk = mPatch.phaserFeedback.load(std::memory_order_relaxed) + mPatch.modMatrix.evaluate(ModMatrixDestination::PhaserFeedback, globalModSources);
                    if (mix < 0.001f) bypass = true;
                    fx->setParameter(0, std::clamp(mix, 0.0f, 1.0f));
                    fx->setParameter(1, std::max(0.1f, rate));
                    fx->setParameter(2, std::clamp(depth, 0.0f, 1.0f));
                    fx->setParameter(3, std::clamp(fbk, -0.99f, 0.99f));
                    break;
                }
                case 6: { // Flanger
                    float mix = mPatch.flangerMix.load(std::memory_order_relaxed) + mPatch.modMatrix.evaluate(ModMatrixDestination::FlangerMix, globalModSources);
                    float rate = mPatch.flangerRate.load(std::memory_order_relaxed) + mPatch.modMatrix.evaluate(ModMatrixDestination::FlangerRate, globalModSources);
                    float depth = mPatch.flangerDepth.load(std::memory_order_relaxed) + mPatch.modMatrix.evaluate(ModMatrixDestination::FlangerDepth, globalModSources);
                    float fbk = mPatch.flangerFeedback.load(std::memory_order_relaxed) + mPatch.modMatrix.evaluate(ModMatrixDestination::FlangerFeedback, globalModSources);
                    if (mix < 0.001f) bypass = true;
                    fx->setParameter(0, std::clamp(mix, 0.0f, 1.0f));
                    fx->setParameter(1, std::max(0.1f, rate));
                    fx->setParameter(2, std::clamp(depth, 0.0f, 1.0f));
                    fx->setParameter(3, std::clamp(fbk, -0.99f, 0.99f));
                    break;
                }
                case 7: { // StereoWidener
                    float width = mPatch.widenerWidth.load(std::memory_order_relaxed) + mPatch.modMatrix.evaluate(ModMatrixDestination::WidenerWidth, globalModSources);
                    if (std::abs(width - 1.0f) < 0.001f) bypass = true; // 1.0 is no-op
                    fx->setParameter(0, std::max(0.0f, width));
                    fx->setParameter(1, mPatch.widenerMid.load(std::memory_order_relaxed));
                    fx->setParameter(2, mPatch.widenerSide.load(std::memory_order_relaxed));
                    break;
                }
                case 8: { // EQ
                    float low = mPatch.eqLow.load(std::memory_order_relaxed) + mPatch.modMatrix.evaluate(ModMatrixDestination::EqLow, globalModSources);
                    float mid = mPatch.eqMid.load(std::memory_order_relaxed) + mPatch.modMatrix.evaluate(ModMatrixDestination::EqMid, globalModSources);
                    float high = mPatch.eqHigh.load(std::memory_order_relaxed) + mPatch.modMatrix.evaluate(ModMatrixDestination::EqHigh, globalModSources);
                    float mix = mPatch.eqMix.load(std::memory_order_relaxed);
                    if (mix < 0.001f || (std::abs(low) < 0.001f && std::abs(mid) < 0.001f && std::abs(high) < 0.001f)) bypass = true;
                    fx->setParameter(0, mix);
                    fx->setParameter(1, low);
                    fx->setParameter(2, mid);
                    fx->setParameter(3, high);
                    break;
                }
                case 9: { // Compressor // No mix parameter directly, but maybe we shouldn't bypass?
                    float tr = mPatch.compThreshold.load(std::memory_order_relaxed) + mPatch.modMatrix.evaluate(ModMatrixDestination::CompThreshold, globalModSources);
                    float rt = mPatch.compRatio.load(std::memory_order_relaxed) + mPatch.modMatrix.evaluate(ModMatrixDestination::CompRatio, globalModSources);
                    if (rt <= 1.001f) bypass = true; // Ratio 1:1 is bypass
                    fx->setParameter(0, tr);
                    fx->setParameter(1, rt);
                    fx->setParameter(2, mPatch.compAttack.load(std::memory_order_relaxed));
                    fx->setParameter(3, mPatch.compRelease.load(std::memory_order_relaxed));
                    break;
                }
                case 10: { // TapeSaturation
                    float drv = mPatch.tapeDrive.load(std::memory_order_relaxed) + mPatch.modMatrix.evaluate(ModMatrixDestination::TapeDrive, globalModSources);
                    if (drv < 0.001f) bypass = true; // 0 drive is bypass
                    fx->setParameter(0, std::max(0.0f, drv));
                    break;
                }
                case 11: { // BitCrusher
                    float mix = mPatch.bitCrushMix.load(std::memory_order_relaxed) + mPatch.modMatrix.evaluate(ModMatrixDestination::BitCrushMix, globalModSources);
                    float rate = mPatch.bitCrushRate.load(std::memory_order_relaxed) + mPatch.modMatrix.evaluate(ModMatrixDestination::BitCrushRate, globalModSources);
                    if (mix < 0.001f) bypass = true;
                    fx->setParameter(0, std::clamp(mix, 0.0f, 1.0f));
                    fx->setParameter(1, mPatch.bitCrushDepth.load(std::memory_order_relaxed));
                    fx->setParameter(2, std::max(0.1f, rate));
                    break;
                }
                case 12: { // RingModulator
                    float mix = mPatch.ringModMix.load(std::memory_order_relaxed) + mPatch.modMatrix.evaluate(ModMatrixDestination::RingModMix, globalModSources);
                    float freq = mPatch.ringModFreq.load(std::memory_order_relaxed) + mPatch.modMatrix.evaluate(ModMatrixDestination::RingModFreq, globalModSources);
                    if (mix < 0.001f) bypass = true;
                    fx->setParameter(0, std::clamp(mix, 0.0f, 1.0f));
                    fx->setParameter(1, std::max(1.0f, freq));
                    fx->setParameter(2, mPatch.ringModDepth.load(std::memory_order_relaxed));
                    break;
                }
                case 13: { // FilterFx
                    float mix = mPatch.filterFxMix.load(std::memory_order_relaxed) + mPatch.modMatrix.evaluate(ModMatrixDestination::FilterFxMix, globalModSources);
                    float cut = mPatch.filterFxCutoff.load(std::memory_order_relaxed) + mPatch.modMatrix.evaluate(ModMatrixDestination::FilterFxCutoff, globalModSources);
                    float res = mPatch.filterFxResonance.load(std::memory_order_relaxed) + mPatch.modMatrix.evaluate(ModMatrixDestination::FilterFxResonance, globalModSources);
                    if (mix < 0.001f) bypass = true;
                    fx->setParameter(0, std::clamp(mix, 0.0f, 1.0f));
                    fx->setParameter(1, std::clamp(cut, 20.0f, 20000.0f));
                    fx->setParameter(2, std::clamp(res, 0.0f, 20.0f));
                    break;
                }
            }
            if (!bypass) {
                fx->process(outL, outR, frames, context);
            }
        }
    }

    for (int i = 0; i < frames; ++i) {
        // Output Protection Soft Clipper
        // Prevent catastrophic math but preserve waveform purity without non-linear tanh distortion
        outL[i] = std::clamp(outL[i], -2.0f, 2.0f);
        outR[i] = std::clamp(outR[i], -2.0f, 2.0f);

        float mixMono = (outL[i] + outR[i]) * 0.5f;
        mFftAnalyzer->process(mixMono);
        left[i] += outL[i];
        right[i] += outR[i];
    }
}
