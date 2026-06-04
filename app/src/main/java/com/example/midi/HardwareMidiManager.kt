package com.example.midi

import android.content.Context
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiManager
import android.media.midi.MidiOutputPort
import android.media.midi.MidiReceiver
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.audio.NativeAudioEngine

class HardwareMidiManager(private val context: Context) {

    private val midiManager: MidiManager? = context.getSystemService(Context.MIDI_SERVICE) as? MidiManager
    private val connectedDevices = mutableMapOf<Int, ConnectedDevice>()
    private val mainHandler = Handler(Looper.getMainLooper())

    private data class ConnectedDevice(
        val device: MidiDevice,
        val outputPort: MidiOutputPort
    )

    init {
        midiManager?.registerDeviceCallback(object : MidiManager.DeviceCallback() {
            override fun onDeviceAdded(deviceInfo: MidiDeviceInfo) {
                connectToDevice(deviceInfo)
            }

            override fun onDeviceRemoved(deviceInfo: MidiDeviceInfo) {
                disconnectDevice(deviceInfo.id)
            }
        }, mainHandler)
        
        // Scan for existing devices
        scanAndConnect()
    }

    private fun scanAndConnect() {
        midiManager?.devices?.forEach { deviceInfo ->
            connectToDevice(deviceInfo)
        }
    }

    private fun connectToDevice(deviceInfo: MidiDeviceInfo) {
        if (connectedDevices.containsKey(deviceInfo.id)) return

        // We only care about input devices (external controllers sending to us).
        // That means the device must have an output port we can attach a receiver to.
        if (deviceInfo.outputPortCount > 0) {
            midiManager?.openDevice(deviceInfo, { device ->
                if (device != null) {
                    val portIndex = 0 // use first output port
                    val outputPort = device.openOutputPort(portIndex)
                    if (outputPort != null) {
                        outputPort.connect(object : MidiReceiver() {
                            override fun onSend(msg: ByteArray, offset: Int, count: Int, timestamp: Long) {
                                // Extract the relevant bytes and forward to native engine
                                val validData = ByteArray(count)
                                System.arraycopy(msg, offset, validData, 0, count)
                                NativeAudioEngine.onMidiMessage(deviceInfo.id, portIndex, validData, count, timestamp)
                            }
                        })
                        connectedDevices[deviceInfo.id] = ConnectedDevice(device, outputPort)
                        Log.d("HardwareMidiManager", "Connected to MIDI device: \${deviceInfo.properties.getString(MidiDeviceInfo.PROPERTY_NAME)}")
                    }
                }
            }, mainHandler)
        }
    }

    private fun disconnectDevice(deviceId: Int) {
        connectedDevices.remove(deviceId)?.let {
            try {
                it.outputPort.close()
                it.device.close()
                Log.d("HardwareMidiManager", "Disconnected MIDI device: $deviceId")
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun shutdown() {
        connectedDevices.keys.toList().forEach { disconnectDevice(it) }
    }
}

