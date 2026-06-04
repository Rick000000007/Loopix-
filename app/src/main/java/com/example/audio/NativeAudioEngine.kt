package com.example.audio

object NativeAudioEngine {
    var isNativeLoaded = false
    
    val exportProgress = kotlinx.coroutines.flow.MutableStateFlow(0f)
    val isExporting = kotlinx.coroutines.flow.MutableStateFlow(false)

    val trackLevels = kotlinx.coroutines.flow.MutableStateFlow<Map<Int, Pair<Float, Float>>>(emptyMap())
    val masterLevels = kotlinx.coroutines.flow.MutableStateFlow(Pair(0f, 0f))
    val masterClip = kotlinx.coroutines.flow.MutableStateFlow(false)

    fun pollLevels() {
        if (!isNativeLoaded) return
        val raw = getTrackLevels()
        if (raw.size >= 2) {
            masterLevels.value = Pair(raw[0], raw[1])
        }
        if (getAndClearMasterClip()) {
            masterClip.value = true
        }
        if (raw.size > 2) {
            val map = mutableMapOf<Int, Pair<Float, Float>>()
            for (i in 2 until raw.size step 3) {
                val trackId = raw[i].toInt()
                val l = raw.getOrNull(i+1) ?: 0f
                val r = raw.getOrNull(i+2) ?: 0f
                map[trackId] = Pair(l, r)
            }
            trackLevels.value = map
        }
    }

    @JvmStatic
    fun onExportProgress(progress: Float) {
        exportProgress.value = progress
    }

    init {
        try {
            System.loadLibrary("loopix")
            isNativeLoaded = true
        } catch(e: UnsatisfiedLinkError) {
            e.printStackTrace()
            isNativeLoaded = false
        } catch(e: Exception) {
            e.printStackTrace()
            isNativeLoaded = false
        }
    }

    // High Level Wrappers to intercept audio triggers
    @Synchronized
    fun startEngine() {
        if (isNativeLoaded) nativeStartEngine()
    }

    @Synchronized
    fun stopEngine() {
        if (isNativeLoaded) nativeStopEngine()
    }

