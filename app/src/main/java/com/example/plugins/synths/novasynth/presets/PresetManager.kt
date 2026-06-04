package com.example.plugins.synths.novasynth.presets

import android.content.Context
import com.example.plugins.synths.novasynth.PluginParameter
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class SynthPreset(
    val name: String,
    val category: String,
    val parameters: Map<String, Float>,
    val modRoutes: List<ModRouteData> = emptyList(),
    val macroRoutes: List<MacroRouteData> = emptyList(),
    val author: String = "NovaSynth",
    val description: String = "Factory Preset",
    val tags: List<String> = emptyList(),
    val isUser: Boolean = false,
    val creationDate: String = "2026-05-27"
) {
    data class ModRouteData(val source: Int, val destination: Int, val amount: Float)
    data class MacroRouteData(val macroIndex: Int, val destParam: String, val amount: Float)
}

class PresetManager {
    val presets = ArrayList<SynthPreset>()

    init {
        // --- 1. Bass ---
        presets.add(SynthPreset(
            name = "Deep Sub Bass",
            category = "Bass",
            parameters = mapOf(
                "osc_a_wave" to 0f, // Sine
                "osc_b_wave" to 2f, // Square
                "osc_a_vol" to 0.7f,
                "osc_b_vol" to 0.3f,
                "osc_b_detune" to 12f,
                "cutoff" to 220f,
                "resonance" to 0.05f,
                "attack" to 0.04f,
                "decay" to 0.2f,
                "sustain" to 0.8f,
                "release" to 0.15f,
                "drive" to 1.3f
            ),
            author = "NovaSynth Team",
            description = "Solid sub bass floor underneath anything. Sine + Square.",
            tags = listOf("sub", "warm", "bass")
        ))
        
        presets.add(SynthPreset(
            name = "Acid Injection",
            category = "Bass",
            parameters = mapOf(
                "osc_a_wave" to 1f, // Saw
                "osc_b_wave" to 1f, // Saw
                "osc_a_vol" to 0.6f,
                "osc_b_vol" to 0.5f,
                "osc_b_detune" to 8f,
                "cutoff" to 750f,
                "resonance" to 0.82f,
                "attack" to 0.01f,
                "decay" to 0.18f,
                "sustain" to 0.1f,
                "release" to 0.12f,
                "drive" to 3.2f
            ),
            author = "NovaSynth Team",
            description = "Aggressive screaming acid bass with heavy lowpass resonance & drive.",
            tags = listOf("acid", "screaming", "saw")
        ))

        presets.add(SynthPreset(
            name = "Wobble Engine",
            category = "Bass",
            parameters = mapOf(
                "osc_a_wave" to 2f, // Square
                "osc_b_wave" to 4f, // Noise
                "osc_a_vol" to 0.6f,
                "osc_b_vol" to 0.2f,
                "cutoff" to 500f,
                "resonance" to 0.5f,
                "lfo_rate" to 4.5f,
                "lfo_depth" to 0.7f,
                "lfo_wave" to 0f // Sine
            ),
            author = "NovaSynth Team",
            description = "Evolving wobble bass powered by automatic LFO Cutoff routing.",
            tags = listOf("wobble", "lfo", "dark")
        ))

        // --- 2. Lead ---
        presets.add(SynthPreset(
            name = "Hyper Saw Lead",
            category = "Lead",
            parameters = mapOf(
                "osc_a_wave" to 1f, // Saw
                "osc_b_wave" to 1f, // Saw
                "osc_a_vol" to 0.6f,
                "osc_b_vol" to 0.6f,
                "osc_b_detune" to 22f,
                "cutoff" to 6500f,
                "resonance" to 0.25f,
                "attack" to 0.01f,
                "decay" to 0.4f,
                "sustain" to 0.7f,
                "release" to 0.25f,
                "chorus_mix" to 0.5f,
                "delay_mix" to 0.3f,
                "reverb_mix" to 0.25f
            ),
            author = "NovaSynth Team",
            description = "Epic wide super-saw lead with delay and spacious room reverb.",
            tags = listOf("supersaw", "wide", "epic")
        ))

        presets.add(SynthPreset(
            name = "Retro Arcade",
            category = "Lead",
            parameters = mapOf(
                "osc_a_wave" to 2f, // Square
                "osc_b_wave" to 3f, // Tri
                "osc_a_vol" to 0.5f,
                "osc_b_vol" to 0.4f,
                "osc_b_detune" to 6f,
                "cutoff" to 2200f,
                "resonance" to 0.45f,
                "attack" to 0.005f,
                "release" to 0.1f,
                "chorus_mix" to 0.4f
            ),
            author = "RetroCoder",
            description = "Chiptune-ready retro square synthesizer lead.",
            tags = listOf("chiptune", "vintage", "arcade")
        ))

        // --- 3. Pad ---
        presets.add(SynthPreset(
            name = "Ambient Flute Pad",
            category = "Pad",
            parameters = mapOf(
                "osc_a_wave" to 0f, // Sine
                "osc_b_wave" to 3f, // Tri
                "osc_a_vol" to 0.6f,
                "osc_b_vol" to 0.5f,
                "osc_b_detune" to 12f,
                "cutoff" to 1300f,
                "resonance" to 0.15f,
                "attack" to 1.8f,
                "decay" to 2.0f,
                "sustain" to 0.8f,
                "release" to 2.4f,
                "reverb_mix" to 0.65f,
                "reverb_decay" to 3.5f
            ),
            author = "NovaSynth Team",
            description = "Slow, ethereal flute-like pad, dissolving in rich decay.",
            tags = listOf("pad", "ambient", "slow")
        ))

        presets.add(SynthPreset(
            name = "Cosmic Aurora",
            category = "Pad",
            parameters = mapOf(
                "osc_a_wave" to 3f, // Tri
                "osc_b_wave" to 1f, // Saw
                "osc_a_vol" to 0.5f,
                "osc_b_vol" to 0.3f,
                "osc_b_detune" to 18f,
                "cutoff" to 950f,
                "resonance" to 0.2f,
                "attack" to 2.2f,
                "release" to 3.0f,
                "chorus_mix" to 0.6f,
                "reverb_mix" to 0.72f,
                "reverb_decay" to 4.2f
            ),
            author = "AstroDesigner",
            description = "Spacious, celestial dynamic texture with heavy chorus and endless reverb.",
            tags = listOf("cosmic", "aurora", "slow")
        ))

        // --- 4. Pluck ---
        presets.add(SynthPreset(
            name = "Tech Pluck",
            category = "Pluck",
            parameters = mapOf(
                "osc_a_wave" to 2f, // Square
                "osc_b_wave" to 1f, // Saw
                "osc_a_vol" to 0.6f,
                "osc_b_vol" to 0.4f,
                "cutoff" to 2800f,
                "resonance" to 0.55f,
                "attack" to 0.005f,
                "decay" to 0.12f,
                "sustain" to 0.05f,
                "release" to 0.15f,
                "delay_mix" to 0.45f,
                "delay_feedback" to 0.5f
            ),
            author = "NovaSynth Team",
            description = "Crisp, fast-decay pluck with heavy delay feedback.",
            tags = listOf("pluck", "tech", "crisp")
        ))

        // --- 5. Ambient ---
        presets.add(SynthPreset(
            name = "Stellar Wind",
            category = "Ambient",
            parameters = mapOf(
                "osc_a_wave" to 0f, // Sine
                "osc_b_wave" to 4f, // Noise
                "osc_a_vol" to 0.3f,
                "osc_b_vol" to 0.4f,
                "cutoff" to 800f,
                "resonance" to 0.3f,
                "attack" to 2.5f,
                "release" to 4.0f,
                "lfo_rate" to 0.25f,
                "lfo_depth" to 0.45f,
                "reverb_mix" to 0.8f,
                "reverb_decay" to 5.0f
            ),
            author = "DroneMaker",
            description = "Serene evolving wind soundscapes using modulating noise and extreme reverb.",
            tags = listOf("drone", "ambient", "wind")
        ))

        // --- 6. FX ---
        presets.add(SynthPreset(
            name = "Space Sweep FX",
            category = "FX",
            parameters = mapOf(
                "osc_a_wave" to 4f, // Noise
                "osc_b_wave" to 1f, // Saw
                "osc_a_vol" to 0.5f,
                "osc_b_vol" to 0.2f,
                "cutoff" to 2200f,
                "resonance" to 0.75f,
                "lfo_rate" to 1.5f,
                "lfo_depth" to 0.8f,
                "distortion_mix" to 0.4f,
                "distortion_drive" to 4f
            ),
            author = "FX Artist",
            description = "Evolving modular hazard noise sweep.",
            tags = listOf("fx", "rise", "sweep")
        ))

        // --- 7. Keys ---
        presets.add(SynthPreset(
            name = "Neo-Soul Tines",
            category = "Keys",
            parameters = mapOf(
                "osc_a_wave" to 0f, // Sine
                "osc_b_wave" to 3f, // Tri
                "osc_a_vol" to 0.7f,
                "osc_b_vol" to 0.4f,
                "osc_b_detune" to 4f,
                "cutoff" to 1200f,
                "resonance" to 0.1f,
                "attack" to 0.01f,
                "decay" to 0.35f,
                "sustain" to 0.5f,
                "release" to 0.4f,
                "chorus_mix" to 0.45f,
                "reverb_mix" to 0.3f
            ),
            author = "KeysMaster",
            description = "Soothing soul keyboard featuring classic mellow dynamic tines styling.",
            tags = listOf("keys", "soul", "vintage")
        ))

        // --- 8. Arp ---
        presets.add(SynthPreset(
            name = "Strobe Arpeggiator",
            category = "Arp",
            parameters = mapOf(
                "osc_a_wave" to 1f, // Saw
                "osc_b_wave" to 2f, // Square
                "osc_a_vol" to 0.6f,
                "osc_b_vol" to 0.4f,
                "cutoff" to 1500f,
                "resonance" to 0.6f,
                "attack" to 0.005f,
                "decay" to 0.15f,
                "sustain" to 0.0f,
                "release" to 0.1f,
                "lfo_rate" to 8f, // 16th note feel
                "lfo_depth" to 0.8f,
                "delay_mix" to 0.3f
            ),
            author = "PulseRider",
            description = "Fast, snappy filter-LFO modulated pluck for arp lines.",
            tags = listOf("arp", "fast", "strobe")
        ))

        // --- 9. Wavetable ---
        presets.add(SynthPreset(
            name = "WT Sweep Morph",
            category = "Wavetable",
            parameters = mapOf(
                "osc_a_wave" to 1f,
                "osc_b_wave" to 2f,
                "osc_a_vol" to 0.7f,
                "osc_b_vol" to 0.5f,
                "osc_b_detune" to 14f,
                "cutoff" to 4000f,
                "resonance" to 0.3f,
                "attack" to 0.5f,
                "release" to 0.6f,
                "lfo_rate" to 0.5f,
                "lfo_depth" to 0.6f
            ),
            author = "WavetablePro",
            description = "Wavetable sweeps leveraging position morph and unison detune spread.",
            tags = listOf("wavetable", "morph", "evolving")
        ))

        // --- 10. Experimental ---
        presets.add(SynthPreset(
            name = "Unstable Reactor",
            category = "Experimental",
            parameters = mapOf(
                "osc_a_wave" to 4f, // Noise
                "osc_b_wave" to 2f, // Square
                "osc_a_vol" to 0.5f,
                "osc_b_vol" to 0.5f,
                "osc_b_detune" to 95f,
                "cutoff" to 1200f,
                "resonance" to 0.9f,
                "lfo_rate" to 18f,
                "lfo_depth" to 1.0f,
                "drive" to 4.8f,
                "distortion_mix" to 0.8f,
                "distortion_drive" to 8.5f
            ),
            author = "MadScientist",
            description = "Warning: chaotic oscillation modulated by hyper-speed LFO and maximum distortion.",
            tags = listOf("experimental", "chaotic", "extreme")
        ))
    }

