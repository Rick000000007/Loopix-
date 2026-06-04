package com.example.plugins.synths.novasynth

import com.example.plugins.synths.novasynth.fx.ChorusFX
import com.example.plugins.synths.novasynth.fx.DelayFX
import com.example.plugins.synths.novasynth.fx.DistortionFX
import com.example.plugins.synths.novasynth.fx.ReverbFX
import com.example.plugins.synths.novasynth.modulation.LFO
import com.example.plugins.synths.novasynth.modulation.ModMatrix
import com.example.plugins.synths.novasynth.presets.PresetManager
import com.example.plugins.synths.novasynth.presets.SynthPreset

class NovaSynth {
    val sampleRate = 44100.0f
    var trackId: Int = -1
    var activePresetName: String = "Factory Init"
    
    // Core parameters mapping
    val parameters = HashMap<String, PluginParameter>().apply {
        put("osc_a_wave", PluginParameter("Osc A Wave", 0f, 6f, 1f, isInt = true))
        put("osc_b_wave", PluginParameter("Osc B Wave", 0f, 6f, 1f, isInt = true))
        put("osc_a_detune", PluginParameter("Osc A Detune", -100f, 100f, 0f))
        put("osc_b_detune", PluginParameter("Osc B Detune", -100f, 100f, 5f))
        put("osc_a_vol", PluginParameter("Osc A Vol", 0f, 1f, 0.8f))
        put("osc_b_vol", PluginParameter("Osc B Vol", 0f, 1f, 0.0f))
        
        // Wavetable Extensions
        put("osc_a_wt_idx", PluginParameter("Osc A WT Index", 0f, 5f, 0f, isInt = true))
        put("osc_a_wt_pos", PluginParameter("Osc A WT Pos", 0f, 1f, 0f))
        put("osc_a_wt_morph", PluginParameter("Osc A WT Morph", 0f, 1f, 1f))
        put("osc_a_warp_type", PluginParameter("Osc A Warp Type", 0f, 4f, 0f, isInt = true))
        put("osc_a_warp", PluginParameter("Osc A Warp Amt", 0f, 1f, 0f))

        put("osc_b_wt_idx", PluginParameter("Osc B WT Index", 0f, 5f, 0f, isInt = true))
        put("osc_b_wt_pos", PluginParameter("Osc B WT Pos", 0f, 1f, 0f))
        put("osc_b_wt_morph", PluginParameter("Osc B WT Morph", 0f, 1f, 1f))
        put("osc_b_warp_type", PluginParameter("Osc B Warp Type", 0f, 4f, 0f, isInt = true))
        put("osc_b_warp", PluginParameter("Osc B Warp Amt", 0f, 1f, 0f))
        
        put("sub_mix", PluginParameter("Sub Mix", 0f, 1f, 0f))
        put("sub_wave", PluginParameter("Sub Wave", 0f, 3f, 0f, isInt = true))
        put("sub_octave", PluginParameter("Sub Octave", 0f, 2f, 1f, isInt = true))

        put("noise_mix", PluginParameter("Noise Mix", 0f, 1f, 0f))
        put("noise_type", PluginParameter("Noise Type", 0f, 2f, 0f, isInt = true))
        put("noise_tone", PluginParameter("Noise Tone", 0f, 1f, 0.5f))
        put("noise_stereo", PluginParameter("Noise Stereo", 0f, 1f, 0.5f))

        put("cutoff", PluginParameter("Filter Cutoff", 100f, 20000f, 20000f))
        put("resonance", PluginParameter("Filter Resonance", 0f, 0.95f, 0.0f))
        put("filter_mode", PluginParameter("Filter Mode", 0f, 3f, 0f, isInt = true))
        put("drive", PluginParameter("Filter Drive", 1f, 5f, 1f))
        
        // Filter 2 parameters
        put("filter2_on", PluginParameter("Filter 2 Enable", 0f, 1f, 0f, isInt = true))
        put("filter2_cutoff", PluginParameter("Filter 2 Cutoff", 100f, 20000f, 2000f))
        put("filter2_res", PluginParameter("Filter 2 Resonance", 0f, 0.95f, 0.2f))
        put("filter2_mode", PluginParameter("Filter 2 Mode", 0f, 3f, 0f, isInt = true))
        put("filter2_drive", PluginParameter("Filter 2 Drive", 1f, 5f, 1f))
        
        // Routing
        put("filter_routing", PluginParameter("Filter Routing", 0f, 1f, 0f, isInt = true))
        put("filter_blend", PluginParameter("Filter Blend", 0f, 1f, 0.5f))

        put("attack", PluginParameter("Amp Attack", 0.005f, 4.0f, 0.01f))
        put("decay", PluginParameter("Amp Decay", 0.01f, 4.0f, 0.15f))
        put("sustain", PluginParameter("Amp Sustain", 0f, 1f, 1.0f))
        put("release", PluginParameter("Amp Release", 0.01f, 5.0f, 0.3f))

        put("lfo_rate", PluginParameter("LFO Rate", 0.1f, 20f, 2.0f))
        put("lfo_depth", PluginParameter("LFO Depth", 0f, 1f, 0.3f))
        put("lfo_wave", PluginParameter("LFO Wave", 0f, 4f, 0f, isInt = true))
        
        for (i in 0..3) {
            val num = i + 1
            val defRate = if (num == 1) 2.0f else 5.0f
            val defWave = 0f
            put("lfo_${num}_rate", PluginParameter("LFO $num Rate", 0.01f, 100f, defRate))
            put("lfo_${num}_wave", PluginParameter("LFO $num Wave", 0f, 6f, defWave, isInt = true))
            put("lfo_${num}_sync", PluginParameter("LFO $num Sync", 0f, 1f, 0f, isInt = true))
            put("lfo_${num}_sync_rate", PluginParameter("LFO $num Sync Rate", 0f, 8f, 4f, isInt = true))
            put("lfo_${num}_phase", PluginParameter("LFO $num Phase", 0f, 360f, 0f))
            put("lfo_${num}_mode", PluginParameter("LFO $num Retrigger Mode", 0f, 2f, 0f, isInt = true))
            put("lfo_${num}_fade", PluginParameter("LFO $num Fade In", 0f, 5f, 0f))
            put("lfo_${num}_bipolar", PluginParameter("LFO $num Bipolar", 0f, 1f, 1f, isInt = true))
        }

        // Studio FX
        put("distortion_mix", PluginParameter("Distortion Mix", 0f, 1f, 0f))
        put("distortion_drive", PluginParameter("Distortion Drive", 1f, 10f, 2f))
        
        put("chorus_mix", PluginParameter("Chorus Mix", 0f, 1f, 0.0f))
        put("chorus_depth", PluginParameter("Chorus Depth", 0f, 1f, 0.5f))
        put("chorus_rate", PluginParameter("Chorus Rate", 0.1f, 5f, 1f))
        
        put("delay_mix", PluginParameter("Delay Mix", 0f, 1f, 0.0f))
        put("delay_feedback", PluginParameter("Delay Feedback", 0f, 0.95f, 0.4f))
        
        put("reverb_mix", PluginParameter("Reverb Mix", 0f, 1f, 0.0f))
        put("reverb_decay", PluginParameter("Reverb Decay", 0.1f, 5f, 1.5f))

        put("phaser_mix", PluginParameter("Phaser Mix", 0f, 1f, 0f))
        put("phaser_rate", PluginParameter("Phaser Rate", 0.1f, 5f, 0.5f))
        put("phaser_depth", PluginParameter("Phaser Depth", 0f, 1f, 0.7f))
        put("phaser_feedback", PluginParameter("Phaser Feedback", -0.95f, 0.95f, 0.5f))

        put("flanger_mix", PluginParameter("Flanger Mix", 0f, 1f, 0f))
        put("flanger_rate", PluginParameter("Flanger Rate", 0.1f, 5f, 0.3f))
        put("flanger_depth", PluginParameter("Flanger Depth", 0f, 1f, 0.7f))
        put("flanger_feedback", PluginParameter("Flanger Feedback", -0.95f, 0.95f, 0.6f))

        put("widener_width", PluginParameter("Stereo Width", 0f, 2f, 1f))
        put("widener_mid", PluginParameter("Widener Mid", 0f, 2f, 1f))
        put("widener_side", PluginParameter("Widener Side", 0f, 2f, 1f))

        put("eq_mix", PluginParameter("EQ Mix", 0f, 1f, 0f))
        put("eq_low", PluginParameter("EQ Low", -12f, 12f, 0f))
        put("eq_mid", PluginParameter("EQ Mid", -12f, 12f, 0f))
        put("eq_high", PluginParameter("EQ High", -12f, 12f, 0f))

        put("comp_mix", PluginParameter("Comp Mix", 0f, 1f, 0f))
        put("comp_threshold", PluginParameter("Comp Threshold", -60f, 0f, -12f))
        put("comp_ratio", PluginParameter("Comp Ratio", 1f, 20f, 4f))
        put("comp_attack", PluginParameter("Comp Attack", 1f, 100f, 10f))
        put("comp_release", PluginParameter("Comp Release", 10f, 1000f, 100f))

        put("tape_drive", PluginParameter("Tape Drive", 0f, 5f, 1f))

        put("bitcrush_mix", PluginParameter("Bitcrush Mix", 0f, 1f, 0f))
        put("bitcrush_depth", PluginParameter("Bitcrush Depth", 2f, 16f, 16f))
        put("bitcrush_rate", PluginParameter("Bitcrush Rate", 1f, 20f, 1f))

        put("ringmod_mix", PluginParameter("Ringmod Mix", 0f, 1f, 0f))
        put("ringmod_freq", PluginParameter("Ringmod Freq", 10f, 2000f, 440f))
        put("ringmod_depth", PluginParameter("Ringmod Depth", 0f, 1f, 1f))

        put("filterfx_mix", PluginParameter("Filter FX Mix", 0f, 1f, 0f))
        put("filterfx_cutoff", PluginParameter("Filter FX Cutoff", 100f, 20000f, 2000f))
        put("filterfx_res", PluginParameter("Filter FX Resonance", 0f, 1f, 0.2f))

        // FX Routing (0=None, 1=Dist, 2=Chorus, etc)
        for(i in 0..15) {
            val defVal = when(i) {
                0 -> 1f // Distortion
                1 -> 2f // Chorus
                2 -> 3f // Delay
                3 -> 4f // Reverb
                else -> 0f
            }
            put("fx_order_$i", PluginParameter("FX Slot $i", 0f, 15f, defVal, isInt = true))
        }

        // ASSIGNABLE MACRO CONTROLS
        put("macro_1", PluginParameter("Macro 1", 0f, 1f, 0f))
        put("macro_2", PluginParameter("Macro 2", 0f, 1f, 0f))
        put("macro_3", PluginParameter("Macro 3", 0f, 1f, 0f))
        put("macro_4", PluginParameter("Macro 4", 0f, 1f, 0f))
        put("macro_5", PluginParameter("Macro 5", 0f, 1f, 0f))
        put("macro_6", PluginParameter("Macro 6", 0f, 1f, 0f))
        put("macro_7", PluginParameter("Macro 7", 0f, 1f, 0f))
        put("macro_8", PluginParameter("Macro 8", 0f, 1f, 0f))
    }

