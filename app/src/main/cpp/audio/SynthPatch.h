#pragma once
#include <atomic>
#include "ModMatrix.h"
#include "MacroEngine.h"

enum class Waveform {
    Sine,
    Saw,
    Square,
    Triangle
};

struct SynthPatch {
    std::atomic<int> oscAWaveform{0};
    std::atomic<int> oscBWaveform{0};
    std::atomic<float> oscAMix{0.5f};
    std::atomic<float> oscBMix{0.5f};
    std::atomic<float> oscADetune{0.0f};
    std::atomic<float> oscBDetune{0.0f};
    
    // Wavetable Params
    std::atomic<int> oscAWavetable{0};
    std::atomic<float> oscAWtPos{0.1f};
    std::atomic<float> oscAWtMorph{1.0f};
    std::atomic<int> oscAWarpType{0};
    std::atomic<float> oscAWarp{0.0f};

    std::atomic<int> oscBWavetable{0};
    std::atomic<float> oscBWtPos{0.1f};
    std::atomic<float> oscBWtMorph{1.0f};
    std::atomic<int> oscBWarpType{0};
    std::atomic<float> oscBWarp{0.0f};

    // Hybrid Synth Engine Ext: FM & Ring Mod
    std::atomic<float> fmOscAtoB{0.0f};
    std::atomic<float> fmOscBtoA{0.0f};
    std::atomic<float> fmSubToOscA{0.0f};
    std::atomic<float> fmSubToOscB{0.0f};
    std::atomic<float> ringModOscA_B{0.0f};
    std::atomic<float> ringModOscA_Sub{0.0f};
    
    // Sync
    std::atomic<bool> syncOscA{false};
    std::atomic<bool> syncOscB{false};

    // Unison Drift Expand
    std::atomic<float> unisonPitchDrift{0.0f};
    std::atomic<float> unisonPhaseDrift{0.0f};

    std::atomic<float> subMix{0.0f};
    std::atomic<int> subWaveform{0}; // 0: Sine, 1: Tri, 2: Square, 3: Pulse
    std::atomic<int> subOctave{1}; // 0 = 0, 1 = -1, 2 = -2

    std::atomic<float> noiseMix{0.0f};
    std::atomic<int> noiseType{0}; // 0: White, 1: Pink, 2: Brown
    std::atomic<float> noiseTone{0.5f};
    std::atomic<float> noiseStereo{0.5f};
    std::atomic<float> noiseHpFilter{20.0f};
    std::atomic<float> noiseLpFilter{20000.0f};

    std::atomic<int> filterMode{0}; // 0 = LP, 1 = HP, 2 = BP, 3 = Notch
    std::atomic<float> cutoff{2000.0f};
    std::atomic<float> resonance{0.5f};
    
    std::atomic<bool> filter2Enable{false};
    std::atomic<int> filter2Mode{0};
    std::atomic<float> filter2Cutoff{2000.0f};
    std::atomic<float> filter2Resonance{0.5f};
    std::atomic<float> filter2Drive{1.0f};
    
    std::atomic<int> filterRouting{0}; // 0 = Serial, 1 = Parallel
    std::atomic<float> filterBlend{0.5f};

    std::atomic<float> filterEnvAmount{0.0f};

    std::atomic<float> lfoRate{5.0f};
    std::atomic<float> lfoDepthPitch{0.0f};  
    std::atomic<float> lfoDepthCutoff{0.0f}; 
    std::atomic<float> lfoDepthAmp{0.0f};    
    std::atomic<int> lfoWaveform{0};         

    std::atomic<float> multiLfoRate0{5.0f};
    std::atomic<float> multiLfoRate1{5.0f};
    std::atomic<float> multiLfoRate2{5.0f};
    std::atomic<float> multiLfoRate3{5.0f};
    std::atomic<int> multiLfoWaveform0{0};
    std::atomic<int> multiLfoWaveform1{0};
    std::atomic<int> multiLfoWaveform2{0};
    std::atomic<int> multiLfoWaveform3{0};
    std::atomic<bool> multiLfoSync0{false};
    std::atomic<bool> multiLfoSync1{false};
    std::atomic<bool> multiLfoSync2{false};
    std::atomic<bool> multiLfoSync3{false};
    std::atomic<int> multiLfoSyncRate0{4};
    std::atomic<int> multiLfoSyncRate1{4};
    std::atomic<int> multiLfoSyncRate2{4};
    std::atomic<int> multiLfoSyncRate3{4};
    std::atomic<float> multiLfoPhaseOffset0{0.0f};
    std::atomic<float> multiLfoPhaseOffset1{0.0f};
    std::atomic<float> multiLfoPhaseOffset2{0.0f};
    std::atomic<float> multiLfoPhaseOffset3{0.0f};
    std::atomic<int> multiLfoRetrigger0{0};
    std::atomic<int> multiLfoRetrigger1{0};
    std::atomic<int> multiLfoRetrigger2{0};
    std::atomic<int> multiLfoRetrigger3{0};
    std::atomic<float> multiLfoFadeIn0{0.0f};
    std::atomic<float> multiLfoFadeIn1{0.0f};
    std::atomic<float> multiLfoFadeIn2{0.0f};
    std::atomic<float> multiLfoFadeIn3{0.0f};
    std::atomic<bool> multiLfoBipolar0{true};
    std::atomic<bool> multiLfoBipolar1{true};
    std::atomic<bool> multiLfoBipolar2{true};
    std::atomic<bool> multiLfoBipolar3{true};