    fun applyPreset(preset: SynthPreset, paramMap: Map<String, PluginParameter>) {
        preset.parameters.forEach { (key, valToSet) ->
            paramMap[key]?.value = valToSet
        }
    }

    companion object {
        fun toJson(preset: SynthPreset): String {
            val obj = JSONObject()
            obj.put("name", preset.name)
            obj.put("category", preset.category)
            obj.put("author", preset.author)
            obj.put("description", preset.description)
            obj.put("isUser", preset.isUser)
            obj.put("creationDate", preset.creationDate)

            // Parameters
            val paramsObj = JSONObject()
            preset.parameters.forEach { (k, v) ->
                paramsObj.put(k, v.toDouble())
            }
            obj.put("parameters", paramsObj)

            // Mod routes
            val modArr = JSONArray()
            preset.modRoutes.forEach { route ->
                val rObj = JSONObject()
                rObj.put("source", route.source)
                rObj.put("destination", route.destination)
                rObj.put("amount", route.amount.toDouble())
                modArr.put(rObj)
            }
            obj.put("modRoutes", modArr)

            // Macro routes
            val macroArr = JSONArray()
            preset.macroRoutes.forEach { route ->
                val rObj = JSONObject()
                rObj.put("macroIndex", route.macroIndex)
                rObj.put("destParam", route.destParam)
                rObj.put("amount", route.amount.toDouble())
                macroArr.put(rObj)
            }
            obj.put("macroRoutes", macroArr)

            // Tags
            val tagsArr = JSONArray()
            preset.tags.forEach { tagsArr.put(it) }
            obj.put("tags", tagsArr)

            return obj.toString(2)
        }

        fun fromJson(jsonStr: String): SynthPreset {
            val obj = JSONObject(jsonStr)
            val name = obj.getString("name")
            val category = obj.getString("category")
            val author = obj.optString("author", "Unknown")
            val description = obj.optString("description", "")
            val isUser = obj.optBoolean("isUser", true)
            val creationDate = obj.optString("creationDate", "2026-05-27")

            val paramsMap = HashMap<String, Float>()
            val paramsObj = obj.getJSONObject("parameters")
            val keys = paramsObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                paramsMap[key] = paramsObj.getDouble(key).toFloat()
            }

            val modRoutes = ArrayList<SynthPreset.ModRouteData>()
            if (obj.has("modRoutes")) {
                val modArr = obj.getJSONArray("modRoutes")
                for (i in 0 until modArr.length()) {
                    val rObj = modArr.getJSONObject(i)
                    modRoutes.add(SynthPreset.ModRouteData(
                        rObj.getInt("source"),
                        rObj.getInt("destination"),
                        rObj.getDouble("amount").toFloat()
                    ))
                }
            }

            val macroRoutes = ArrayList<SynthPreset.MacroRouteData>()
            if (obj.has("macroRoutes")) {
                val macroArr = obj.getJSONArray("macroRoutes")
                for (i in 0 until macroArr.length()) {
                    val rObj = macroArr.getJSONObject(i)
                    macroRoutes.add(SynthPreset.MacroRouteData(
                        rObj.getInt("macroIndex"),
                        rObj.getString("destParam"),
                        rObj.getDouble("amount").toFloat()
                    ))
                }
            }

            val tags = ArrayList<String>()
            if (obj.has("tags")) {
                val tagsArr = obj.getJSONArray("tags")
                for (i in 0 until tagsArr.length()) {
                    tags.add(tagsArr.getString(i))
                }
            }

            return SynthPreset(
                name = name,
                category = category,
                parameters = paramsMap,
                modRoutes = modRoutes,
                macroRoutes = macroRoutes,
                author = author,
                description = description,
                tags = tags,
                isUser = isUser,
                creationDate = creationDate
            )
        }