    fun syncSynthToNative(trackId: Int, synth: com.example.plugins.synths.novasynth.NovaSynth) {
        val cutoff = synth.getParameterValue("cutoff")
        val resonance = synth.getParameterValue("resonance")
        val attack = synth.getParameterValue("attack")
        val decay = synth.getParameterValue("decay")
        val sustain = synth.getParameterValue("sustain")
        val release = synth.getParameterValue("release")
        val waveA = synth.getParameterValue("osc_a_wave").toInt()
        val waveB = synth.getParameterValue("osc_b_wave").toInt()
        val volA = synth.getParameterValue("osc_a_vol")
        val volB = synth.getParameterValue("osc_b_vol")
        val detuneA = synth.getParameterValue("osc_a_detune")
        val detuneB = synth.getParameterValue("osc_b_detune")
        val filterMode = synth.getParameterValue("filter_mode").toInt()

        val lfoRate = synth.getParameterValue("lfo_rate")
        val lfoDepth = synth.getParameterValue("lfo_depth")
        val drive = synth.getParameterValue("drive")

        // FX
        val distMix = synth.getParameterValue("distortion_mix")
        val distDrive = synth.getParameterValue("distortion_drive")
        val chorusMix = synth.getParameterValue("chorus_mix")
        val chorusRate = synth.getParameterValue("chorus_rate")
        val delayMix = synth.getParameterValue("delay_mix")
        val delayFbk = synth.getParameterValue("delay_feedback")
        val reverbMix = synth.getParameterValue("reverb_mix")
        val reverbDecay = synth.getParameterValue("reverb_decay")

        setSynthCutoff(trackId, cutoff)
        setSynthResonance(trackId, resonance)
        
        synth.parameters["filter2_on"]?.value?.let { setSynthFilter2Enable(trackId, it > 0.5f) }
        synth.parameters["filter2_mode"]?.value?.let { setSynthFilter2Mode(trackId, it.toInt()) }
        synth.parameters["filter2_cutoff"]?.value?.let { setSynthFilter2Cutoff(trackId, it) }
        synth.parameters["filter2_res"]?.value?.let { setSynthFilter2Resonance(trackId, it) }
        synth.parameters["filter2_drive"]?.value?.let { setSynthFilter2Drive(trackId, it) }
        synth.parameters["filter_routing"]?.value?.let { setSynthFilterRouting(trackId, it.toInt()) }
        synth.parameters["filter_blend"]?.value?.let { setSynthFilterBlend(trackId, it) }

        setSynthAttack(trackId, attack)
        setSynthDecay(trackId, decay)
        setSynthSustain(trackId, sustain)
        setSynthRelease(trackId, release)
        setSynthWaveform(trackId, waveA)
        setSynthOscBWaveform(trackId, waveB)
        setSynthOscAMix(trackId, volA)
        setSynthOscBMix(trackId, volB)
        setSynthOscADetune(trackId, detuneA)
        setSynthOscBDetune(trackId, detuneB)
        setSynthFilterMode(trackId, filterMode)

        setSynthNoiseMix(trackId, 0f) 

        setSynthLfoRate(trackId, lfoRate)
        setSynthLfoDepth(trackId, lfoDepth)
        setSynthDrive(trackId, (drive - 1f) / 4f) // map 1..5 to 0..1
        
        // Push FX Routing
        for (i in 0..15) {
            synth.parameters["fx_order_$i"]?.value?.let {
                setSynthStudioFxOrder(trackId, i, it.toInt())
            }
        }
        
        // Push newly mapped specific FX parameters. We still call nativeSetSynthFX for legacy, 
        // but we overwrite / update via new API:
        nativeClearMacroRoutes(trackId)
        for (i in 0 until 8) {
            val mv = synth.getParameterValue("macro_${i+1}")
            nativeSetSynthMacro(trackId, i, mv)
            
            synth.macroRoutes[i].forEach { route ->
                val destId = com.example.plugins.synths.novasynth.dsp.macroDestinationMap[route.destParam.lowercase()] ?: 0
                if (destId > 0) {
                    val param = synth.parameters[route.destParam]
                    if (param != null) {
                        val amountRange = (param.maxVal - param.minVal) * route.amount
                        val destMin = param.value
                        val destMax = param.value + amountRange
                        nativeAddMacroRoute(trackId, i, destId, destMin, destMax, 0)
                    }
                }
            }
        }
        nativeSetSynthFX(trackId, distMix, distDrive, chorusMix, chorusRate, delayMix, delayFbk, reverbMix, reverbDecay)

        setSynthStudioFxParam(trackId, 2, 1, synth.getParameterValue("chorus_depth")) // chorus depth
        
        setSynthStudioFxParam(trackId, 5, 0, synth.getParameterValue("phaser_mix"))
        setSynthStudioFxParam(trackId, 5, 1, synth.getParameterValue("phaser_rate"))
        setSynthStudioFxParam(trackId, 5, 2, synth.getParameterValue("phaser_depth"))
        setSynthStudioFxParam(trackId, 5, 3, synth.getParameterValue("phaser_feedback"))

        setSynthStudioFxParam(trackId, 6, 0, synth.getParameterValue("flanger_mix"))
        setSynthStudioFxParam(trackId, 6, 1, synth.getParameterValue("flanger_rate"))
        setSynthStudioFxParam(trackId, 6, 2, synth.getParameterValue("flanger_depth"))
        setSynthStudioFxParam(trackId, 6, 3, synth.getParameterValue("flanger_feedback"))

        setSynthStudioFxParam(trackId, 7, 0, synth.getParameterValue("widener_width"))
        setSynthStudioFxParam(trackId, 7, 1, synth.getParameterValue("widener_mid"))
        setSynthStudioFxParam(trackId, 7, 2, synth.getParameterValue("widener_side"))

        setSynthStudioFxParam(trackId, 8, 0, synth.getParameterValue("eq_mix"))
        setSynthStudioFxParam(trackId, 8, 1, synth.getParameterValue("eq_low"))
        setSynthStudioFxParam(trackId, 8, 2, synth.getParameterValue("eq_mid"))
        setSynthStudioFxParam(trackId, 8, 3, synth.getParameterValue("eq_high"))

        setSynthStudioFxParam(trackId, 9, 0, synth.getParameterValue("comp_threshold"))
        setSynthStudioFxParam(trackId, 9, 1, synth.getParameterValue("comp_ratio"))
        setSynthStudioFxParam(trackId, 9, 2, synth.getParameterValue("comp_attack"))
        setSynthStudioFxParam(trackId, 9, 3, synth.getParameterValue("comp_release"))

        setSynthStudioFxParam(trackId, 10, 0, synth.getParameterValue("tape_drive"))

        setSynthStudioFxParam(trackId, 11, 0, synth.getParameterValue("bitcrush_mix"))
        setSynthStudioFxParam(trackId, 11, 1, synth.getParameterValue("bitcrush_depth"))
        setSynthStudioFxParam(trackId, 11, 2, synth.getParameterValue("bitcrush_rate"))

        setSynthStudioFxParam(trackId, 12, 0, synth.getParameterValue("ringmod_mix"))
        setSynthStudioFxParam(trackId, 12, 1, synth.getParameterValue("ringmod_freq"))
        setSynthStudioFxParam(trackId, 12, 2, synth.getParameterValue("ringmod_depth"))

        setSynthStudioFxParam(trackId, 13, 0, synth.getParameterValue("filterfx_mix"))
        setSynthStudioFxParam(trackId, 13, 1, synth.getParameterValue("filterfx_cutoff"))
        setSynthStudioFxParam(trackId, 13, 2, synth.getParameterValue("filterfx_res"))
    }