    val presetManager = PresetManager()
    val modMatrix = com.example.plugins.synths.novasynth.modulation.ModMatrix()

    var pitchBend: Float = 0f // -1f .. +1f
    var modWheel: Float = 0f  // 0f .. 1f
    var aftertouch: Float = 0f // 0f .. 1f

    // Assignable Macro routing lists (1 list per Macro knob 1..8)
    val macroRoutes = Array(8) { ArrayList<MacroRoute>() }

    data class MacroRoute(
        var destParam: String,
        var amount: Float
    )

    // Morph foundations
    var morphSourceParams = HashMap<String, Float>()

    fun captureMorphSourceState() {
        parameters.forEach { (k, p) ->
            morphSourceParams[k] = p.value
        }
    }

    fun morphToPreset(target: SynthPreset, ratio: Float) {
        if (morphSourceParams.isEmpty()) {
            captureMorphSourceState()
        }
        target.parameters.forEach { (key, targetVal) ->
            val sourceVal = morphSourceParams[key] ?: parameters[key]?.value ?: 0f
            val param = parameters[key]
            if (param != null) {
                // Linear interpolation foundation
                param.value = sourceVal + (targetVal - sourceVal) * ratio
            }
        }
    }

    fun clearMorphSourceState() {
        morphSourceParams.clear()
    }

