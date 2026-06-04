#include "AudioEngineCallback.h"
#include "NativeAudioEngine.h"
#include "NativePerformanceEngine.h"
#include "Utils.h"
#include "ReverbNode.h"
#include "DelayNode.h"
#include "EqNode.h"
#include "DistortionNode.h"
#include "CompressorNode.h"
#include "PluginRegistry.h"
#include "AudioFileLoader.h"
#include "CircularAudioBuffer.h"
#include <cmath>
#include <time.h>
#include <string.h>
#include <thread>
#include <algorithm>

#if defined(__x86_64__) || defined(__i386__)
#include <xmmintrin.h>
#include <pmmintrin.h>
#endif

#define M_PI 3.14159265358979323846

AudioEngineCallback::AudioEngineCallback() {
    mGraph = std::make_unique<DspGraph>();
}

void AudioEngineCallback::prepare(int32_t sampleRate, int32_t bufferSize) {
    int32_t maxBufferSize = std::max(bufferSize * 4, 8192);

    mContext.sampleRate = sampleRate;
    mContext.bufferSize = maxBufferSize;
    mContext.currentFrame = 0;
    
    mTransport.prepare(sampleRate);
    mMetronome.prepare(sampleRate);
    
    mLeftBuffer.resize(maxBufferSize, 0.0f);
    mRightBuffer.resize(maxBufferSize, 0.0f);
    mInputDataBuffer.resize(maxBufferSize * 2, 0.0f);
    mScheduledEventsBuffer.reserve(1024);
    
    mGraph->prepare(sampleRate, maxBufferSize);
}