    fun noteOn(trackId: Int, note: Int, velocity: Float) {
        nativeNoteOn(trackId, note, velocity)
        com.example.arrangement.ArrangementEngine.instance?.recordNoteOn(note, velocity)
    }

    fun noteOff(trackId: Int, note: Int) {
        nativeNoteOff(trackId, note)
        com.example.arrangement.ArrangementEngine.instance?.recordNoteOff(note)
    }

    fun setSynthWaveform(trackId: Int, waveform: Int) {
        if (isNativeLoaded) nativeSetSynthWaveform(trackId, waveform)
    }

    fun setSynthOscBWaveform(trackId: Int, waveform: Int) {
        if (isNativeLoaded) nativeSetSynthOscBWaveform(trackId, waveform)
    }

    fun setSynthOscAMix(trackId: Int, mix: Float) {
        if (isNativeLoaded) nativeSetSynthOscAMix(trackId, mix)
    }

    fun setSynthOscBMix(trackId: Int, mix: Float) {
        if (isNativeLoaded) nativeSetSynthOscBMix(trackId, mix)
    }

    fun setSynthOscADetune(trackId: Int, detune: Float) {
        if (isNativeLoaded) nativeSetSynthOscADetune(trackId, detune)
    }

    fun setSynthOscBDetune(trackId: Int, detune: Float) {
        if (isNativeLoaded) nativeSetSynthOscBDetune(trackId, detune)
    }

    fun setSynthNoiseMix(trackId: Int, mix: Float) {
        if (isNativeLoaded) nativeSetSynthNoiseMix(trackId, mix)
    }

    fun setSynthNoiseType(trackId: Int, type: Int) {
        if (isNativeLoaded) nativeSetSynthNoiseType(trackId, type)
    }

    fun setSynthNoiseTone(trackId: Int, tone: Float) {
        if (isNativeLoaded) nativeSetSynthNoiseTone(trackId, tone)
    }

    fun setSynthNoiseStereo(trackId: Int, stereo: Float) {
        if (isNativeLoaded) nativeSetSynthNoiseStereo(trackId, stereo)
    }

    fun setSynthSubMix(trackId: Int, mix: Float) {
        if (isNativeLoaded) nativeSetSynthSubMix(trackId, mix)
    }

    fun setSynthSubWaveform(trackId: Int, waveform: Int) {
        if (isNativeLoaded) nativeSetSynthSubWaveform(trackId, waveform)
    }

    fun setSynthSubOctave(trackId: Int, octave: Int) {
        if (isNativeLoaded) nativeSetSynthSubOctave(trackId, octave)
    }

