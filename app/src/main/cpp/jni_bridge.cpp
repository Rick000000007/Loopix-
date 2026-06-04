#include <jni.h>
#include "audio/NativeAudioEngine.h"
#include "audio/NativePerformanceEngine.h"

// We use a global pointer for simplicity in this step.
// For production, maybe store pointer in kotlin via long.
static NativeAudioEngine* engine = nullptr;

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeStartEngine(JNIEnv* env, jobject /* this */) {
    if (engine == nullptr) {
        engine = new NativeAudioEngine();
    }
    engine->start();
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeStopEngine(JNIEnv* env, jobject /* this */) {
    if (engine != nullptr) {
        engine->stop();
        delete engine;
        engine = nullptr;
    }
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_example_audio_NativeAudioEngine_enableAudioInput(JNIEnv* env, jobject /* this */) {
    return engine ? engine->enableAudioInput() : false;
}

extern "C" JNIEXPORT jdouble JNICALL
Java_com_example_audio_NativeAudioEngine_getLatency(JNIEnv* env, jobject /* this */) {
    return engine ? engine->getLatency() : 0.0;
}

extern "C" JNIEXPORT jfloat JNICALL
Java_com_example_audio_NativeAudioEngine_getCpuLoad(JNIEnv* env, jobject /* this */) {
    return engine ? engine->getCpuLoad() : 0.0f;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_example_audio_NativeAudioEngine_getSampleRate(JNIEnv* env, jobject /* this */) {
    return engine ? engine->getSampleRate() : 0;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_example_audio_NativeAudioEngine_getAudioApi(JNIEnv* env, jobject /* this */) {
    return engine ? engine->getAudioApi() : 0;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_example_audio_NativeAudioEngine_isMmap(JNIEnv* env, jobject /* this */) {
    return engine ? engine->isMmap() : false;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_example_audio_NativeAudioEngine_getBufferSizeInFrames(JNIEnv* env, jobject /* this */) {
    return engine ? engine->getBufferSizeInFrames() : 0;
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_createTrack(JNIEnv* env, jobject /* this */, jint trackId) {
    if (engine) engine->createTrack(trackId);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_removeTrack(JNIEnv* env, jobject /* this */, jint trackId) {
    if (engine) engine->removeTrack(trackId);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setTrackVolume(JNIEnv* env, jobject /* this */, jint trackId, jfloat volume) {
    if (engine) engine->setTrackVolume(trackId, volume);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setMasterVolume(JNIEnv* env, jobject /* this */, jfloat volume) {
    if (engine) engine->setMasterVolume(volume);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setMasterMute(JNIEnv* env, jobject /* this */, jboolean mute) {
    if (engine) engine->setMasterMute(mute);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setMasterMono(JNIEnv* env, jobject /* this */, jboolean mono) {
    if (engine) engine->setMasterMono(mono);
}

extern "C" JNIEXPORT jfloat JNICALL
Java_com_example_audio_NativeAudioEngine_getMasterPeakLeft(JNIEnv* env, jobject /* this */) {
    if (engine) return engine->getMasterPeakLeft();
    return 0.0f;
}

extern "C" JNIEXPORT jfloat JNICALL
Java_com_example_audio_NativeAudioEngine_getMasterPeakRight(JNIEnv* env, jobject /* this */) {
    if (engine) return engine->getMasterPeakRight();
    return 0.0f;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_example_audio_NativeAudioEngine_getAndClearMasterClip(JNIEnv* env, jobject /* this */) {
    if (engine) return engine->getAndClearMasterClip();
    return false;
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setTrackPan(JNIEnv* env, jobject /* this */, jint trackId, jfloat pan) {
    if (engine) engine->setTrackPan(trackId, pan);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_muteTrack(JNIEnv* env, jobject /* this */, jint trackId, jboolean mute) {
    if (engine) engine->muteTrack(trackId, mute);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setTrackType(JNIEnv* env, jobject, jint trackId, jint type) {
    if (engine) engine->setTrackType(trackId, type);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setOutputTarget(JNIEnv* env, jobject, jint trackId, jint targetId) {
    if (engine) engine->setOutputTarget(trackId, targetId);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_addSend(JNIEnv* env, jobject, jint trackId, jint targetId) {
    if (engine) engine->addSend(trackId, targetId);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_addSidechainSend(JNIEnv* env, jobject, jint trackId, jint targetId) {
    if (engine) engine->addSidechainSend(trackId, targetId);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_removeSend(JNIEnv* env, jobject, jint trackId, jint targetId) {
    if (engine) engine->removeSend(trackId, targetId);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setSendLevel(JNIEnv* env, jobject, jint trackId, jint targetId, jfloat level) {
    if (engine) engine->setSendLevel(trackId, targetId, level);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeNoteOn(JNIEnv* env, jobject /* this */, jint trackId, jint note, jfloat velocity) {
    if (engine) engine->noteOn(trackId, note, velocity);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeNoteOff(JNIEnv* env, jobject /* this */, jint trackId, jint note) {
    if (engine) engine->noteOff(trackId, note);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSetSynthWaveform(JNIEnv* env, jobject /* this */, jint trackId, jint waveform) {
    if (engine) engine->setSynthWaveform(trackId, waveform);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSetSynthOscBWaveform(JNIEnv* env, jobject /* this */, jint trackId, jint waveform) {
    if (engine) engine->setSynthOscBWaveform(trackId, waveform);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSetSynthOscAMix(JNIEnv* env, jobject /* this */, jint trackId, jfloat mix) {
    if (engine) engine->setSynthOscAMix(trackId, mix);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSetSynthOscBMix(JNIEnv* env, jobject /* this */, jint trackId, jfloat mix) {
    if (engine) engine->setSynthOscBMix(trackId, mix);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSetSynthOscADetune(JNIEnv* env, jobject /* this */, jint trackId, jfloat detune) {
    if (engine) engine->setSynthOscADetune(trackId, detune);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSetSynthOscBDetune(JNIEnv* env, jobject /* this */, jint trackId, jfloat detune) {
    if (engine) engine->setSynthOscBDetune(trackId, detune);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSetSynthNoiseMix(JNIEnv* env, jobject /* this */, jint trackId, jfloat mix) {
    if (engine) engine->setSynthNoiseMix(trackId, mix);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSetSynthNoiseType(JNIEnv* env, jobject /* this */, jint trackId, jint type) {
    if (engine) engine->setSynthNoiseType(trackId, type);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSetSynthNoiseTone(JNIEnv* env, jobject /* this */, jint trackId, jfloat tone) {
    if (engine) engine->setSynthNoiseTone(trackId, tone);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSetSynthNoiseStereo(JNIEnv* env, jobject /* this */, jint trackId, jfloat stereo) {
    if (engine) engine->setSynthNoiseStereo(trackId, stereo);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSetSynthSubMix(JNIEnv* env, jobject /* this */, jint trackId, jfloat mix) {
    if (engine) engine->setSynthSubMix(trackId, mix);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSetSynthSubWaveform(JNIEnv* env, jobject /* this */, jint trackId, jint waveform) {
    if (engine) engine->setSynthSubWaveform(trackId, waveform);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSetSynthSubOctave(JNIEnv* env, jobject /* this */, jint trackId, jint octave) {
    if (engine) engine->setSynthSubOctave(trackId, octave);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSetSynthFilterMode(JNIEnv* env, jobject /* this */, jint trackId, jint mode) {
    if (engine) engine->setSynthFilterMode(trackId, mode);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSetSynthCutoff(JNIEnv* env, jobject /* this */, jint trackId, jfloat cutoff) {
    if (engine) engine->setSynthCutoff(trackId, cutoff);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSetSynthResonance(JNIEnv* env, jobject /* this */, jint trackId, jfloat resonance) {
    if (engine) engine->setSynthResonance(trackId, resonance);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setSynthFilter2Enable(JNIEnv* env, jobject /* this */, jint trackId, jboolean enable) {
    if (engine) engine->setSynthFilter2Enable(trackId, enable);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setSynthFilter2Mode(JNIEnv* env, jobject /* this */, jint trackId, jint mode) {
    if (engine) engine->setSynthFilter2Mode(trackId, mode);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setSynthFilter2Cutoff(JNIEnv* env, jobject /* this */, jint trackId, jfloat cutoff) {
    if (engine) engine->setSynthFilter2Cutoff(trackId, cutoff);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setSynthFilter2Resonance(JNIEnv* env, jobject /* this */, jint trackId, jfloat resonance) {
    if (engine) engine->setSynthFilter2Resonance(trackId, resonance);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setSynthFilter2Drive(JNIEnv* env, jobject /* this */, jint trackId, jfloat drive) {
    if (engine) engine->setSynthFilter2Drive(trackId, drive);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setSynthFilterRouting(JNIEnv* env, jobject /* this */, jint trackId, jint routing) {
    if (engine) engine->setSynthFilterRouting(trackId, routing);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setSynthFilterBlend(JNIEnv* env, jobject /* this */, jint trackId, jfloat blend) {
    if (engine) engine->setSynthFilterBlend(trackId, blend);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSetSynthLfoRate(JNIEnv* env, jobject /* this */, jint trackId, jfloat rate) {
    if (engine) engine->setSynthLfoRate(trackId, rate);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSetSynthLfoParam(JNIEnv* env, jobject /* this */, jint trackId, jint lfoIndex, jint paramIndex, jfloat value) {
    if (engine) engine->setSynthLfoParam(trackId, lfoIndex, paramIndex, value);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSetSynthLfoDepth(JNIEnv* env, jobject /* this */, jint trackId, jfloat depth) {
    if (engine) engine->setSynthLfoDepth(trackId, depth);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSetSynthAttack(JNIEnv* env, jobject /* this */, jint trackId, jfloat attack) {
    if (engine) engine->setSynthAttack(trackId, attack);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSetSynthMsegParam(JNIEnv* env, jobject /* this */, jint trackId, jint envIndex, jint stageIndex, jint paramType, jfloat value) {
    if (engine) engine->setSynthMsegParam(trackId, envIndex, stageIndex, paramType, value);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSetSynthDecay(JNIEnv* env, jobject /* this */, jint trackId, jfloat decay) {
    if (engine) engine->setSynthDecay(trackId, decay);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSetSynthSustain(JNIEnv* env, jobject /* this */, jint trackId, jfloat sustain) {
    if (engine) engine->setSynthSustain(trackId, sustain);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSetSynthRelease(JNIEnv* env, jobject /* this */, jint trackId, jfloat release) {
    if (engine) engine->setSynthRelease(trackId, release);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSetSynthUnisonDetune(JNIEnv* env, jobject /* this */, jint trackId, jfloat detune) {
    if (engine) engine->setSynthUnisonDetune(trackId, detune);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSetSynthModRoute(JNIEnv* env, jobject, jint trackId, jint routeId, jint source, jint dest, jfloat amount, jboolean enabled, jboolean bipolar) {
    if (engine) engine->setSynthModRoute(trackId, routeId, source, dest, amount, enabled, bipolar);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSetSynthStudioFxParam(JNIEnv* env, jobject, jint trackId, jint fxId, jint paramIndex, jfloat value) {
    if (engine) {
        engine->setSynthStudioFxParam(trackId, fxId, paramIndex, value);
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSetSynthStudioFxOrder(JNIEnv* env, jobject, jint trackId, jint slot, jint fxId) {
    if (engine) {
        engine->setSynthStudioFxOrder(trackId, slot, fxId);
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSetSynthMacro(JNIEnv* env, jobject, jint trackId, jint macroIndex, jfloat value) {
    if (engine) engine->setSynthMacro(trackId, macroIndex, value);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeAddMacroRoute(JNIEnv* env, jobject, jint trackId, jint macroIndex, jint dest, jfloat minVal, jfloat maxVal, jint curveType) {
    if (engine) engine->addMacroRoute(trackId, macroIndex, dest, minVal, maxVal, curveType);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeClearMacroRoutes(JNIEnv* env, jobject, jint trackId) {
    if (engine) engine->clearMacroRoutes(trackId);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSetSynthFX(JNIEnv* env, jobject, jint trackId, jfloat distMix, jfloat distDrive, jfloat chorusMix, jfloat chorusRate, jfloat delayMix, jfloat delayFbk, jfloat reverbMix, jfloat reverbDecay) {
    if (engine) engine->setSynthFX(trackId, distMix, distDrive, chorusMix, chorusRate, delayMix, delayFbk, reverbMix, reverbDecay);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setSynthUnisonSpread(JNIEnv* env, jobject /* this */, jint trackId, jfloat spread) {
    if (engine) engine->setSynthUnisonSpread(trackId, spread);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setSynthWavetablePos(JNIEnv* env, jobject /* this */, jint trackId, jfloat pos) {
    if (engine) engine->setSynthWavetablePos(trackId, pos);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setSynthOscAWavetable(JNIEnv* env, jobject /* this */, jint trackId, jint tableIndex) {
    if (engine) engine->setSynthOscAWavetable(trackId, tableIndex);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setSynthOscAWtPos(JNIEnv* env, jobject /* this */, jint trackId, jfloat pos) {
    if (engine) engine->setSynthOscAWtPos(trackId, pos);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setSynthOscAWtMorph(JNIEnv* env, jobject /* this */, jint trackId, jfloat morph) {
    if (engine) engine->setSynthOscAWtMorph(trackId, morph);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setSynthOscAWarpType(JNIEnv* env, jobject /* this */, jint trackId, jint type) {
    if (engine) engine->setSynthOscAWarpType(trackId, type);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setSynthOscAWarp(JNIEnv* env, jobject /* this */, jint trackId, jfloat warp) {
    if (engine) engine->setSynthOscAWarp(trackId, warp);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setSynthOscBWavetable(JNIEnv* env, jobject /* this */, jint trackId, jint tableIndex) {
    if (engine) engine->setSynthOscBWavetable(trackId, tableIndex);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setSynthOscBWtPos(JNIEnv* env, jobject /* this */, jint trackId, jfloat pos) {
    if (engine) engine->setSynthOscBWtPos(trackId, pos);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setSynthOscBWtMorph(JNIEnv* env, jobject /* this */, jint trackId, jfloat morph) {
    if (engine) engine->setSynthOscBWtMorph(trackId, morph);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setSynthOscBWarpType(JNIEnv* env, jobject /* this */, jint trackId, jint type) {
    if (engine) engine->setSynthOscBWarpType(trackId, type);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setSynthOscBWarp(JNIEnv* env, jobject /* this */, jint trackId, jfloat warp) {
    if (engine) engine->setSynthOscBWarp(trackId, warp);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setSynthDrive(JNIEnv* env, jobject /* this */, jint trackId, jfloat drive) {
    if (engine) engine->setSynthDrive(trackId, drive);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setSynthGlideTime(JNIEnv* env, jobject /* this */, jint trackId, jfloat glide) {
    if (engine) engine->setSynthGlideTime(trackId, glide);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setSynthExtensionParam(JNIEnv* env, jobject /* this */, jint trackId, jint paramIndex, jfloat value) {
    if (engine) engine->setSynthExtensionParam(trackId, paramIndex, value);
}

extern "C" JNIEXPORT jfloatArray JNICALL
Java_com_example_audio_NativeAudioEngine_getSynthVisualState(JNIEnv* env, jobject /* this */, jint trackId) {
    if (!engine) return nullptr;
    std::vector<float> state = engine->getSynthVisualState(trackId);
    if (state.empty()) return nullptr;
    jfloatArray result = env->NewFloatArray(state.size());
    env->SetFloatArrayRegion(result, 0, state.size(), state.data());
    return result;
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_addReverbToTrack(JNIEnv* env, jobject /* this */, jint trackId) {
    if (engine) engine->addReverbToTrack(trackId);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_addDelayToTrack(JNIEnv* env, jobject /* this */, jint trackId) {
    if (engine) engine->addDelayToTrack(trackId);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_addEqToTrack(JNIEnv* env, jobject /* this */, jint trackId) {
    if (engine) engine->addEqToTrack(trackId);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_addDistortionToTrack(JNIEnv* env, jobject /* this */, jint trackId) {
    if (engine) engine->addDistortionToTrack(trackId);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setFxParameter(JNIEnv* env, jobject /* this */, jint trackId, jint fxIndex, jint paramIndex, jfloat value) {
    if (engine) engine->setFxParameter(trackId, fxIndex, paramIndex, value);
}

extern "C" JNIEXPORT jfloat JNICALL
Java_com_example_audio_NativeAudioEngine_getFxParameter(JNIEnv* env, jobject /* this */, jint trackId, jint fxIndex, jint paramIndex) {
    if (engine) return engine->getFxParameter(trackId, fxIndex, paramIndex);
    return 0.0f;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_example_audio_NativeAudioEngine_nativeAddSynthToTrack(JNIEnv* env, jobject /* this */, jint trackId, jint pluginConfigId) {
    return engine ? engine->addSynthToTrack(trackId, pluginConfigId) : -1;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_example_audio_NativeAudioEngine_addFxToTrack(JNIEnv* env, jobject /* this */, jint trackId, jint pluginConfigId) {
    return engine ? engine->addFxToTrack(trackId, pluginConfigId) : -1;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_example_audio_NativeAudioEngine_addFxToTrackWithRouting(JNIEnv* env, jobject /* this */, jint trackId, jint pluginConfigId, jint routing) {
    return engine ? engine->addFxToTrackWithRouting(trackId, pluginConfigId, routing) : -1;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_example_audio_NativeAudioEngine_addMidiFxToTrack(JNIEnv* env, jobject /* this */, jint trackId, jint pluginConfigId) {
    return engine ? engine->addMidiFxToTrack(trackId, pluginConfigId) : -1;
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_removePlugin(JNIEnv* env, jobject /* this */, jint trackId, jint pluginId) {
    if (engine) engine->removePlugin(trackId, pluginId);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_reorderPlugin(JNIEnv* env, jobject /* this */, jint trackId, jint pluginId, jint newIndex) {
    if (engine) engine->reorderPlugin(trackId, pluginId, newIndex);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setPluginBypass(JNIEnv* env, jobject /* this */, jint trackId, jint pluginId, jboolean bypassed) {
    if (engine) engine->setPluginBypass(trackId, pluginId, bypassed);
}

// Audio Editing
extern "C" JNIEXPORT jboolean JNICALL
Java_com_example_audio_NativeAudioEngine_splitRegion(JNIEnv* env, jobject /* this */, jint trackId, jint regionIndex, jdouble splitBeat) {
    return engine ? engine->splitRegion(trackId, regionIndex, splitBeat) : false;
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setRegionSlipOffset(JNIEnv* env, jobject /* this */, jint trackId, jint regionIndex, jdouble offsetBeats) {
    if (engine) engine->setRegionSlipOffset(trackId, regionIndex, offsetBeats);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setRegionClipGain(JNIEnv* env, jobject /* this */, jint trackId, jint regionIndex, jfloat gain) {
    if (engine) engine->setRegionClipGain(trackId, regionIndex, gain);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_addRegionWarpMarker(JNIEnv* env, jobject /* this */, jint trackId, jint regionIndex, jdouble sourceBeat, jdouble targetBeat) {
    if (engine) engine->addRegionWarpMarker(trackId, regionIndex, sourceBeat, targetBeat);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_applyCrossfade(JNIEnv* env, jobject /* this */, jint trackId, jint regionIndexLeft, jint regionIndexRight, jdouble overlapBeats) {
    if (engine) engine->applyCrossfade(trackId, regionIndexLeft, regionIndexRight, overlapBeats);
}

// Vocal Production API
extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_analyzeVocalPitch(JNIEnv* env, jobject /* this */, jint trackId, jint regionIndex) {
    if (engine) engine->analyzeVocalPitch(trackId, regionIndex);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setVocalPitchCorrection(JNIEnv* env, jobject /* this */, jint trackId, jint regionIndex, jint noteIndex, jfloat correctedPitch, jfloat drift, jfloat vibrato, jfloat formant) {
    if (engine) engine->setVocalPitchCorrection(trackId, regionIndex, noteIndex, correctedPitch, drift, vibrato, formant);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_alignVocalRegion(JNIEnv* env, jobject /* this */, jint targetTrackId, jint targetRegionIndex, jint refTrackId, jint refRegionIndex) {
    if (engine) engine->alignVocalRegion(targetTrackId, targetRegionIndex, refTrackId, refRegionIndex);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_snapVocalToScale(JNIEnv* env, jobject /* this */, jint trackId, jint regionIndex, jint scaleType, jint keyRoot) {
    if (engine) engine->snapVocalToScale(trackId, regionIndex, scaleType, keyRoot);
}

// Transport
extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_play(JNIEnv* env, jobject /* this */) {
    if (engine) engine->play();
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_stopPlayback(JNIEnv* env, jobject /* this */) {
    if (engine) engine->stopPlayback();
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_pause(JNIEnv* env, jobject /* this */) {
    if (engine) engine->pausePlayback();
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setBpm(JNIEnv* env, jobject /* this */, jdouble bpm) {
    if (engine) engine->setBpm(bpm);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_seekToBeat(JNIEnv* env, jobject /* this */, jdouble beat) {
    if (engine) engine->seekToBeat(beat);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setTransportLooping(JNIEnv* env, jobject /* this */, jboolean loop) {
    if (engine) engine->setTransportLooping(loop);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setTransportLoopPoints(JNIEnv* env, jobject /* this */, jdouble startBeat, jdouble endBeat) {
    if (engine) engine->setTransportLoopPoints(startBeat, endBeat);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setTimeSignature(JNIEnv* env, jobject /* this */, jint numerator, jint denominator) {
    if (engine) engine->setTimeSignature(numerator, denominator);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setMetronomeEnabled(JNIEnv* env, jobject /* this */, jboolean enabled) {
    if (engine) engine->setMetronomeEnabled(enabled);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setMetronomeVolume(JNIEnv* env, jobject /* this */, jfloat volume) {
    if (engine) engine->setMetronomeVolume(volume);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setMetronomeSoundType(JNIEnv* env, jobject /* this */, jint type) {
    if (engine) engine->setMetronomeSoundType(type);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setMetronomePlayDuringPlayback(JNIEnv* env, jobject /* this */, jboolean play) {
    if (engine) engine->setMetronomePlayDuringPlayback(play);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setMetronomePlayDuringRecording(JNIEnv* env, jobject /* this */, jboolean play) {
    if (engine) engine->setMetronomePlayDuringRecording(play);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setMetronomeLatencyCompensation(JNIEnv* env, jobject /* this */, jfloat ms) {
    if (engine) engine->setMetronomeLatencyCompensation(ms);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_startCountIn(JNIEnv* env, jobject /* this */, jint bars) {
    if (engine) engine->startCountIn(bars);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_createTestSequence(JNIEnv* env, jobject /* this */) {
    if (engine) engine->createTestSequence();
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_clearClips(JNIEnv* env, jobject /* this */) {
    if (engine) engine->clearClips();
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_beginClipSync(JNIEnv* env, jobject /* this */) {
    if (engine) engine->beginClipSync();
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_commitClipSync(JNIEnv* env, jobject /* this */) {
    if (engine) engine->commitClipSync();
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_addMidiClip(JNIEnv* env, jobject /* this */, jint trackId, jdouble startBeat, jdouble endBeat, jfloatArray notesData) {
    if (engine && notesData != nullptr) {
        jsize len = env->GetArrayLength(notesData);
        if (len % 4 != 0) return;
        
        jfloat* data = env->GetFloatArrayElements(notesData, nullptr);
        std::vector<float> notes(data, data + len);
        env->ReleaseFloatArrayElements(notesData, data, JNI_ABORT); // read-only
        
        engine->addMidiClip(trackId, startBeat, endBeat, notes);
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_addAudioClip(JNIEnv* env, jobject /* this */, jint trackId, jstring pathStr, jint fd, jdouble startBeat, jdouble durationBeats, jdouble sourceStartBeat, jdouble fadeInBeats, jdouble fadeOutBeats) {
    if (engine && pathStr != nullptr) {
        const char *pathChars = env->GetStringUTFChars(pathStr, nullptr);
        std::string path(pathChars);
        env->ReleaseStringUTFChars(pathStr, pathChars);
        engine->addAudioClip(trackId, path, fd, startBeat, durationBeats, sourceStartBeat, fadeInBeats, fadeOutBeats);
    }
}

extern "C" JNIEXPORT jdouble JNICALL
Java_com_example_audio_NativeAudioEngine_getPlayheadPosition(JNIEnv* env, jobject /* this */) {
    return engine ? engine->getPlayheadPosition() : 0.0;
}

extern "C" JNIEXPORT jfloatArray JNICALL
Java_com_example_audio_NativeAudioEngine_getTrackLevels(JNIEnv* env, jobject /* this */) {
    if (!engine) return env->NewFloatArray(0);
    std::vector<float> levels = engine->getTrackLevels();
    jfloatArray result = env->NewFloatArray(levels.size());
    if (result == nullptr) return nullptr;
    if (levels.size() > 0) {
        env->SetFloatArrayRegion(result, 0, levels.size(), levels.data());
    }
    return result;
}

extern "C" JNIEXPORT jfloatArray JNICALL
Java_com_example_audio_NativeAudioEngine_getMasteringAnalysis(JNIEnv* env, jobject /* this */) {
    if (!engine) return env->NewFloatArray(0);
    std::vector<float> analysis = engine->getMasteringAnalysis();
    jfloatArray result = env->NewFloatArray(analysis.size());
    if (result == nullptr) return nullptr;
    if (analysis.size() > 0) {
        env->SetFloatArrayRegion(result, 0, analysis.size(), analysis.data());
    }
    return result;
}

extern "C" JNIEXPORT jfloatArray JNICALL
Java_com_example_audio_NativeAudioEngine_getPluginAnalysis(JNIEnv* env, jobject /* this */, jint trackId, jint fxIndex, jboolean isOutput) {
    if (!engine) return env->NewFloatArray(0);
    std::vector<float> analysis = engine->getPluginAnalysis(trackId, fxIndex, isOutput);
    jfloatArray result = env->NewFloatArray(analysis.size());
    if (result == nullptr) return nullptr;
    if (analysis.size() > 0) {
        env->SetFloatArrayRegion(result, 0, analysis.size(), analysis.data());
    }
    return result;
}

extern "C" JNIEXPORT jfloatArray JNICALL
Java_com_example_audio_NativeAudioEngine_getTrackAnalysis(JNIEnv* env, jobject /* this */, jint trackId) {
    if (!engine) return env->NewFloatArray(0);
    std::vector<float> analysis = engine->getTrackAnalysis(trackId);
    jfloatArray result = env->NewFloatArray(analysis.size());
    if (result == nullptr) return nullptr;
    if (analysis.size() > 0) {
        env->SetFloatArrayRegion(result, 0, analysis.size(), analysis.data());
    }
    return result;
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_updateMasteringPreset(JNIEnv* env, jobject /* this */, jfloat limiterCeiling, jfloat eqLow, jfloat eqHigh, jfloat stereoWidth, jfloat saturation) {
    if (engine) engine->updateMasteringPreset(limiterCeiling, eqLow, eqHigh, stereoWidth, saturation);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_loadSample(JNIEnv* env, jobject /* this */, jint trackId, jstring pathStr, jint fd) {
    if (engine) {
        const char *path = env->GetStringUTFChars(pathStr, 0);
        engine->loadSample(trackId, std::string(path), fd);
        env->ReleaseStringUTFChars(pathStr, path);
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_triggerSample(JNIEnv* env, jobject /* this */, jint trackId, jfloat pitchOffset, jfloat velocity) {
    if (engine) engine->triggerSample(trackId, pitchOffset, velocity);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setSamplePitch(JNIEnv* env, jobject /* this */, jint trackId, jfloat pitch) {
    if (engine) engine->setSamplePitch(trackId, pitch);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setLoopMode(JNIEnv* env, jobject /* this */, jint trackId, jboolean loop) {
    if (engine) engine->setLoopMode(trackId, loop);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setTimestretch(JNIEnv* env, jobject /* this */, jint trackId, jboolean enabled, jfloat ratio) {
    if (engine) engine->setTimestretch(trackId, enabled, ratio);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setDrumChopMode(JNIEnv* env, jobject /* this */, jint trackId, jboolean enabled) {
    if (engine) engine->setDrumChopMode(trackId, enabled);
}

// Automation
extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setAutomationPoint(JNIEnv* env, jobject /* this */, jint trackId, jint paramTarget, jdouble beatPos, jfloat value, jfloat tension) {
    if (engine) engine->setAutomationPoint(trackId, paramTarget, beatPos, value, tension);
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_example_audio_NativeAudioEngine_exportMidiFile(JNIEnv* env, jobject /* this */, jstring pathStr, jdouble bpm) {
    if (!engine) return false;
    const char *path = env->GetStringUTFChars(pathStr, 0);
    bool result = false; // Add real track gathering here if engine exposed it
    env->ReleaseStringUTFChars(pathStr, path);
    return result;
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_removeAutomationPoint(JNIEnv* env, jobject /* this */, jint trackId, jint paramTarget, jdouble beatPos) {
    if (engine) engine->removeAutomationPoint(trackId, paramTarget, beatPos);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_bindAutomation(JNIEnv* env, jobject /* this */, jint trackId, jint paramTarget, jint pluginId) {
    // Implement
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_enableAutomationRecording(JNIEnv* env, jobject /* this */, jint trackId, jint paramTarget, jboolean enable) {
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setExportConfig(JNIEnv* env, jobject /* this */, jint sampleRate, jint bitDepth, jint quality) {
    // Config will be applied during next renderOffline if we store it.
    // However, NativeExportEngine is created per render. 
    // We can store it globally or pass it to NativeAudioEngine.
    if (engine) engine->setExportConfig(sampleRate, bitDepth, quality);
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_example_audio_NativeAudioEngine_renderOffline(JNIEnv* env, jclass clazz, jstring path, jdouble startBeat, jdouble endBeat, jint format) {
    if (!engine) return false;
    const char *pathStr = env->GetStringUTFChars(path, nullptr);
    
    // Setup callback
    JavaVM* jvm;
    env->GetJavaVM(&jvm);
    
    // We get a global ref to clazz to use in threads, but wait, NativeExportEngine renders synchronously on this thread!
    // So we can just use the current env directly!
    jmethodID progressMethodId = env->GetStaticMethodID(clazz, "onExportProgress", "(F)V");
    
    engine->setExportGraphCallback([env, clazz, progressMethodId](float progress) {
        if (progressMethodId) {
            env->CallStaticVoidMethod(clazz, progressMethodId, progress);
        }
    });

    bool result = engine->renderOffline(pathStr, startBeat, endBeat, format);
    env->ReleaseStringUTFChars(path, pathStr);
    
    engine->setExportGraphCallback(nullptr);
    return result;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_example_audio_NativeAudioEngine_startRecording(JNIEnv* env, jobject /* this */, jstring path) {
    if (!engine) return false;
    const char *pathStr = env->GetStringUTFChars(path, nullptr);
    bool result = engine->startRecording(pathStr);
    env->ReleaseStringUTFChars(path, pathStr);
    return result;
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setQuantization(JNIEnv* env, jobject /* this */, jdouble beats) {
    if (engine) engine->setQuantization(beats);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_launchClip(JNIEnv* env, jobject /* this */, jint trackId, jint clipId) {
    if (engine) engine->launchClip(trackId, clipId);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_stopTrack(JNIEnv* env, jobject /* this */, jint trackId) {
    if (engine) engine->stopTrack(trackId);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_stopAllClips(JNIEnv* env, jobject /* this */) {
    if (engine) engine->stopAllClips();
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_addPerformanceMidiClip(JNIEnv* env, jobject /* this */, jint clipId, jint trackId, jdouble lengthBeats, jfloatArray notesData) {
    if (!engine || !engine->getPerformanceEngine()) return;
    
    jsize len = env->GetArrayLength(notesData);
    jfloat* data = env->GetFloatArrayElements(notesData, nullptr);
    
    auto clip = std::make_shared<MidiClip>(0.0, lengthBeats);
    for (int i = 0; i + 3 < len; i += 4) {
        ScheduledMidiEvent ev;
        ev.trackId = trackId;
        ev.startBeat = static_cast<double>(data[i]);
        ev.endBeat = static_cast<double>(data[i+1]);
        ev.note = static_cast<int>(data[i+2]);
        ev.velocity = data[i+3];
        clip->addEvent(ev);
    }
    env->ReleaseFloatArrayElements(notesData, data, JNI_ABORT);
    
    engine->getPerformanceEngine()->addPerformanceMidiClip(clipId, trackId, lengthBeats, clip);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setPerformanceXY(JNIEnv* env, jobject /* this */, jfloat x, jfloat y) {
    if (engine) engine->setPerformanceXY(x, y);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_stopRecording(JNIEnv* env, jobject /* this */) {
    if (engine) engine->stopRecording();
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_armTrack(JNIEnv* env, jobject /* this */, jint trackId, jboolean armed) {
    if (engine) engine->armTrack(trackId, armed);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_enableMonitoring(JNIEnv* env, jobject /* this */, jint trackId, jboolean monitor) {
    if (engine) engine->enableMonitoring(trackId, monitor);
}

// MIDI Hardware API
extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_onMidiMessage(JNIEnv* env, jobject /* this */, jint deviceId, jint cableId, jbyteArray data, jint length, jlong timestampNs) {
    if (engine) {
        jbyte* buffer = env->GetByteArrayElements(data, NULL);
        engine->onMidiMessage(deviceId, cableId, reinterpret_cast<const uint8_t*>(buffer), length, timestampNs);
        env->ReleaseByteArrayElements(data, buffer, JNI_ABORT);
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_connectMidiDeviceToTrack(JNIEnv* env, jobject /* this */, jint deviceId, jint trackId) {
    if (engine) engine->connectMidiDeviceToTrack(deviceId, trackId);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_disconnectMidiDeviceFromTrack(JNIEnv* env, jobject /* this */, jint deviceId, jint trackId) {
    if (engine) engine->disconnectMidiDeviceFromTrack(deviceId, trackId);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setMidiClockExternalSync(JNIEnv* env, jobject /* this */, jboolean enable) {
    if (engine) engine->setMidiClockExternalSync(enable);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_routeMidiToLearnEngine(JNIEnv* env, jobject /* this */, jboolean enable) {
    if (engine) engine->routeMidiToLearnEngine(enable);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_startMidiLearn(JNIEnv* env, jobject /* this */, jstring targetParamId) {
    if (engine) {
        const char *paramStr = env->GetStringUTFChars(targetParamId, 0);
        engine->startMidiLearn(paramStr);
        env->ReleaseStringUTFChars(targetParamId, paramStr);
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_clearMidiMappings(JNIEnv* env, jobject /* this */) {
    if (engine) engine->clearMidiMappings();
}

// Performance Settings Config
extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setAudioApi(JNIEnv* env, jobject /* this */, jint api) {
    if (engine) engine->setAudioApi(api);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setInputDeviceId(JNIEnv* env, jobject /* this */, jint id) {
    if (engine) engine->setInputDeviceId(id);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setOutputDeviceId(JNIEnv* env, jobject /* this */, jint id) {
    if (engine) engine->setOutputDeviceId(id);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setSampleRate(JNIEnv* env, jobject /* this */, jint rate) {
    if (engine) engine->setSampleRate(rate);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setBufferSize(JNIEnv* env, jobject /* this */, jint size) {
    if (engine) {
        engine->setBufferSize(size);
        engine->restart();
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setPolyphonyLimit(JNIEnv* env, jobject /* this */, jint limit) {
    if (engine) engine->setPolyphonyLimit(limit);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setSmartVoiceSleeping(JNIEnv* env, jobject /* this */, jboolean enable) {
    if (engine) engine->setSmartVoiceSleeping(enable);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setDspQuality(JNIEnv* env, jobject /* this */, jint quality) {
    if (engine) engine->setDspQuality(quality);
}

extern "C" JNIEXPORT jint JNICALL
Java_com_example_audio_NativeAudioEngine_getUnderruns(JNIEnv* env, jobject /* this */) {
    return engine ? engine->getUnderruns() : 0;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_example_audio_NativeAudioEngine_getSpikeCount(JNIEnv* env, jobject /* this */) {
    return engine ? engine->getSpikeCount() : 0;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_example_audio_NativeAudioEngine_getInputDeviceId(JNIEnv* env, jobject /* this */) {
    return engine ? engine->getInputDeviceId() : 0;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_example_audio_NativeAudioEngine_getOutputDeviceId(JNIEnv* env, jobject /* this */) {
    return engine ? engine->getOutputDeviceId() : 0;
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_restart(JNIEnv* env, jobject /* this */) {
    if (engine) engine->restart();
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setLatencyMode(JNIEnv* env, jobject /* this */, jint mode) {
    if (engine) {
        engine->setLatencyMode(mode);
        engine->restart();
    }
}
