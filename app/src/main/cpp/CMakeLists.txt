cmake_minimum_required(VERSION 3.22.1)
project("loopix")

set(CMAKE_CXX_FLAGS_RELEASE "${CMAKE_CXX_FLAGS_RELEASE} -O3 -ffast-math -funsafe-math-optimizations -flto -fvectorize -fslp-vectorize")
set(CMAKE_C_FLAGS_RELEASE "${CMAKE_C_FLAGS_RELEASE} -O3 -ffast-math -funsafe-math-optimizations -flto -fvectorize -fslp-vectorize")

find_package(oboe REQUIRED CONFIG)

add_library(
        loopix
        SHARED
        audio/NativeAudioEngine.cpp
        audio/NativeExportEngine.cpp
        audio/NativePerformanceEngine.cpp
        audio/NativePluginRackEngine.cpp
        audio/AudioRegionEngine.cpp
        audio/ElasticAudioEngine.cpp
        audio/PitchAnalysisEngine.cpp
        audio/PitchCorrectionEngine.cpp
        audio/FormantProcessor.cpp
        audio/VocalTimingEngine.cpp
        audio/FFTAnalysisEngine.cpp
        audio/LUFSMeter.cpp
        audio/PhaseCorrelationAnalyzer.cpp
        audio/StereoImagingEngine.cpp
        audio/BrickwallLimiter.cpp
        audio/NativeMasteringEngine.cpp
        audio/MultibandNode.cpp
        audio/DynamicEqNode.cpp
        audio/DeEsserNode.cpp
        audio/UtilityNode.cpp
        audio/GateNode.cpp
        audio/ClipperNode.cpp
        audio/ExciterNode.cpp
        audio/TransientShaperNode.cpp
        audio/UpwardCompressorNode.cpp
        audio/GlueCompressorNode.cpp
        audio/BusCompressorNode.cpp
        audio/TapeSaturationNode.cpp
        audio/LoudnessProcessorNode.cpp
        audio/MidSideProcessorNode.cpp
        audio/NoiseGateProNode.cpp
        audio/ChannelStripNode.cpp
        audio/ParallelProcessorNode.cpp
        audio/FrequencyAnalyzerNode.cpp
        audio/OscilloscopeNode.cpp
        audio/MatchEqNode.cpp
        audio/TonalBalanceNode.cpp
        audio/MidiDeviceManager.cpp
        audio/MidiLearnEngine.cpp
        audio/MidiClockEngine.cpp
        audio/PluginGraph.cpp
        audio/AudioEngineCallback.cpp
        audio/DspGraph.cpp
        audio/AudioTrack.cpp
        audio/MixerBus.cpp
        audio/MasterBus.cpp
        audio/BiquadFilter.cpp
        audio/LFO.cpp
        audio/Envelope.cpp
        audio/FxChain.cpp
        audio/ReverbNode.cpp
        audio/DelayNode.cpp
        audio/EqNode.cpp
        audio/DistortionNode.cpp
        audio/CompressorNode.cpp
        audio/Voice.cpp
        audio/SynthNode.cpp
        audio/AudioFileWriter.cpp
        audio/LatencyProfileManager.cpp
        audio/DspProfiler.cpp
        jni_bridge.cpp)

target_link_libraries(
        loopix
        oboe::oboe
        log)
