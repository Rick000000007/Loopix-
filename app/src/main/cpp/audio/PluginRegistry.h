#pragma once

#include "PluginInstance.h"
#include "SynthNode.h"
#include "SamplePlayerNode.h"
#include "ReverbNode.h"
#include "DelayNode.h"
#include "EqNode.h"
#include "CompressorNode.h"
#include "DistortionNode.h"
#include "MidiFxNode.h"
#include "MasteringChain.h"
#include "MultibandNode.h"
#include "DynamicEqNode.h"
#include "DeEsserNode.h"
#include "UtilityNode.h"
#include "GateNode.h"
#include "ClipperNode.h"
#include "ExciterNode.h"
#include "TransientShaperNode.h"
#include "UpwardCompressorNode.h"
#include "GlueCompressorNode.h"
#include "BusCompressorNode.h"
#include "TapeSaturationNode.h"
#include "LoudnessProcessorNode.h"
#include "MidSideProcessorNode.h"
#include "NoiseGateProNode.h"
#include "ChannelStripNode.h"
#include "ParallelProcessorNode.h"
#include "FrequencyAnalyzerNode.h"
#include "OscilloscopeNode.h"
#include "MatchEqNode.h"
#include "TonalBalanceNode.h"

#include <memory>
#include <atomic>

// Wrappers for mastering FX
class LimiterFxNode : public FxNode {
public:
    LimiterFxNode() : FxNode(FxType::Compressor), mLimiter(48000) {}
    void prepare(int32_t sampleRate, int32_t bufferSize) override {
        mLimiter = BrickwallLimiter(sampleRate);
    }
    void setParameter(int index, float value) override {}
    void process(float* left, float* right, int32_t frames, DspContext& context) override {
        if (isBypassed()) return;
        for (int i=0; i<frames; i++) {
            float l=left[i], r=right[i];
            mLimiter.processBlock(&l, &r, 1);
            left[i]=l; right[i]=r;
        }
    }
private:
    BrickwallLimiter mLimiter;
};

class SaturationFxNode : public FxNode {
public:
    SaturationFxNode() : FxNode(FxType::Distortion) {}
    void setParameter(int index, float value) override {
        if (index==0) mSat.setAmount(value);
    }
    void process(float* left, float* right, int32_t frames, DspContext& context) override {
        if (isBypassed()) return;
        for (int i=0; i<frames; i++) {
            mSat.process(left[i], right[i]);
        }
    }
private:
    SaturationNode mSat;
};

class ImagerNode : public FxNode {
public:
    ImagerNode() : FxNode(FxType::Delay) {}
    void setParameter(int index, float value) override {}
    void process(float* left, float* right, int32_t frames, DspContext& context) override {
        if (isBypassed()) return;
        for (int i=0; i<frames; i++) {
            mImgr.process(left[i], right[i]);
        }
    }
private:
    StereoImagingEngine mImgr;
};

// Placeholder for Arpeggiator
class ArpeggiatorNode : public MidiFxNode {
public:
    void processMidiBlock(const std::vector<MidiEvent>& inputEvents, std::vector<MidiEvent>& outputEvents) override {
        // Just pass through for now
        outputEvents = inputEvents;
    }
};

// Placeholder for Scale Lock
class ScaleLockNode : public MidiFxNode {
public:
    void processMidiBlock(const std::vector<MidiEvent>& inputEvents, std::vector<MidiEvent>& outputEvents) override {
        // Just pass through for now
        outputEvents = inputEvents;
    }
};

class PluginRegistry {
public:
    static std::shared_ptr<PluginInstance> createPlugin(PluginType type, int pluginIdConfig) {
        static std::atomic<int> nextId{1};
        int id = nextId.fetch_add(1);
        
        std::shared_ptr<DspNode> node;
        
        switch (type) {
            case PluginType::Synth:
                if (pluginIdConfig == 5) {
                    node = std::make_shared<SamplePlayerNode>();
                } else {
                    node = std::make_shared<SynthNode>();
                }
                break;
            case PluginType::Fx:
                switch (pluginIdConfig) {
                    case 1: node = std::make_shared<ReverbNode>(); break;
                    case 2: node = std::make_shared<DelayNode>(); break;
                    case 3: node = std::make_shared<EqNode>(); break;
                    case 4: node = std::make_shared<CompressorNode>(); break;
                    case 5: node = std::make_shared<DistortionNode>(); break;
                    
                    // Mastering specific
                    case 6: node = std::make_shared<EqNode>(); break; // Parametric EQ
                    case 7: node = std::make_shared<DynamicEqNode>(); break; // Dynamic EQ
                    case 8: node = std::make_shared<MultibandNode>(); break; // MB Compressor
                    case 9: node = std::make_shared<LimiterFxNode>(); break; // Limiter
                    case 10: node = std::make_shared<LimiterFxNode>(); break; // Maximizer
                    case 11: node = std::make_shared<SaturationFxNode>(); break; // Saturator
                    case 12: node = std::make_shared<ExciterNode>(); break; // Exciter
                    case 13: node = std::make_shared<ImagerNode>(); break; // Stereo Imager
                    case 14: node = std::make_shared<MidSideProcessorNode>(); break; // Mid/Side
                    case 15: node = std::make_shared<UtilityNode>(); break; // Utility
                    case 16: node = std::make_shared<ClipperNode>(); break; // Clipper
                    case 17: node = std::make_shared<DeEsserNode>(); break; // De-Esser
                    case 18: node = std::make_shared<LoudnessProcessorNode>(); break; // Loudness Processor
                    case 19: node = std::make_shared<GateNode>(); break; // Gate
                    case 20: node = std::make_shared<TransientShaperNode>(); break; // Transient Shaper
                    case 21: node = std::make_shared<UpwardCompressorNode>(); break; // Upward Compressor
                    case 22: node = std::make_shared<GlueCompressorNode>(); break; // Glue Compressor
                    case 23: node = std::make_shared<BusCompressorNode>(); break; // Bus Compressor
                    case 24: node = std::make_shared<TapeSaturationNode>(); break; // Tape Saturation
                    case 25: node = std::make_shared<NoiseGateProNode>(); break; // Noise Gate Pro
                    case 26: node = std::make_shared<ChannelStripNode>(); break; // Channel Strip
                    case 27: node = std::make_shared<ParallelProcessorNode>(); break; // Parallel Processor
                    case 28: node = std::make_shared<FrequencyAnalyzerNode>(); break; // Frequency Analyzer
                    case 29: node = std::make_shared<OscilloscopeNode>(); break; // Oscilloscope
                    case 30: node = std::make_shared<MatchEqNode>(); break; // Match EQ
                    case 31: node = std::make_shared<TonalBalanceNode>(); break; // Tonal Balance Analyzer
                    default: node = std::make_shared<ReverbNode>(); break;
                }
                break;
            case PluginType::MidiFx:
                switch (pluginIdConfig) {
                    case 0: node = std::make_shared<ArpeggiatorNode>(); break;
                    case 1: node = std::make_shared<ScaleLockNode>(); break;
                    default: node = std::make_shared<ArpeggiatorNode>(); break;
                }
                break;
        }
        
        return std::make_shared<PluginInstance>(id, type, node);
    }
};