    fun setSynthMsegParam(trackId: Int, envIndex: Int, stageIndex: Int, paramType: Int, value: Float) {
        if (isNativeLoaded) nativeSetSynthMsegParam(trackId, envIndex, stageIndex, paramType, value)
    }

    fun setSynthFilterMode(trackId: Int, mode: Int) {
        if (isNativeLoaded) nativeSetSynthFilterMode(trackId, mode)
    }

    fun setSynthCutoff(trackId: Int, cutoff: Float) {
        nativeSetSynthCutoff(trackId, cutoff)
    }

    fun setSynthResonance(trackId: Int, resonance: Float) {
        nativeSetSynthResonance(trackId, resonance)
    }

    fun setSynthLfoRate(trackId: Int, rate: Float) {
        nativeSetSynthLfoRate(trackId, rate)
    }

    fun setSynthLfoParam(trackId: Int, lfoIndex: Int, paramIndex: Int, value: Float) {
        nativeSetSynthLfoParam(trackId, lfoIndex, paramIndex, value)
    }

    fun setSynthLfoDepth(trackId: Int, depth: Float) {
        nativeSetSynthLfoDepth(trackId, depth)
    }

    fun setSynthAttack(trackId: Int, attack: Float) {
        nativeSetSynthAttack(trackId, attack)
    }

    fun setSynthDecay(trackId: Int, decay: Float) {
        nativeSetSynthDecay(trackId, decay)
    }

    fun setSynthSustain(trackId: Int, sustain: Float) {
        nativeSetSynthSustain(trackId, sustain)
    }

    fun setSynthRelease(trackId: Int, release: Float) {
        nativeSetSynthRelease(trackId, release)
    }

    fun setSynthUnisonDetune(trackId: Int, detune: Float) {
        nativeSetSynthUnisonDetune(trackId, detune)
    }

    fun setSynthStudioFxParam(trackId: Int, fxId: Int, paramIndex: Int, value: Float) {
        if (isNativeLoaded) nativeSetSynthStudioFxParam(trackId, fxId, paramIndex, value)
    }

    fun setSynthStudioFxOrder(trackId: Int, slot: Int, fxId: Int) {
        if (isNativeLoaded) nativeSetSynthStudioFxOrder(trackId, slot, fxId)
    }

    fun setSynthFX(trackId: Int, distMix: Float, distDrive: Float, chorusMix: Float, chorusRate: Float, delayMix: Float, delayFbk: Float, reverbMix: Float, reverbDecay: Float) {
        nativeSetSynthFX(trackId, distMix, distDrive, chorusMix, chorusRate, delayMix, delayFbk, reverbMix, reverbDecay)
    }

    fun setSynthModRoute(trackId: Int, routeId: Int, source: Int, dest: Int, amount: Float, enabled: Boolean, bipolar: Boolean) {
        nativeSetSynthModRoute(trackId, routeId, source, dest, amount, enabled, bipolar)
    }

    fun addSynthToTrack(trackId: Int, pluginConfigId: Int): Int {
        val pluginId = if (isNativeLoaded) nativeAddSynthToTrack(trackId, pluginConfigId) else -1
        return pluginId
    }

    // Lower Level Native Private Implementations
    private external fun nativeStartEngine()
    private external fun nativeStopEngine()

    external fun enableAudioInput(): Boolean

    external fun getLatency(): Double // Mocked natively if missing? No.

    external fun getCpuLoad(): Float
    external fun getSampleRate(): Int
    external fun getAudioApi(): Int
    external fun isMmap(): Boolean
    external fun getBufferSizeInFrames(): Int
    external fun getUnderruns(): Int
    external fun getSpikeCount(): Int
    external fun setLatencyMode(mode: Int)

    external fun createTrack(trackId: Int)
    external fun removeTrack(trackId: Int)
    external fun setTrackVolume(trackId: Int, volume: Float)
    external fun setMasterVolume(volume: Float)
    external fun setMasterMute(mute: Boolean)
    external fun setMasterMono(mono: Boolean)
    external fun getMasterPeakLeft(): Float
    external fun getMasterPeakRight(): Float
    external fun getAndClearMasterClip(): Boolean
    external fun setTrackPan(trackId: Int, pan: Float)
    external fun muteTrack(trackId: Int, mute: Boolean)