void AudioEngineCallback::processEvents() {
    AudioEvent event;
    while (mEventQueue.popEvent(event)) {
        switch (event.type) {
            case EventType::SetTrackVolume: {
                AudioTrack* track = mGraph->getMixer()->getTrack(event.trackId);
                if (track) track->setVolume(event.value);
                break;
            }
            case EventType::SetTrackPan: {
                AudioTrack* track = mGraph->getMixer()->getTrack(event.trackId);
                if (track) track->setPan(event.value);
                break;
            }
            case EventType::SetTrackArmed:
            if (auto track = mGraph->getMixer()->getTrack(event.trackId)) {
                track->mIsArmed.store(event.data1 > 0.5f, std::memory_order_relaxed);
            }
            break;
        case EventType::SetTrackMonitor:
            if (auto track = mGraph->getMixer()->getTrack(event.trackId)) {
                track->mIsMonitoring.store(event.data1 > 0.5f, std::memory_order_relaxed);
            }
            break;
        case EventType::SetTrackMute: {
                AudioTrack* track = mGraph->getMixer()->getTrack(event.trackId);
                if (track) track->setMute(event.value > 0.5f);
                break;
            }
            case EventType::SetTrackType: {
                AudioTrack* track = mGraph->getMixer()->getTrack(event.trackId);
                if (track) track->setTrackType(static_cast<TrackType>(event.data1));
                break;
            }
            case EventType::SetOutputTarget: {
                AudioTrack* track = mGraph->getMixer()->getTrack(event.trackId);
                if (track) track->setOutputTarget(event.data1);
                break;
            }
            case EventType::MidiMessage: {
                AudioTrack* track = mGraph->getMixer()->getTrack(event.trackId);
                if (track) {
                    track->processMidi(event.rawMidi);
                }
                break;
            }
            case EventType::SetSynthWaveform:
            case EventType::SetSynthOscBWaveform:
            case EventType::SetSynthOscAMix:
            case EventType::SetSynthOscBMix:
            case EventType::SetSynthOscADetune:
            case EventType::SetSynthOscBDetune:
            case EventType::SetSynthNoiseMix:
            case EventType::SetSynthFilterMode:
            case EventType::SetSynthCutoff:
            case EventType::SetSynthResonance:
            case EventType::SetSynthFilter2Enable:
            case EventType::SetSynthFilter2Mode:
            case EventType::SetSynthFilter2Cutoff:
            case EventType::SetSynthFilter2Resonance:
            case EventType::SetSynthFilter2Drive:
            case EventType::SetSynthFilterRouting:
            case EventType::SetSynthFilterBlend:
            case EventType::SetSynthLfoRate:
            case EventType::SetSynthLfoDepth:
            case EventType::SetSynthAttack:
            case EventType::SetSynthDecay:
            case EventType::SetSynthSustain:
            case EventType::SetSynthRelease:
            case EventType::SetSynthUnisonDetune:
            case EventType::SetSynthUnisonSpread:
            case EventType::SetSynthWavetablePos:
            case EventType::SetSynthOscAWavetable:
            case EventType::SetSynthOscAWtPos:
            case EventType::SetSynthOscAWtMorph:
            case EventType::SetSynthOscAWarpType:
            case EventType::SetSynthOscAWarp:
            case EventType::SetSynthOscBWavetable:
            case EventType::SetSynthOscBWtPos:
            case EventType::SetSynthOscBWtMorph:
            case EventType::SetSynthOscBWarpType:
            case EventType::SetSynthOscBWarp:
            case EventType::SetSynthDrive:
            case EventType::SetSynthGlideTime:
            case EventType::SetSynthDistortion:
            case EventType::SetSynthChorus:
            case EventType::SetSynthDelay:
            case EventType::SetSynthReverb: {
                AudioTrack* track = mGraph->getMixer()->getTrack(event.trackId);
                if (track) track->processEvent(event);
                break;
            }
            case EventType::SetFxParameter: {
                if (event.trackId == -1) {
                    auto nodes = mGraph->getMaster()->getRack().getPluginGraph().getActiveNodes();
                    if (nodes && event.fxIndex >= 0 && event.fxIndex < nodes->size()) {
                        auto fx = (*nodes)[event.fxIndex].fxNode;
                        if (fx) fx->setParameter(event.paramIndex, event.value);
                    }
                } else {
                    AudioTrack* track = mGraph->getMixer()->getTrack(event.trackId);
                    if (track) {
                        auto fx = track->getFx(event.fxIndex);
                        if (fx) fx->setParameter(event.paramIndex, event.value);
                    }
                }
                break;
            }
            case EventType::TransportPlay:
                mTransport.play();
                break;
            case EventType::TransportStop: {
                mTransport.stop();
                mTransport.seekToBeat(0.0);
                auto tracks = mGraph->getMixer()->getTracksCopy();
                for (auto* track : tracks) {
                    if (track) {
                        track->reset();
                    }
                }
                break;
            }
            case EventType::TransportPause: {
                mTransport.pause();
                auto tracks = mGraph->getMixer()->getTracksCopy();
                for (auto* track : tracks) {
                    if (track) {
                        track->reset();
                    }
                }
                break;
            }
            case EventType::TransportSetBpm:
                mTransport.setBpm(static_cast<double>(event.value));
                break;
            case EventType::TransportSeekToBeat:
                mTransport.seekToBeat(static_cast<double>(event.value));
                break;
            case EventType::LoadSample: {
                if (event.ptr) {
                    auto* loadData = static_cast<SampleLoadData*>(event.ptr);
                    
                    AudioTrack* track = mGraph->getMixer()->getTrack(event.trackId);
                    if (track) {
                        for (auto plugin : track->getSynthChain().getNodes()) {
                            if (auto samplePlayer = std::dynamic_pointer_cast<SamplePlayerNode>(plugin)) {
                                auto oldBuffers = samplePlayer->setPointers(loadData->buffer, loadData->slices);
                                for (auto& ob : oldBuffers) {
                                    if (ob) {
                                        // Package old buffer to garbage queue
                                        auto* p = new std::shared_ptr<AudioBuffer>(ob);
                                        mGarbageQueue.push((void*)p, GarbageType::AudioBufferPtr);
                                    }
                                }
                                break;
                            }
                        }
                    }
                    
                    mGarbageQueue.push((void*)loadData, GarbageType::SampleLoadDataPtr);
                }
                break;
            }
            case EventType::TriggerSample: {
                AudioTrack* track = mGraph->getMixer()->getTrack(event.trackId);
                if (track) {
                    MidiEvent midi;
                    midi.type = MidiEventType::NoteOn;
                    midi.note = static_cast<int>(60 + event.data1); // C4 + pitch_offset
                    midi.velocity = event.value;
                    track->processMidi(midi);
                }
                break;
            }
            case EventType::SetSamplePitch: {
                // Pitch modification placeholder
                break;
            }
            case EventType::SetLoopMode: {
                AudioTrack* track = mGraph->getMixer()->getTrack(event.trackId);
                if (track) {
                    for (auto plugin : track->getSynthChain().getNodes()) {
                        if (auto samplePlayer = std::dynamic_pointer_cast<SamplePlayerNode>(plugin)) {
                            samplePlayer->setLoopMode(event.data1 == 1);
                            break;
                        }
                    }
                }
                break;
            }
            case EventType::SetTimestretch: {
                AudioTrack* track = mGraph->getMixer()->getTrack(event.trackId);
                if (track) {
                    for (auto plugin : track->getSynthChain().getNodes()) {
                        if (auto samplePlayer = std::dynamic_pointer_cast<SamplePlayerNode>(plugin)) {
                            samplePlayer->setTimestretch(event.data1 == 1, event.value);
                            break;
                        }
                    }
                }
                break;
            }
            case EventType::SetDrumChopMode: {
                AudioTrack* track = mGraph->getMixer()->getTrack(event.trackId);
                if (track) {
                    for (auto plugin : track->getSynthChain().getNodes()) {
                        if (auto samplePlayer = std::dynamic_pointer_cast<SamplePlayerNode>(plugin)) {
                            samplePlayer->setDrumChopMode(event.data1 == 1);
                            break;
                        }
                    }
                }
                break;
            }
            case EventType::SetAutomationPoint: {
                double beatPos = static_cast<double>(event.data2) / 1000000.0;
                float tension = event.value2;
                mAutomationEngine.addPoint(event.trackId, event.data1, beatPos, event.value, tension);
                break;
            }
            case EventType::RemoveAutomationPoint: {
                double beatPos = static_cast<double>(event.data2) / 1000000.0;
                mAutomationEngine.removePoint(event.trackId, event.data1, beatPos);
                break;
            }
            default:
                break;
        }
    }
}