    fun randomizePatch(mode: String) {
        val r = java.util.Random()
        when (mode) {
            "Subtle" -> {
                parameters.forEach { (key, param) ->
                    if (key.startsWith("macro_") || key == "filter_mode" || key.contains("wave") || key == "drive") return@forEach
                    val delta = (r.nextFloat() * 2f - 1f) * 0.12f * (param.maxVal - param.minVal)
                    param.value = (param.value + delta).coerceIn(param.minVal, param.maxVal)
                }
            }
            "Aggressive" -> {
                parameters["osc_a_wave"]?.value = r.nextInt(5).toFloat()
                parameters["osc_b_wave"]?.value = r.nextInt(5).toFloat()
                parameters["osc_a_vol"]?.value = 0.2f + r.nextFloat() * 0.6f
                parameters["osc_b_vol"]?.value = r.nextFloat() * 0.7f
                parameters["cutoff"]?.value = 150f + r.nextFloat() * 7500f
                parameters["resonance"]?.value = r.nextFloat() * 0.82f
                parameters["drive"]?.value = 1f + r.nextFloat() * 2.2f
                
                if (r.nextBoolean()) {
                    parameters["attack"]?.value = 0.005f + r.nextFloat() * 0.04f
                    parameters["decay"]?.value = 0.08f + r.nextFloat() * 0.24f
                    parameters["sustain"]?.value = r.nextFloat() * 0.4f
                    parameters["release"]?.value = 0.1f + r.nextFloat() * 0.4f
                } else {
                    parameters["attack"]?.value = 0.12f + r.nextFloat() * 1.6f
                    parameters["decay"]?.value = 0.2f + r.nextFloat() * 1.5f
                    parameters["sustain"]?.value = 0.4f + r.nextFloat() * 0.5f
                    parameters["release"]?.value = 0.25f + r.nextFloat() * 1.8f
                }
                parameters["lfo_rate"]?.value = 0.15f + r.nextFloat() * 9.5f
                parameters["lfo_depth"]?.value = r.nextFloat() * 0.85f
                parameters["lfo_wave"]?.value = r.nextInt(4).toFloat()
            }
            "Modulation Only" -> {
                parameters["lfo_rate"]?.value = 0.1f + r.nextFloat() * 14.0f
                parameters["lfo_depth"]?.value = r.nextFloat() * 0.95f
                parameters["lfo_wave"]?.value = r.nextInt(4).toFloat()
                modMatrix.clear()
                modMatrix.setRoute(ModMatrix.SRC_LFO, ModMatrix.DST_CUTOFF, r.nextFloat() * 1.4f - 0.7f)
                modMatrix.setRoute(ModMatrix.SRC_ENV, ModMatrix.DST_PITCH, r.nextFloat() * 1.0f - 0.5f)
            }
            "FX Only" -> {
                parameters["distortion_mix"]?.value = r.nextFloat() * 0.5f
                parameters["distortion_drive"]?.value = 1f + r.nextFloat() * 4.5f
                parameters["chorus_mix"]?.value = r.nextFloat() * 0.65f
                parameters["chorus_rate"]?.value = 0.12f + r.nextFloat() * 2.8f
                parameters["delay_mix"]?.value = r.nextFloat() * 0.55f
                parameters["delay_feedback"]?.value = r.nextFloat() * 0.82f
                parameters["reverb_mix"]?.value = r.nextFloat() * 0.65f
                parameters["reverb_decay"]?.value = 0.4f + r.nextFloat() * 2.8f
            }
        }
    }