    // Routing APIs
    external fun setTrackType(trackId: Int, type: Int)
    external fun setOutputTarget(trackId: Int, targetId: Int)
    external fun addSend(trackId: Int, targetId: Int)
    external fun addSidechainSend(trackId: Int, targetId: Int)
    external fun removeSend(trackId: Int, targetId: Int)
    external fun setSendLevel(trackId: Int, targetId: Int, level: Float)

    private external fun nativeNoteOn(trackId: Int, note: Int, velocity: Float)
    private external fun nativeNoteOff(trackId: Int, note: Int)

    private external fun nativeSetSynthWaveform(trackId: Int, waveform: Int)
    private external fun nativeSetSynthOscBWaveform(trackId: Int, waveform: Int)
    private external fun nativeSetSynthOscAMix(trackId: Int, mix: Float)
    private external fun nativeSetSynthOscBMix(trackId: Int, mix: Float)
    private external fun nativeSetSynthOscADetune(trackId: Int, detune: Float)
    private external fun nativeSetSynthOscBDetune(trackId: Int, detune: Float)
    private external fun nativeSetSynthNoiseMix(trackId: Int, mix: Float)
    private external fun nativeSetSynthNoiseType(trackId: Int, type: Int)
    private external fun nativeSetSynthNoiseTone(trackId: Int, tone: Float)
    private external fun nativeSetSynthNoiseStereo(trackId: Int, stereo: Float)
    private external fun nativeSetSynthSubMix(trackId: Int, mix: Float)
    private external fun nativeSetSynthSubWaveform(trackId: Int, waveform: Int)
    private external fun nativeSetSynthSubOctave(trackId: Int, octave: Int)
    external fun nativeSetSynthMsegParam(trackId: Int, envIndex: Int, stageIndex: Int, paramType: Int, value: Float)
    private external fun nativeSetSynthFilterMode(trackId: Int, mode: Int)
    
    private external fun nativeSetSynthCutoff(trackId: Int, cutoff: Float)
    private external fun nativeSetSynthResonance(trackId: Int, resonance: Float)

    external fun setSynthFilter2Enable(trackId: Int, enable: Boolean)
    external fun setSynthFilter2Mode(trackId: Int, mode: Int)
    external fun setSynthFilter2Cutoff(trackId: Int, cutoff: Float)
    external fun setSynthFilter2Resonance(trackId: Int, resonance: Float)
    external fun setSynthFilter2Drive(trackId: Int, drive: Float)
    external fun setSynthFilterRouting(trackId: Int, routing: Int)
    external fun setSynthFilterBlend(trackId: Int, blend: Float)

    private external fun nativeSetSynthLfoRate(trackId: Int, rate: Float)
    private external fun nativeSetSynthLfoParam(trackId: Int, lfoIndex: Int, paramIndex: Int, value: Float)
    private external fun nativeSetSynthLfoDepth(trackId: Int, depth: Float)
    private external fun nativeSetSynthAttack(trackId: Int, attack: Float)
    private external fun nativeSetSynthDecay(trackId: Int, decay: Float)
    private external fun nativeSetSynthSustain(trackId: Int, sustain: Float)
    private external fun nativeSetSynthRelease(trackId: Int, release: Float)
    private external fun nativeSetSynthUnisonDetune(trackId: Int, detune: Float)
    
    private external fun nativeSetSynthStudioFxParam(trackId: Int, fxId: Int, paramIndex: Int, value: Float)
    private external fun nativeSetSynthStudioFxOrder(trackId: Int, slot: Int, fxId: Int)
    
    private external fun nativeSetSynthFX(trackId: Int, distMix: Float, distDrive: Float, chorusMix: Float, chorusRate: Float, delayMix: Float, delayFbk: Float, reverbMix: Float, reverbDecay: Float)
    private external fun nativeSetSynthModRoute(trackId: Int, routeId: Int, source: Int, dest: Int, amount: Float, enabled: Boolean, bipolar: Boolean)
    external fun nativeSetSynthMacro(trackId: Int, macroIndex: Int, value: Float)
    external fun nativeAddMacroRoute(trackId: Int, macroIndex: Int, dest: Int, minVal: Float, maxVal: Float, curveType: Int)
    external fun nativeClearMacroRoutes(trackId: Int)
    external fun setSynthUnisonSpread(trackId: Int, spread: Float)
    external fun setSynthWavetablePos(trackId: Int, pos: Float) // keep for backwards compatibility if needed
    
