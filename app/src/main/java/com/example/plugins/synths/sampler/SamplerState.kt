package com.example.plugins.synths.sampler

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import java.util.concurrent.ConcurrentHashMap
import com.example.audio.NativeAudioEngine
import com.example.plugins.synths.novasynth.PluginParameter
import com.example.plugins.synths.novasynth.modulation.ModMatrix

class SamplerState(var trackId: Int = -1) {
    var samplePath by mutableStateOf<String?>(null)
    
    // Waveform visualization data
    var cachedWaveform by mutableStateOf<FloatArray?>(null)
    var numFrames by mutableStateOf(0)
    
    // Sampler modes
    var isDrumChopMode by mutableStateOf(false)
    var isTimestretch by mutableStateOf(false)
    var stretchRatio by mutableStateOf(1.0f)
    var loopMode by mutableStateOf(false)
    
    var rootPitch by mutableStateOf(0f)
    
    // Playback state
    var isPlaying by mutableStateOf(false)
    
    // Professional Samplix Parameters
    val parameters = ConcurrentHashMap<String, PluginParameter>().apply {
        // Sample Module
        put("root_key", PluginParameter("Root Key", -48f, 48f, 0f, isInt = true))
        put("tune", PluginParameter("Tune", -24f, 24f, 0f))
        put("fine_tune", PluginParameter("Fine Tune", -100f, 100f, 0f))
        put("gain", PluginParameter("Gain", 0f, 2f, 1f))
        put("start_pos", PluginParameter("Start Pos", 0f, 1f, 0f))
        put("end_pos", PluginParameter("End Pos", 0f, 1f, 1f))
        put("loop_start", PluginParameter("Loop Start", 0f, 1f, 0f))
        put("loop_end", PluginParameter("Loop End", 0f, 1f, 1f))
        
        // Filter Module
        put("cutoff", PluginParameter("Cutoff", 20f, 20000f, 20000f))
        put("resonance", PluginParameter("Resonance", 0f, 1f, 0f))
        put("key_tk", PluginParameter("Key Track", 0f, 1f, 0f))
        put("vel_tk", PluginParameter("Vel Track", 0f, 1f, 0f))
        put("filter_type", PluginParameter("Filter Type", 0f, 3f, 0f, isInt = true)) // LP, HP, BP, Notch
        
        // Filter Envelope
        put("f_attack", PluginParameter("F. Attack", 0.001f, 4f, 0.01f))
        put("f_decay", PluginParameter("F. Decay", 0.01f, 4f, 0.1f))
        put("f_sustain", PluginParameter("F. Sustain", 0f, 1f, 0.5f))
        put("f_release", PluginParameter("F. Release", 0.01f, 5f, 0.3f))
        put("f_env_amt", PluginParameter("F. Env Amt", -1f, 1f, 0.5f))
        
        // Pitch Envelope
        put("p_attack", PluginParameter("P. Attack", 0.001f, 4f, 0.01f))
        put("p_decay", PluginParameter("P. Decay", 0.01f, 4f, 0.1f))
        put("p_sustain", PluginParameter("P. Sustain", 0f, 1f, 0f))
        put("p_release", PluginParameter("P. Release", 0.01f, 5f, 0.3f))
        put("p_env_amt", PluginParameter("P. Env Amt", -24f, 24f, 0f))
        
        // LFO
        put("lfo_rate", PluginParameter("LFO Rate", 0.1f, 20f, 2f))
        put("lfo_depth", PluginParameter("LFO Depth", 0f, 1f, 0.3f))
        put("lfo_fade", PluginParameter("LFO Fade", 0f, 5f, 0f))
        put("lfo_phase", PluginParameter("LFO Phase", 0f, 360f, 0f))
        put("lfo_wave", PluginParameter("LFO Wave", 0f, 4f, 0f, isInt = true))
        put("lfo_dest", PluginParameter("LFO Dest", 0f, 5f, 0f, isInt = true))
        
        // Effects
        put("fx_filter_mix", PluginParameter("Filter Mix", 0f, 1f, 0f))
        put("fx_dist_mix", PluginParameter("Distortion Mix", 0f, 1f, 0f))
        put("fx_dist_drive", PluginParameter("Distortion Drive", 1f, 10f, 2f))
        put("fx_delay_mix", PluginParameter("Delay Mix", 0f, 1f, 0f))
        put("fx_delay_time", PluginParameter("Delay Time", 0.01f, 2f, 0.3f))
        put("fx_delay_fback", PluginParameter("Delay Feedback", 0f, 0.95f, 0.4f))
        put("fx_reverb_mix", PluginParameter("Reverb Mix", 0f, 1f, 0f))
        put("fx_reverb_size", PluginParameter("Reverb Size", 0.1f, 5f, 1.5f))
        put("fx_chorus_mix", PluginParameter("Chorus Mix", 0f, 1f, 0f))
        put("fx_chorus_rate", PluginParameter("Chorus Rate", 0.1f, 5f, 1f))
        
        // Performance
        put("polyphony", PluginParameter("Polyphony", 1f, 64f, 8f, isInt = true))
        put("mono", PluginParameter("Mono", 0f, 1f, 0f, isInt = true))
        put("legato", PluginParameter("Legato", 0f, 1f, 0f, isInt = true))
        put("portamento", PluginParameter("Portamento", 0f, 1f, 0f, isInt = true))
        put("glide_time", PluginParameter("Glide Time", 0f, 1f, 0f))
        put("vel_curve", PluginParameter("Velocity Curve", 0f, 2f, 0f, isInt = true))
    }
    