    init {
        // Factory Init is simply the default parameter state.
        // No presets, no routes should be loaded.
    }

    fun resetToFactoryInit() {
        activePresetName = "Factory Init"
        parameters.values.forEach { it.value = it.defaultVal }
        modMatrix.clear()
        for (i in 0 until 8) {
            macroRoutes[i].clear()
        }
    }

    fun loadPreset(preset: SynthPreset) {
        resetToFactoryInit()
        activePresetName = preset.name

        // Apply parameter values
        presetManager.applyPreset(preset, parameters)

        // Clear and rebuild mod routes safely
        modMatrix.clear()
        preset.modRoutes.forEach { route ->
            modMatrix.setRoute(route.source, route.destination, route.amount)
        }

        // Reconstruct macro assignments from preset
        for (i in 0 until 8) {
            macroRoutes[i].clear()
        }
        
        preset.macroRoutes.forEach { route ->
            if (route.macroIndex in 1..8) {
                macroRoutes[route.macroIndex - 1].add(MacroRoute(route.destParam, route.amount))
            }
        }
    }

    fun setParameterNormalized(key: String, norm: Float) {
        parameters[key]?.setNormalized(norm)
    }

    fun getParameterValue(key: String): Float {
        return parameters[key]?.value ?: 0f
    }