    external fun setSynthOscAWavetable(trackId: Int, tableIndex: Int)
    external fun setSynthOscAWtPos(trackId: Int, pos: Float)
    external fun setSynthOscAWtMorph(trackId: Int, morph: Float)
    external fun setSynthOscAWarpType(trackId: Int, type: Int)
    external fun setSynthOscAWarp(trackId: Int, warp: Float)

    external fun setSynthOscBWavetable(trackId: Int, tableIndex: Int)
    external fun setSynthOscBWtPos(trackId: Int, pos: Float)
    external fun setSynthOscBWtMorph(trackId: Int, morph: Float)
    external fun setSynthOscBWarpType(trackId: Int, type: Int)
    external fun setSynthOscBWarp(trackId: Int, warp: Float)
    external fun setSynthDrive(trackId: Int, drive: Float)
    external fun setSynthGlideTime(trackId: Int, glide: Float)
    external fun setSynthExtensionParam(trackId: Int, paramIndex: Int, value: Float)
    external fun getSynthVisualState(trackId: Int): FloatArray?

    external fun addReverbToTrack(trackId: Int)
    external fun addDelayToTrack(trackId: Int)
    external fun addEqToTrack(trackId: Int)
    external fun addDistortionToTrack(trackId: Int)
    external fun setFxParameter(trackId: Int, fxIndex: Int, paramIndex: Int, value: Float)
    external fun getFxParameter(trackId: Int, fxIndex: Int, paramIndex: Int): Float

    // Modular Hosting
    private external fun nativeAddSynthToTrack(trackId: Int, pluginConfigId: Int): Int
    external fun addFxToTrack(trackId: Int, pluginConfigId: Int): Int
    external fun addFxToTrackWithRouting(trackId: Int, pluginConfigId: Int, routingType: Int): Int
    external fun addMidiFxToTrack(trackId: Int, pluginConfigId: Int): Int
    external fun removePlugin(trackId: Int, pluginId: Int)
    external fun reorderPlugin(trackId: Int, pluginId: Int, newIndex: Int)
    external fun setPluginBypass(trackId: Int, pluginId: Int, bypassed: Boolean)

    // Audio Editing
    external fun splitRegion(trackId: Int, regionIndex: Int, splitBeat: Double): Boolean
    external fun setRegionSlipOffset(trackId: Int, regionIndex: Int, offsetBeats: Double)
    external fun setRegionClipGain(trackId: Int, regionIndex: Int, gain: Float)
    external fun addRegionWarpMarker(trackId: Int, regionIndex: Int, sourceBeat: Double, targetBeat: Double)
    external fun applyCrossfade(trackId: Int, regionIndexLeft: Int, regionIndexRight: Int, overlapBeats: Double)

    // Vocal Production API
    external fun analyzeVocalPitch(trackId: Int, regionIndex: Int)
    external fun setVocalPitchCorrection(trackId: Int, regionIndex: Int, noteIndex: Int, correctedPitch: Float, drift: Float, vibrato: Float, formant: Float)
    external fun alignVocalRegion(targetTrackId: Int, targetRegionIndex: Int, refTrackId: Int, refRegionIndex: Int)
    external fun snapVocalToScale(trackId: Int, regionIndex: Int, scaleType: Int, keyRoot: Int)