oboe::DataCallbackResult AudioEngineCallback::onAudioReady(oboe::AudioStream *oboeStream, void *audioData, int32_t numFrames) {
    auto *floatData = static_cast<float *>(audioData);

#if defined(__aarch64__)
    uint64_t fpcr_val;
    __asm__ __volatile__("mrs %0, fpcr" : "=r"(fpcr_val));
    fpcr_val |= (1 << 24); // FTZ
    __asm__ __volatile__("msr fpcr, %0" : : "r"(fpcr_val));
#elif defined(__arm__)
    uint32_t fpscr_val;
    __asm__ __volatile__("vmrs %0, fpscr" : "=r"(fpscr_val));
    fpscr_val |= (1 << 24); // FZ
    __asm__ __volatile__("vmsr fpscr, %0" : : "r"(fpscr_val));
#elif defined(__x86_64__) || defined(__i386__)
    _MM_SET_FLUSH_ZERO_MODE(_MM_FLUSH_ZERO_ON);
    _MM_SET_DENORMALS_ZERO_MODE(_MM_DENORMALS_ZERO_ON);
#endif

    // Track execution time for CPU Load
    mProfiler.startRender();

    processEvents();

    double currentBeat = mTransport.getCurrentBeat();
    
    if (mEngine && mEngine->getPerformanceEngine()) {
        mEngine->getPerformanceEngine()->processQuantization(currentBeat);
    }
    
    int32_t processFrames = std::min(numFrames, (int32_t)mLeftBuffer.size());
    bool isPlaying = mTransport.process(processFrames);
    
    mContext.tempo = static_cast<float>(mTransport.getBpm());
    mContext.currentBeat = currentBeat;
    mContext.beatsPerSample = 1.0 / ((60.0 / mContext.tempo) * mContext.sampleRate);
    mContext.isPlaying = isPlaying;
    mContext.isLooping = mTransport.isLooping();
    mContext.loopStartBeat = mTransport.getLoopStartBeat();
    mContext.loopEndBeat = mTransport.getLoopEndBeat();

    if (isPlaying) {
        mScheduledEventsBuffer.clear();
        double beatsPerSample = 1.0 / ((60.0 / mTransport.getBpm()) * mContext.sampleRate);
        
        bool looping = mTransport.isLooping();
        double loopStart = mTransport.getLoopStartBeat();
        double loopEnd = mTransport.getLoopEndBeat();
        
        mScheduler.process(currentBeat, beatsPerSample, processFrames, mScheduledEventsBuffer, looping, loopStart, loopEnd);
        
        if (mEngine && mEngine->getPerformanceEngine()) {
            mEngine->getPerformanceEngine()->processEvents(currentBeat, beatsPerSample, processFrames, mScheduledEventsBuffer);
        }
        
        for (const auto& ev : mScheduledEventsBuffer) {
            AudioTrack* track = mGraph->getMixer()->getTrack(ev.trackId);
            if (track) track->processMidi(ev);
        }
    }

    // Prevent issues if requested frames exceed buffer
    int32_t framesToProcessActual = std::min(numFrames, (int32_t)mLeftBuffer.size());
    
    // Read live input buffer
    extern std::unique_ptr<CircularAudioBuffer> gInputBuffer; // defined in NativeAudioEngine.cpp
    
    std::fill(mInputDataBuffer.begin(), mInputDataBuffer.begin() + (framesToProcessActual * 2), 0.0f);
    
    int inputFramesRead = 0;
    if (gInputBuffer) {
        // Read stereo data if available
        int available = gInputBuffer->availableRead() / 2; // Assuming stereo
        int framesToRead = std::min((int)framesToProcessActual, available);
        if (framesToRead > 0) {
            inputFramesRead = gInputBuffer->read(mInputDataBuffer.data(), framesToRead * 2) / 2;
        }
    }
    
    // Distribute input to armed/monitoring tracks
    if (inputFramesRead > 0) {
        auto tracks = mGraph->getMixer()->getTracksCopy();
        for (auto* track : tracks) {
            if (track->mIsArmed.load(std::memory_order_relaxed) || track->mIsMonitoring.load(std::memory_order_relaxed)) {
                track->processInput(mInputDataBuffer.data(), inputFramesRead);
            }
        }
    }

    if (isPlaying) {
        // Automation evaluation
        mModulationEngine.process(framesToProcessActual, mContext.sampleRate, mTransport.getBpm());
        
        auto tracks = mGraph->getMixer()->getTracksCopy();
        for (auto* track : tracks) {
            int tid = track->getId();
            
            // Modulation & Automation combination
            // Param Target 0 = Volume, 1 = Pan, 2 = Cutoff, 3 = Resonance
            float volOffset = mModulationEngine.getModulationOffset(0);
            float volVal = mAutomationEngine.evaluateParam(tid, 0, currentBeat);
            if (volVal != -1.0f) track->setVolume(volVal + volOffset);
            
            float panVal = mAutomationEngine.evaluateParam(tid, 1, currentBeat);
            if (panVal != -1.0f) track->setPan((panVal * 2.0f - 1.0f)); // map 0-1 to -1..1
            
            float rcVal = mAutomationEngine.evaluateParam(tid, 2, currentBeat);
            if (rcVal != -1.0f) {
                float lfoOffset = mModulationEngine.getModulationOffset(2);
                float targetCutoff = 20.0f + (rcVal + lfoOffset) * 19980.0f;
                if (targetCutoff < 20.0f) targetCutoff = 20.0f;
                if (targetCutoff > 20000.0f) targetCutoff = 20000.0f;
                
                AudioEvent e{};
                e.type = EventType::SetSynthCutoff;
                e.value = targetCutoff;
                track->processEvent(e);
            }
            
            float resVal = mAutomationEngine.evaluateParam(tid, 3, currentBeat);
            if (resVal != -1.0f) {
                AudioEvent e{};
                e.type = EventType::SetSynthResonance;
                e.value = resVal;
                track->processEvent(e);
            }

            // FX Parameter Automation
            auto activeValuesForTrack = mAutomationEngine.getAllActiveParams(tid, currentBeat);
            for (const auto& pair : activeValuesForTrack) {
                int targetStrId = pair.first;
                float val = pair.second;
                
                if (targetStrId >= 200000) {
                    int sendDestId = targetStrId - 200000;
                    track->setSendLevel(sendDestId, val);
                } else if (targetStrId >= 100000) {
                    int rem = targetStrId - 100000;
                    int fxIndex = rem / 1000;
                    int paramIndex = rem % 1000;
                    
                    if (track->getPluginGraph()) {
                        auto nodes = track->getPluginGraph()->getActiveNodes();
                        if (nodes && fxIndex >= 0 && fxIndex < nodes->size()) {
                            if ((*nodes)[fxIndex].fxNode) {
                                float modOffset = mModulationEngine.getModulationOffset(targetStrId);
                                (*nodes)[fxIndex].fxNode->setParameter(paramIndex, val + modOffset);
                            }
                        }
                    }
                }
            }
        }
    }

    if (isPlaying) {
        float masterVol = mAutomationEngine.evaluateParam(-1, 0, currentBeat);
        if (masterVol != -1.0f) {
            if (mGraph->getMaster()) mGraph->getMaster()->setVolume(masterVol);
        }
        
        if (mGraph->getMaster()) {
            auto activeMasterValues = mAutomationEngine.getAllActiveParams(-1, currentBeat);
            for (const auto& pair : activeMasterValues) {
                int targetStrId = pair.first;
                float val = pair.second;
                if (targetStrId >= 100000 && targetStrId < 200000) {
                    int rem = targetStrId - 100000;
                    int fxIndex = rem / 1000;
                    int paramIndex = rem % 1000;
                    auto nodes = mGraph->getMaster()->getRack().getPluginGraph().getActiveNodes();
                    if (nodes && fxIndex >= 0 && fxIndex < nodes->size()) {
                        if ((*nodes)[fxIndex].fxNode) {
                            float modOffset = mModulationEngine.getModulationOffset(targetStrId);
                            (*nodes)[fxIndex].fxNode->setParameter(paramIndex, val + modOffset);
                        }
                    }
                }
            }
        }
    }

    // Process DSP Graph using pre-allocated split buffer
    mGraph->process(mLeftBuffer.data(), mRightBuffer.data(), framesToProcessActual, mContext);
    
    // Process Metronome and mix directly into output buffers
    mMetronome.process(mLeftBuffer.data(), mRightBuffer.data(), framesToProcessActual, mTransport);
    
    int numChannels = oboeStream->getChannelCount();
    bool isFloat = oboeStream->getFormat() == oboe::AudioFormat::Float;

    float maxL = 0.0f;
    float maxR = 0.0f;

    // Denormal prevention and interleave output
    for (int i = 0; i < framesToProcessActual; ++i) {
        float l = Utils::preventDenormal(mLeftBuffer[i]);
        float r = Utils::preventDenormal(mRightBuffer[i]);
        
        // Safety Limiter
        if (std::isnan(l)) l = 0.0f;
        if (std::isnan(r)) r = 0.0f;
        if (l > 3.0f) l = 3.0f; else if (l < -3.0f) l = -3.0f; // Hard clip explosions to +/- 3.0
        if (r > 3.0f) r = 3.0f; else if (r < -3.0f) r = -3.0f;

        float aL = std::abs(l);
        float aR = std::abs(r);
        if (aL > maxL) maxL = aL;
        if (aR > maxR) maxR = aR;

        if (isFloat) {
            auto *floatData = static_cast<float *>(audioData);
            int index = i * numChannels;
            floatData[index] = l;
            if (numChannels > 1) {
                floatData[index + 1] = r;
            }
        } else {
            // Very basic I16 fallback to prevent crashes if Oboe falls back
            auto *shortData = static_cast<int16_t *>(audioData);
            int index = i * numChannels;
            shortData[index] = static_cast<int16_t>(l * 32767.0f);
            if (numChannels > 1) {
                shortData[index + 1] = static_cast<int16_t>(r * 32767.0f);
            }
        }
    }
    
    float currentPeakL = mMasterPeakL.load(std::memory_order_relaxed);
    float currentPeakR = mMasterPeakR.load(std::memory_order_relaxed);
    
    currentPeakL = maxL > currentPeakL ? maxL : currentPeakL * 0.9f;
    currentPeakR = maxR > currentPeakR ? maxR : currentPeakR * 0.9f;
    
    mMasterPeakL.store(currentPeakL, std::memory_order_relaxed);
    mMasterPeakR.store(currentPeakR, std::memory_order_relaxed);

    // Output silence for the remaining requested frames if any
    for (int i = framesToProcessActual; i < numFrames; ++i) {
        if (isFloat) {
            auto *floatData = static_cast<float *>(audioData);
            int index = i * numChannels;
            floatData[index] = 0.0f;
            if (numChannels > 1) {
                floatData[index + 1] = 0.0f;
            }
        } else {
            auto *shortData = static_cast<int16_t *>(audioData);
            int index = i * numChannels;
            shortData[index] = 0;
            if (numChannels > 1) {
                shortData[index + 1] = 0;
            }
        }
    }

    mContext.currentFrame += framesToProcessActual;

    mProfiler.endRender(numFrames, mContext.sampleRate);

    return oboe::DataCallbackResult::Continue;
}