    fun getModulatedParameterValue(key: String): Float {
        var base = getParameterValue(key)
        
        // Accumulate realtime macro modulation additions safely
        for (i in 0 until 8) {
            val macroVal = getParameterValue("macro_${i + 1}")
            val routes = macroRoutes[i]
            for (route in routes) {
                if (route.destParam == key) {
                    if (key == "cutoff") {
                        base += macroVal * route.amount * 8000f
                    } else if (key == "osc_a_detune" || key == "osc_b_detune") {
                        base += macroVal * route.amount * 50f
                    } else {
                        base += macroVal * route.amount
                    }
                }
            }
        }

        val p = parameters[key]
        if (p != null) {
            return base.coerceIn(p.minVal, p.maxVal)
        }
        return base
    }

    fun setParameterValueNative(key: String, value: Float) {
        val p = parameters[key] ?: return
        p.value = value.coerceIn(p.minVal, p.maxVal)
        val v = p.value
        
        if (trackId == -1) return
        
        when (key) {
            "macro_1" -> com.example.audio.NativeAudioEngine.nativeSetSynthMacro(trackId, 0, v)
            "macro_2" -> com.example.audio.NativeAudioEngine.nativeSetSynthMacro(trackId, 1, v)
            "macro_3" -> com.example.audio.NativeAudioEngine.nativeSetSynthMacro(trackId, 2, v)
            "macro_4" -> com.example.audio.NativeAudioEngine.nativeSetSynthMacro(trackId, 3, v)
            "macro_5" -> com.example.audio.NativeAudioEngine.nativeSetSynthMacro(trackId, 4, v)
            "macro_6" -> com.example.audio.NativeAudioEngine.nativeSetSynthMacro(trackId, 5, v)
            "macro_7" -> com.example.audio.NativeAudioEngine.nativeSetSynthMacro(trackId, 6, v)
            "macro_8" -> com.example.audio.NativeAudioEngine.nativeSetSynthMacro(trackId, 7, v)
            "cutoff" -> com.example.audio.NativeAudioEngine.setSynthCutoff(trackId, v)
            "resonance" -> com.example.audio.NativeAudioEngine.setSynthResonance(trackId, v)
            "osc_a_vol" -> com.example.audio.NativeAudioEngine.setSynthOscAMix(trackId, v)
            "osc_b_vol" -> com.example.audio.NativeAudioEngine.setSynthOscBMix(trackId, v)
            "osc_a_detune" -> com.example.audio.NativeAudioEngine.setSynthOscADetune(trackId, v)
            "osc_b_detune" -> com.example.audio.NativeAudioEngine.setSynthOscBDetune(trackId, v)
            "distortion_mix", "distortion_drive", "chorus_mix", "chorus_rate", "delay_mix", "delay_feedback", "reverb_mix", "reverb_decay" -> {
                com.example.audio.NativeAudioEngine.setSynthFX(
                    trackId = trackId,
                    distMix = getParameterValue("distortion_mix"),
                    distDrive = getParameterValue("distortion_drive"),
                    chorusMix = getParameterValue("chorus_mix"),
                    chorusRate = getParameterValue("chorus_rate"),
                    delayMix = getParameterValue("delay_mix"),
                    delayFbk = getParameterValue("delay_feedback"),
                    reverbMix = getParameterValue("reverb_mix"),
                    reverbDecay = getParameterValue("reverb_decay")
                )
            }
            "osc_a_wave" -> com.example.audio.NativeAudioEngine.setSynthWaveform(trackId, v.toInt())
            "osc_b_wave" -> com.example.audio.NativeAudioEngine.setSynthOscBWaveform(trackId, v.toInt())
            "sub_mix" -> com.example.audio.NativeAudioEngine.setSynthSubMix(trackId, v)
            "sub_wave" -> com.example.audio.NativeAudioEngine.setSynthSubWaveform(trackId, v.toInt())
            "sub_octave" -> com.example.audio.NativeAudioEngine.setSynthSubOctave(trackId, v.toInt())
            "noise_mix" -> com.example.audio.NativeAudioEngine.setSynthNoiseMix(trackId, v)
            "noise_type" -> com.example.audio.NativeAudioEngine.setSynthNoiseType(trackId, v.toInt())
            "noise_tone" -> com.example.audio.NativeAudioEngine.setSynthNoiseTone(trackId, v)
            "noise_stereo" -> com.example.audio.NativeAudioEngine.setSynthNoiseStereo(trackId, v)
            "filter_mode" -> com.example.audio.NativeAudioEngine.setSynthFilterMode(trackId, v.toInt())
            "drive" -> com.example.audio.NativeAudioEngine.setSynthDrive(trackId, (v - 1f) / 4f)
            "attack" -> com.example.audio.NativeAudioEngine.setSynthAttack(trackId, v)
            "decay" -> com.example.audio.NativeAudioEngine.setSynthDecay(trackId, v)
            "sustain" -> com.example.audio.NativeAudioEngine.setSynthSustain(trackId, v)
            "release" -> com.example.audio.NativeAudioEngine.setSynthRelease(trackId, v)
            else -> syncToNativeEngine()
        }
    }