    // Transport API
    external fun play()
    external fun stopPlayback()
    external fun pause()
    external fun setBpm(bpm: Double)
    external fun seekToBeat(beat: Double)
    external fun setTransportLooping(loop: Boolean)
    external fun setTransportLoopPoints(startBeat: Double, endBeat: Double)
    external fun setTimeSignature(numerator: Int, denominator: Int)
    external fun setMetronomeEnabled(enabled: Boolean)
    external fun setMetronomeVolume(volume: Float)
    external fun setMetronomeSoundType(type: Int)
    external fun setMetronomePlayDuringPlayback(play: Boolean)
    external fun setMetronomePlayDuringRecording(play: Boolean)
    external fun setMetronomeLatencyCompensation(ms: Float)
    external fun startCountIn(bars: Int)
    external fun createTestSequence()
    external fun clearClips()
    external fun beginClipSync()
    external fun commitClipSync()
    external fun addMidiClip(trackId: Int, startBeat: Double, endBeat: Double, notesData: FloatArray)
    external fun addAudioClip(trackId: Int, path: String, fd: Int = -1, startBeat: Double, durationBeats: Double, sourceStartBeat: Double, fadeInBeats: Double, fadeOutBeats: Double)
    external fun getPlayheadPosition(): Double
    external fun getTrackLevels(): FloatArray
    external fun getMasteringAnalysis(): FloatArray
    external fun getPluginAnalysis(trackId: Int, fxIndex: Int, isOutput: Boolean): FloatArray
    external fun getTrackAnalysis(trackId: Int): FloatArray
    external fun updateMasteringPreset(limiterCeiling: Float, eqLow: Float, eqHigh: Float, stereoWidth: Float, saturation: Float)
    
    // MIDI Hardware API
    external fun onMidiMessage(deviceId: Int, cableId: Int, data: ByteArray, length: Int, timestampNs: Long)
    external fun connectMidiDeviceToTrack(deviceId: Int, trackId: Int)
    external fun disconnectMidiDeviceFromTrack(deviceId: Int, trackId: Int)
    external fun setMidiClockExternalSync(enable: Boolean)
    external fun routeMidiToLearnEngine(enable: Boolean)
    external fun startMidiLearn(targetParamId: String)
    external fun clearMidiMappings()

    // Sampler Engine API
    external fun loadSample(trackId: Int, path: String, fd: Int = -1)
    external fun triggerSample(trackId: Int, pitchOffset: Float, velocity: Float)
    external fun setSamplePitch(trackId: Int, pitch: Float)
    external fun setLoopMode(trackId: Int, loop: Boolean)
    external fun setTimestretch(trackId: Int, enabled: Boolean, ratio: Float)
    external fun setDrumChopMode(trackId: Int, enabled: Boolean)

    // Automation Engine API
    external fun setAutomationPoint(trackId: Int, paramTarget: Int, beatPos: Double, value: Float, tension: Float)
    external fun removeAutomationPoint(trackId: Int, paramTarget: Int, beatPos: Double)
    external fun bindAutomation(trackId: Int, paramTarget: Int, pluginId: Int)
    external fun enableAutomationRecording(trackId: Int, paramTarget: Int, enable: Boolean)
    
    // Live Recording API
    external fun startRecording(path: String): Boolean
    external fun stopRecording()
    external fun armTrack(trackId: Int, armed: Boolean)
    external fun enableMonitoring(trackId: Int, monitor: Boolean)
    
    // Export Engine API
    external fun setExportConfig(sampleRate: Int, bitDepth: Int, quality: Int)
    external fun setAudioApi(api: Int)
    external fun setInputDeviceId(id: Int)
    external fun setOutputDeviceId(id: Int)
    external fun setSampleRate(rate: Int)
    external fun getInputDeviceId(): Int
    external fun getOutputDeviceId(): Int
    external fun restart()
    external fun setBufferSize(size: Int)
    external fun setPolyphonyLimit(limit: Int)
    external fun setSmartVoiceSleeping(enable: Boolean)
    external fun setDspQuality(quality: Int)

    external fun renderOffline(path: String, startBeat: Double, endBeat: Double, format: Int): Boolean
    external fun exportMidiFile(path: String, bpm: Double): Boolean
    
    // Performance Engine API
    external fun setQuantization(beats: Double)
    external fun launchClip(trackId: Int, clipId: Int)
    external fun stopTrack(trackId: Int)
    external fun stopAllClips()
    external fun addPerformanceMidiClip(clipId: Int, trackId: Int, lengthBeats: Double, notesData: FloatArray)
    
    // Live XY Pad
    external fun setPerformanceXY(x: Float, y: Float)
}