    val modMatrix = ModMatrix()
    
    fun getParameterValue(paramId: String): Float {
        return parameters[paramId]?.value ?: 0f
    }
    
    fun setParameterValue(paramId: String, value: Float) {
        parameters[paramId]?.value = value
        if (trackId == -1) return
        
        when (paramId) {
            "p_attack" -> NativeAudioEngine.setSynthAttack(trackId, value)
            "p_decay" -> NativeAudioEngine.setSynthDecay(trackId, value)
            "p_sustain" -> NativeAudioEngine.setSynthSustain(trackId, value)
            "p_release" -> NativeAudioEngine.setSynthRelease(trackId, value)
            
            "f_attack" -> NativeAudioEngine.setSynthExtensionParam(trackId, 200, value) // Custom if needed
            "f_decay" -> NativeAudioEngine.setSynthExtensionParam(trackId, 201, value)
            "f_sustain" -> NativeAudioEngine.setSynthExtensionParam(trackId, 202, value)
            "f_release" -> NativeAudioEngine.setSynthExtensionParam(trackId, 203, value)
            
            "tune" -> NativeAudioEngine.setSynthOscADetune(trackId, value)
            "fine_tune" -> NativeAudioEngine.setSynthOscBDetune(trackId, value)
            
            "cutoff" -> NativeAudioEngine.setSynthCutoff(trackId, value)
            "resonance" -> NativeAudioEngine.setSynthResonance(trackId, value)
            "filter_type" -> NativeAudioEngine.setSynthFilterMode(trackId, value.toInt())
            
            "polyphony" -> NativeAudioEngine.setSynthExtensionParam(trackId, 112, value) // mapped earlier
            
            // LFO handling using Simplified global settings
            "lfo_rate" -> NativeAudioEngine.setSynthLfoRate(trackId, value)
            "lfo_depth" -> NativeAudioEngine.setSynthLfoDepth(trackId, value) // We'll keep this as depth
            "lfo_wave" -> NativeAudioEngine.setSynthLfoParam(trackId, 0, 1, value)
            "lfo_dest" -> NativeAudioEngine.setSynthExtensionParam(trackId, 113, value)
            "lfo_fade" -> NativeAudioEngine.setSynthExtensionParam(trackId, 114, value)
            
            // FX 
            "fx_dist_drive" -> NativeAudioEngine.setSynthStudioFxParam(trackId, 1, 0, value)
            "fx_dist_mix" -> NativeAudioEngine.setSynthStudioFxParam(trackId, 1, 1, value)
            
            "fx_chorus_rate" -> NativeAudioEngine.setSynthStudioFxParam(trackId, 2, 0, value)
            "fx_chorus_mix" -> NativeAudioEngine.setSynthStudioFxParam(trackId, 2, 2, value)
            
            "fx_delay_fback" -> NativeAudioEngine.setSynthStudioFxParam(trackId, 3, 1, value)
            "fx_delay_mix" -> NativeAudioEngine.setSynthStudioFxParam(trackId, 3, 2, value)
            
            "fx_reverb_size" -> NativeAudioEngine.setSynthStudioFxParam(trackId, 4, 0, value)
            "fx_reverb_mix" -> NativeAudioEngine.setSynthStudioFxParam(trackId, 4, 1, value)
        }
    }