    fun syncToNativeEngine() {
        if (trackId == -1) return
        com.example.audio.NativeAudioEngine.setSynthWaveform(trackId, getParameterValue("osc_a_wave").toInt())
        com.example.audio.NativeAudioEngine.setSynthOscBWaveform(trackId, getParameterValue("osc_b_wave").toInt())
        com.example.audio.NativeAudioEngine.setSynthOscAMix(trackId, getParameterValue("osc_a_vol"))
        com.example.audio.NativeAudioEngine.setSynthOscBMix(trackId, getParameterValue("osc_b_vol"))
        com.example.audio.NativeAudioEngine.setSynthOscADetune(trackId, getParameterValue("osc_a_detune"))
        com.example.audio.NativeAudioEngine.setSynthOscBDetune(trackId, getParameterValue("osc_b_detune"))
        
        com.example.audio.NativeAudioEngine.setSynthSubMix(trackId, getParameterValue("sub_mix"))
        com.example.audio.NativeAudioEngine.setSynthSubWaveform(trackId, getParameterValue("sub_wave").toInt())
        com.example.audio.NativeAudioEngine.setSynthSubOctave(trackId, getParameterValue("sub_octave").toInt())
        
        com.example.audio.NativeAudioEngine.setSynthNoiseMix(trackId, getParameterValue("noise_mix"))
        com.example.audio.NativeAudioEngine.setSynthNoiseType(trackId, getParameterValue("noise_type").toInt())
        com.example.audio.NativeAudioEngine.setSynthNoiseTone(trackId, getParameterValue("noise_tone"))
        com.example.audio.NativeAudioEngine.setSynthNoiseStereo(trackId, getParameterValue("noise_stereo"))

        com.example.audio.NativeAudioEngine.setSynthFilterMode(trackId, getParameterValue("filter_mode").toInt())
        com.example.audio.NativeAudioEngine.setSynthCutoff(trackId, getParameterValue("cutoff"))
        com.example.audio.NativeAudioEngine.setSynthResonance(trackId, getParameterValue("resonance"))
        com.example.audio.NativeAudioEngine.setSynthDrive(trackId, (getParameterValue("drive") - 1f) / 4f)
        
        com.example.audio.NativeAudioEngine.setSynthFilter2Enable(trackId, getParameterValue("filter2_on") > 0.5f)
        com.example.audio.NativeAudioEngine.setSynthFilter2Mode(trackId, getParameterValue("filter2_mode").toInt())
        com.example.audio.NativeAudioEngine.setSynthFilter2Cutoff(trackId, getParameterValue("filter2_cutoff"))
        com.example.audio.NativeAudioEngine.setSynthFilter2Resonance(trackId, getParameterValue("filter2_res"))
        com.example.audio.NativeAudioEngine.setSynthFilter2Drive(trackId, (getParameterValue("filter2_drive") - 1f) / 4f)
        
        com.example.audio.NativeAudioEngine.setSynthFilterRouting(trackId, getParameterValue("filter_routing").toInt())
        com.example.audio.NativeAudioEngine.setSynthFilterBlend(trackId, getParameterValue("filter_blend"))
        
        com.example.audio.NativeAudioEngine.setSynthAttack(trackId, getParameterValue("attack"))
        com.example.audio.NativeAudioEngine.setSynthDecay(trackId, getParameterValue("decay"))
        com.example.audio.NativeAudioEngine.setSynthSustain(trackId, getParameterValue("sustain"))
        com.example.audio.NativeAudioEngine.setSynthRelease(trackId, getParameterValue("release"))
        
        com.example.audio.NativeAudioEngine.setSynthLfoRate(trackId, getParameterValue("lfo_rate"))
        com.example.audio.NativeAudioEngine.setSynthLfoDepth(trackId, getParameterValue("lfo_depth"))
        
        for (i in 0..3) {
            val num = i + 1
            com.example.audio.NativeAudioEngine.setSynthLfoParam(trackId, i, 0, getParameterValue("lfo_${num}_rate"))
            com.example.audio.NativeAudioEngine.setSynthLfoParam(trackId, i, 1, getParameterValue("lfo_${num}_wave"))
            com.example.audio.NativeAudioEngine.setSynthLfoParam(trackId, i, 2, getParameterValue("lfo_${num}_sync"))
            com.example.audio.NativeAudioEngine.setSynthLfoParam(trackId, i, 3, getParameterValue("lfo_${num}_sync_rate"))
            com.example.audio.NativeAudioEngine.setSynthLfoParam(trackId, i, 4, getParameterValue("lfo_${num}_phase"))
            com.example.audio.NativeAudioEngine.setSynthLfoParam(trackId, i, 5, getParameterValue("lfo_${num}_mode"))
            com.example.audio.NativeAudioEngine.setSynthLfoParam(trackId, i, 6, getParameterValue("lfo_${num}_fade"))
            com.example.audio.NativeAudioEngine.setSynthLfoParam(trackId, i, 7, getParameterValue("lfo_${num}_bipolar"))
        }

        modMatrix.routes.forEachIndexed { index, route ->
            com.example.audio.NativeAudioEngine.setSynthModRoute(
                trackId = trackId,
                routeId = index,
                source = route.source,
                dest = route.destination,
                amount = route.amount,
                enabled = true,
                bipolar = true
            )
        }
        
        // Also clear remaining unused routes (up to 32)
        for (i in modMatrix.routes.size until 32) {
             com.example.audio.NativeAudioEngine.setSynthModRoute(
                trackId = trackId,
                routeId = i,
                source = 0,
                dest = 0,
                amount = 0f,
                enabled = false,
                bipolar = true
            )
        }
        
        com.example.audio.NativeAudioEngine.setSynthFX(
            trackId = trackId,
            distMix = getParameterValue("distortion_mix"),
            distDrive = getParameterValue("distortion_drive"),
            chorusMix = getParameterValue("chorus_mix"),
            chorusRate = getParameterValue("chorus_rate"),
            delayMix = getParameterValue("delay_mix"),
            delayFbk = getParameterValue("delay_feedback"),
            reverbMix = getParameterValue("reverb_mix"),
            reverbDecay = getParameterValue("reverb_decay")
        )
    }

}