    // Advanced MSEG Parameters
    // envIndex: 0 = Amp, 1 = Filter, 2 = Mod
    std::atomic<int> msegMode[3]{{0}, {0}, {0}};
    std::atomic<int> msegLoopMode[3]{{0}, {0}, {0}};
    std::atomic<int> msegTriggerMode[3]{{0}, {0}, {0}};
    std::atomic<int> msegNumStages[3]{{4}, {4}, {4}};
    std::atomic<int> msegSustainStage[3]{{2}, {2}, {2}};
    std::atomic<int> msegReleaseStage[3]{{3}, {3}, {3}};
    std::atomic<int> msegLoopStart[3]{{1}, {1}, {1}};
    std::atomic<int> msegLoopEnd[3]{{2}, {2}, {2}};
    
    std::atomic<float> msegStageTarget[3][8];
    std::atomic<float> msegStageDuration[3][8];
    std::atomic<int> msegStageCurve[3][8];
    std::atomic<float> msegStageTension[3][8];
    std::atomic<int> msegStageSync[3][8];

    std::atomic<float> attack{0.01f};
    std::atomic<float> decay{0.15f};
    std::atomic<float> sustain{0.7f};
    std::atomic<float> release{0.3f};

    // Advanced modular parameters
    std::atomic<float> filterAttack{0.01f};
    std::atomic<float> filterDecay{0.2f};
    std::atomic<float> filterSustain{0.5f};
    std::atomic<float> filterRelease{0.4f};

    std::atomic<float> unisonDetune{0.25f};
    std::atomic<float> unisonSpread{0.6f};
    std::atomic<float> unisonBlend{0.5f};

    std::atomic<float> wavetablePos{0.1f};
    std::atomic<float> glideTime{0.0f};
    std::atomic<float> drive{1.0f};
    std::atomic<int> maxPolyphony{16};
    std::atomic<int> samplerLfoDest{0};
    std::atomic<float> samplerLfoFade{0.0f};

    std::atomic<float> pitchBend{0.0f}; // MIDI Pitch Bend (-1.0 to 1.0)
    std::atomic<float> modWheel{0.0f};  // MIDI Mod Wheel / CC 1 (0.0 to 1.0)

    // FX Base and Routing
    std::atomic<int> fxOrder[16]{
        1,  // Distortion
        2,  // Chorus
        3,  // Delay
        4,  // Reverb
        0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0
    };
    
    // Existing FX
    std::atomic<float> distortionMix{0.0f};
    std::atomic<float> distortionDrive{2.0f};
    std::atomic<float> chorusMix{0.0f};
    std::atomic<float> chorusRate{1.5f};
    std::atomic<float> chorusDepth{0.5f};
    std::atomic<float> delayMix{0.0f};
    std::atomic<float> delayFeedback{0.4f};
    std::atomic<float> reverbMix{0.0f};
    std::atomic<float> reverbDecay{1.5f};

    // Phaser
    std::atomic<float> phaserMix{0.0f};
    std::atomic<float> phaserRate{0.5f};
    std::atomic<float> phaserDepth{0.8f};
    std::atomic<float> phaserFeedback{0.5f};

    // Flanger
    std::atomic<float> flangerMix{0.0f};
    std::atomic<float> flangerRate{0.3f};
    std::atomic<float> flangerDepth{0.7f};
    std::atomic<float> flangerFeedback{0.6f};

    // Stereo Widener
    std::atomic<float> widenerWidth{1.0f};
    std::atomic<float> widenerMid{1.0f};
    std::atomic<float> widenerSide{1.0f};

    // EQ
    std::atomic<float> eqMix{0.0f}; // 0.0 means off, > 0.0 means on (often 1.0)
    std::atomic<float> eqLow{0.0f}; // dB
    std::atomic<float> eqMid{0.0f}; // dB
    std::atomic<float> eqHigh{0.0f}; // dB

    // Compressor
    std::atomic<float> compMix{0.0f};
    std::atomic<float> compThreshold{-12.0f};
    std::atomic<float> compRatio{4.0f};
    std::atomic<float> compAttack{10.0f};
    std::atomic<float> compRelease{100.0f};
    std::atomic<float> compMakeup{0.0f};

    // Tape Saturation
    std::atomic<float> tapeMix{0.0f};
    std::atomic<float> tapeDrive{0.0f};
    std::atomic<float> tapeBias{0.5f};
    std::atomic<float> tapeWarmth{0.5f};

    // Bit Crusher
    std::atomic<float> bitCrushMix{0.0f};
    std::atomic<float> bitCrushDepth{16.0f};
    std::atomic<float> bitCrushRate{1.0f};

    // Ring Modulator
    std::atomic<float> ringModMix{0.0f};
    std::atomic<float> ringModFreq{440.0f};
    std::atomic<float> ringModDepth{1.0f};

    // Filter FX
    std::atomic<float> filterFxMix{0.0f};
    std::atomic<float> filterFxCutoff{1000.0f};
    std::atomic<float> filterFxResonance{0.5f};

    // Macro
    MacroEngine macroEngine;
    
    ModMatrixEngine modMatrix;
};