    fun loadSample(path: String, context: android.content.Context? = null) {
        samplePath = path
        if (trackId != -1) {
            var fd = -1
            if (path.startsWith("content://") && context != null) {
                try {
                    val uri = android.net.Uri.parse(path)
                    val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                    if (pfd != null) fd = pfd.detachFd()
                } catch (e: Exception) { e.printStackTrace() }
            }
            NativeAudioEngine.loadSample(trackId, path, fd)
        }
        updateWaveformAsync(path, context)
    }
    
    private fun updateWaveformAsync(path: String, context: android.content.Context?) {
        Thread {
            try {
                val waveformData = com.example.utils.WaveformGenerator.generateWaveform(context, path, 512)
                if (waveformData != null) {
                    this.cachedWaveform = waveformData.points
                }
            } catch(e: Exception) {
                e.printStackTrace()
            }
        }.start()
    }
    
    fun updateTimestretch(enabled: Boolean, ratio: Float) {
        isTimestretch = enabled
        stretchRatio = ratio
        if (trackId != -1) {
            NativeAudioEngine.setTimestretch(trackId, enabled, ratio)
        }
    }
    
    fun updateDrumChopMode(enabled: Boolean) {
        isDrumChopMode = enabled
        if (trackId != -1) {
            NativeAudioEngine.setDrumChopMode(trackId, enabled)
        }
    }
    
    fun updateLoopMode(enabled: Boolean) {
        loopMode = enabled
        if (trackId != -1) {
            NativeAudioEngine.setLoopMode(trackId, enabled)
        }
    }
    
    fun setPitch(pitch: Float) {
        rootPitch = pitch
        if (trackId != -1) {
            NativeAudioEngine.setSamplePitch(trackId, pitch)
        }
    }
    
    fun triggerPad(velocity: Float = 0.8f) {
        if (trackId != -1) {
            NativeAudioEngine.triggerSample(trackId, rootPitch, velocity)
        }
    }
    
    fun triggerSlice(sliceIndex: Int, velocity: Float = 0.8f) {
        if (trackId != -1) {
            // Slices are triggered via MIDI notes starting from 0 by default? 
            // In processMidi (NoteOn): 
            // if (mChopMode && !mSlices.empty()) { int sliceIdx = event.note % mSlices.size(); }
            // Here, we can spoof a MidiClip or use native API? Actually triggerSample takes pitchOffset.
            // If chop mode is enabled, the backend itself expects MIDI notes to trigger slices. 
            // We can send MIDI direct to track!
            val ns = FloatArray(4)
            ns[0] = NativeAudioEngine.getPlayheadPosition().toFloat() // startBeat
            ns[1] = ns[0] + 0.1f // endBeat
            ns[2] = sliceIndex.toFloat() // pitch acts as slice ID
            ns[3] = velocity // velocity
            NativeAudioEngine.addMidiClip(trackId, ns[0].toDouble(), ns[1].toDouble(), ns)
        }
    }

    fun pushAllToEngine() {
        if (trackId == -1) return
        parameters.forEach { (key, param) ->
            setParameterValue(key, param.value)
        }
        updateTimestretch(isTimestretch, stretchRatio)
        updateDrumChopMode(isDrumChopMode)
        updateLoopMode(loopMode)
        setPitch(rootPitch)
    }
}

object SamplerStateMap {
    private val samplers = mutableMapOf<Int, SamplerState>()

    fun getOrCreateSampler(trackId: Int): SamplerState {
        return samplers.getOrPut(trackId) { 
            SamplerState(trackId).apply { 
                pushAllToEngine() 
            }
        }
    }
    
    fun getSampler(trackId: Int): SamplerState? {
        return samplers[trackId]
    }
    
    fun removeSampler(trackId: Int) {
        samplers.remove(trackId)
    }
}