        // Persistent User Preset management methods
        fun loadUserPresets(context: Context): List<SynthPreset> {
            val list = ArrayList<SynthPreset>()
            try {
                val dir = File(context.filesDir, "novasynth_presets")
                if (!dir.exists()) dir.mkdirs()
                val files = dir.listFiles { _, name -> name.endsWith(".json") }
                if (files != null) {
                    for (file in files) {
                        try {
                            val jsonStr = file.readText()
                            list.add(fromJson(jsonStr))
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
            return list
        }

        fun saveUserPreset(context: Context, preset: SynthPreset) {
            try {
                val dir = File(context.filesDir, "novasynth_presets")
                if (!dir.exists()) dir.mkdirs()
                val filename = "${preset.name.replace(Regex("[^a-zA-Z0-9_-]"), "_").lowercase()}.json"
                val file = File(dir, filename)
                val jsonStr = toJson(preset)
                file.writeText(jsonStr)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        fun deleteUserPreset(context: Context, presetName: String) {
            try {
                val dir = File(context.filesDir, "novasynth_presets")
                if (dir.exists()) {
                    val filename = "${presetName.replace(Regex("[^a-zA-Z0-9_-]"), "_").lowercase()}.json"
                    val file = File(dir, filename)
                    if (file.exists()) {
                        file.delete()
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}
