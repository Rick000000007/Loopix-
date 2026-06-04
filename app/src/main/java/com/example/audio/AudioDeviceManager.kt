package com.example.audio

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AudioDevice(
    val id: Int,
    val name: String,
    val type: Int,
    val isInput: Boolean,
    val isOutput: Boolean,
    val channelCount: IntArray,
    val sampleRates: IntArray
)

class AudioDeviceManager(private val context: Context) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _inputDevices = MutableStateFlow<List<AudioDevice>>(emptyList())
    val inputDevices: StateFlow<List<AudioDevice>> = _inputDevices.asStateFlow()

    private val _outputDevices = MutableStateFlow<List<AudioDevice>>(emptyList())
    val outputDevices: StateFlow<List<AudioDevice>> = _outputDevices.asStateFlow()

    private val _selectedInputDevice = MutableStateFlow<AudioDevice?>(null)
    val selectedInputDevice: StateFlow<AudioDevice?> = _selectedInputDevice.asStateFlow()

    private val _selectedOutputDevice = MutableStateFlow<AudioDevice?>(null)
    val selectedOutputDevice: StateFlow<AudioDevice?> = _selectedOutputDevice.asStateFlow()

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refreshDevices()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refreshDevices()
        }
    }

    init {
        audioManager.registerAudioDeviceCallback(deviceCallback, null)
        refreshDevices()
    }

    fun cleanup() {
        audioManager.unregisterAudioDeviceCallback(deviceCallback)
    }

    private fun refreshDevices() {
        val inputs = audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS).map { it.toAudioDevice() }
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { it.toAudioDevice() }
        
        _inputDevices.value = inputs
        _outputDevices.value = outputs
        
        val currInputId = NativeAudioEngine.getInputDeviceId()
        val currOutputId = NativeAudioEngine.getOutputDeviceId()
        
        _selectedInputDevice.value = inputs.find { it.id == currInputId } ?: inputs.firstOrNull()
        _selectedOutputDevice.value = outputs.find { it.id == currOutputId } ?: outputs.firstOrNull()
    }

    fun selectInputDevice(id: Int) {
        val device = _inputDevices.value.find { it.id == id }
        _selectedInputDevice.value = device
        NativeAudioEngine.setInputDeviceId(id)
        NativeAudioEngine.restart()
    }

    fun selectOutputDevice(id: Int) {
        val device = _outputDevices.value.find { it.id == id }
        _selectedOutputDevice.value = device
        NativeAudioEngine.setOutputDeviceId(id)
        NativeAudioEngine.restart()
    }

    fun selectSampleRate(rate: Int) {
        NativeAudioEngine.setSampleRate(rate)
        NativeAudioEngine.restart()
    }
    
    fun setAudioApi(api: Int) {
        NativeAudioEngine.setAudioApi(api)
        NativeAudioEngine.restart()
    }

    fun setBufferSize(size: Int) {
        NativeAudioEngine.setBufferSize(size)
    }
}

private fun AudioDeviceInfo.toAudioDevice(): AudioDevice {
    val nameStr = productName?.toString() ?: "Unknown Device"
    return AudioDevice(
        id = id,
        name = "$nameStr (${getTypeName(type)})",
        type = type,
        isInput = isSource,
        isOutput = isSink,
        channelCount = channelCounts,
        sampleRates = sampleRates
    )
}

private fun getTypeName(type: Int): String {
    return when(type) {
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "Built-in Earpiece"
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Built-in Speaker"
        AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Wired Headset"
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Wired Headphones"
        AudioDeviceInfo.TYPE_LINE_ANALOG -> "Line Analog"
        AudioDeviceInfo.TYPE_LINE_DIGITAL -> "Line Digital"
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth SCO"
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth A2DP"
        AudioDeviceInfo.TYPE_HDMI -> "HDMI"
        AudioDeviceInfo.TYPE_HDMI_ARC -> "HDMI ARC"
        AudioDeviceInfo.TYPE_USB_DEVICE -> "USB Device"
        AudioDeviceInfo.TYPE_USB_ACCESSORY -> "USB Accessory"
        AudioDeviceInfo.TYPE_DOCK -> "Dock"
        AudioDeviceInfo.TYPE_FM -> "FM Radio"
        AudioDeviceInfo.TYPE_BUILTIN_MIC -> "Built-in Microphone"
        AudioDeviceInfo.TYPE_FM_TUNER -> "FM Tuner"
        AudioDeviceInfo.TYPE_TV_TUNER -> "TV Tuner"
        AudioDeviceInfo.TYPE_TELEPHONY -> "Telephony"
        AudioDeviceInfo.TYPE_AUX_LINE -> "Aux Line"
        AudioDeviceInfo.TYPE_IP -> "IP"
        AudioDeviceInfo.TYPE_BUS -> "Bus"
        AudioDeviceInfo.TYPE_USB_HEADSET -> "USB Headset"
        AudioDeviceInfo.TYPE_HEARING_AID -> "Hearing Aid"
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE -> "Built-in Speaker Safe"
        else -> "Unknown Type $type"
    }
}