bool AudioEngineCallback::onError(oboe::AudioStream *oboeStream, oboe::Result error) {
    if (error == oboe::Result::ErrorDisconnected && mEngine) {
        // Rebuild and reboot the stream asynchronously to prevent blocking Oboe
        std::thread restartThread([this]() {
            std::this_thread::sleep_for(std::chrono::milliseconds(500));
            mEngine->restart();
        });
        restartThread.detach();
        return true; 
    }
    return true;
}

void AudioEngineCallback::processOfflineBlock(float* outL, float* outR, int32_t numFrames) {
#if defined(__aarch64__)
    uint64_t fpcr_val;
    __asm__ __volatile__("mrs %0, fpcr" : "=r"(fpcr_val));
    fpcr_val |= (1 << 24); // FTZ
    __asm__ __volatile__("msr fpcr, %0" : : "r"(fpcr_val));
#elif defined(__arm__)
    uint32_t fpscr_val;
    __asm__ __volatile__("vmrs %0, fpscr" : "=r"(fpscr_val));
    fpscr_val |= (1 << 24); // FZ
    __asm__ __volatile__("vmsr fpscr, %0" : : "r"(fpscr_val));
#elif defined(__x86_64__) || defined(__i386__)
    _MM_SET_FLUSH_ZERO_MODE(_MM_FLUSH_ZERO_ON);
    _MM_SET_DENORMALS_ZERO_MODE(_MM_DENORMALS_ZERO_ON);
#endif

    processEvents();

    double currentBeat = mTransport.getCurrentBeat();
    
    if (mEngine && mEngine->getPerformanceEngine()) {
        mEngine->getPerformanceEngine()->processQuantization(currentBeat);
    }
    
    int32_t processFrames = std::min(numFrames, (int32_t)mLeftBuffer.size());
    bool isPlaying = mTransport.process(processFrames);
    
    mContext.tempo = static_cast<float>(mTransport.getBpm());
    mContext.currentBeat = currentBeat;
    mContext.beatsPerSample = 1.0 / ((60.0 / mContext.tempo) * mContext.sampleRate);
    mContext.isPlaying = isPlaying;
    mContext.isLooping = mTransport.isLooping();
    mContext.loopStartBeat = mTransport.getLoopStartBeat();
    mContext.loopEndBeat = mTransport.getLoopEndBeat();

    if (isPlaying) {
        mScheduledEventsBuffer.clear();
        double beatsPerSample = mContext.beatsPerSample;
        
        bool looping = mTransport.isLooping();
        double loopStart = mTransport.getLoopStartBeat();
        double loopEnd = mTransport.getLoopEndBeat();
        
        mScheduler.process(currentBeat, beatsPerSample, processFrames, mScheduledEventsBuffer, looping, loopStart, loopEnd);
        
        if (mEngine && mEngine->getPerformanceEngine()) {
            mEngine->getPerformanceEngine()->processEvents(currentBeat, beatsPerSample, processFrames, mScheduledEventsBuffer);
        }
        
        for (const auto& ev : mScheduledEventsBuffer) {
            AudioTrack* track = mGraph->getMixer()->getTrack(ev.trackId);
            if (track) track->processMidi(ev);
        }
    }
    
    int32_t framesToProcessActual = processFrames;
    
    if (isPlaying) {
        // Automation evaluation
        mModulationEngine.process(framesToProcessActual, mContext.sampleRate, mTransport.getBpm());
        
        auto tracks = mGraph->getMixer()->getTracksCopy();
        for (auto* track : tracks) {
            int tid = track->getId();
            
            float volOffset = mModulationEngine.getModulationOffset(0);
            float volVal = mAutomationEngine.evaluateParam(tid, 0, currentBeat);
            if (volVal != -1.0f) track->setVolume(volVal + volOffset);
            
            float panVal = mAutomationEngine.evaluateParam(tid, 1, currentBeat);
            if (panVal != -1.0f) track->setPan((panVal * 2.0f - 1.0f)); 
            
            float rcVal = mAutomationEngine.evaluateParam(tid, 2, currentBeat);
            if (rcVal != -1.0f) {
                float lfoOffset = mModulationEngine.getModulationOffset(2);
                float targetCutoff = 20.0f + (rcVal + lfoOffset) * 19980.0f;
                if (targetCutoff < 20.0f) targetCutoff = 20.0f;
                if (targetCutoff > 20000.0f) targetCutoff = 20000.0f;
                
                AudioEvent e{};
                e.type = EventType::SetSynthCutoff;
                e.value = targetCutoff;
                track->processEvent(e);
            }
            
            float resVal = mAutomationEngine.evaluateParam(tid, 3, currentBeat);
            if (resVal != -1.0f) {
                AudioEvent e{};
                e.type = EventType::SetSynthResonance;
                e.value = resVal;
                track->processEvent(e);
            }

            auto activeValuesForTrack = mAutomationEngine.getAllActiveParams(tid, currentBeat);
            for (const auto& pair : activeValuesForTrack) {
                int targetStrId = pair.first;
                float val = pair.second;
                
                if (targetStrId >= 200000) {
                    int sendDestId = targetStrId - 200000;
                    track->setSendLevel(sendDestId, val);
                } else if (targetStrId >= 100000) {
                    int rem = targetStrId - 100000;
                    int fxIndex = rem / 1000;
                    int paramIndex = rem % 1000;
                    
                    if (track->getPluginGraph()) {
                        auto nodes = track->getPluginGraph()->getActiveNodes();
                        if (nodes && fxIndex >= 0 && fxIndex < nodes->size()) {
                            if ((*nodes)[fxIndex].fxNode) {
                                float modOffset = mModulationEngine.getModulationOffset(targetStrId);
                                (*nodes)[fxIndex].fxNode->setParameter(paramIndex, val + modOffset);
                            }
                        }
                    }
                }
            }
        }
    }
    
    // Master volume automation (TargetType Master -> trackId = "master" -> -1)
    float masterVol = mAutomationEngine.evaluateParam(-1, 0, currentBeat);
    if (masterVol != -1.0f) {
        if (mGraph->getMaster()) mGraph->getMaster()->setVolume(masterVol);
    }
    
    float masterPan = mAutomationEngine.evaluateParam(-1, 1, currentBeat);
    if (masterPan != -1.0f) {
        if (mGraph->getMaster()) mGraph->getMaster()->setMono(masterPan < 0.5f); // example parsing if we want pan/mono
    }
    
    if (mGraph->getMaster()) {
        auto activeMasterValues = mAutomationEngine.getAllActiveParams(-1, currentBeat);
        for (const auto& pair : activeMasterValues) {
            int targetStrId = pair.first;
            float val = pair.second;
            if (targetStrId >= 100000 && targetStrId < 200000) {
                int rem = targetStrId - 100000;
                int fxIndex = rem / 1000;
                int paramIndex = rem % 1000;
                auto nodes = mGraph->getMaster()->getRack().getPluginGraph().getActiveNodes();
                if (nodes && fxIndex >= 0 && fxIndex < nodes->size()) {
                    if ((*nodes)[fxIndex].fxNode) {
                        float modOffset = mModulationEngine.getModulationOffset(targetStrId);
                        (*nodes)[fxIndex].fxNode->setParameter(paramIndex, val + modOffset);
                    }
                }
            }
        }
    }

    std::fill(outL, outL + framesToProcessActual, 0.0f);
    std::fill(outR, outR + framesToProcessActual, 0.0f);

    mGraph->process(outL, outR, framesToProcessActual, mContext);
    
    // Metronome might not render in offline, but if we wanted to:
    // mMetronome.process(outL, outR, framesToProcessActual, mTransport);
}
