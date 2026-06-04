#include "MidiDeviceManager.h"
#include "NativeAudioEngine.h"
#include <iostream>

MidiDeviceManager::MidiDeviceManager(NativeAudioEngine* engine) : mEngine(engine) {
}

MidiDeviceManager::~MidiDeviceManager() {
}

void MidiDeviceManager::onMidiMessage(int deviceId, int cableId, const uint8_t* data, int length, long timestampNs) {
    if (!data || length == 0) return;
    
    // Parse MIDI message
    uint8_t statusByte = data[0];
    uint8_t status = statusByte & 0xF0;
    uint8_t channel = statusByte & 0x0F;
    
    // Pass raw to learn engine if active
    if (mRouteToLearnEngine) {
        if (length == 3 && status == 0xB0) { // CC
            mEngine->processMidiLearn(data[1], data[2]);
        }
    }
    
    // Parse clock messages
    if (statusByte == 0xF8) { // Timing clock
        mEngine->processMidiClockTick();
        return; // Don't route clock to tracks
    } else if (statusByte == 0xFA) { // Start
        mEngine->processMidiClockStart();
        return;
    } else if (statusByte == 0xFC) { // Stop
        mEngine->processMidiClockStop();
        return;
    } else if (statusByte == 0xFB) { // Continue
        mEngine->processMidiClockContinue();
        return;
    }
    
    // Create an event for routing
    MidiEvent event;
    event.channel = channel;
    
    // Simplistic MPE heuristic: if channel > 0, we can loosely treat it as MPE for now, or check a specific MPE mode.
    // In a real implementation we'd track MPE Zone setup (CC 121, etc.).
    if (channel > 0 && channel < 15) {
        event.isMpe = true;
    }
    
    if (status == 0x90 && data[2] > 0) {
        event.type = MidiEventType::NoteOn;
        event.note = data[1];
        event.velocity = data[2] / 127.0f;
    } else if (status == 0x80 || (status == 0x90 && data[2] == 0)) {
        event.type = MidiEventType::NoteOff;
        event.note = data[1];
        event.velocity = 0.0f;
    } else if (status == 0xE0) {
        event.type = MidiEventType::PitchBend;
        // 14-bit pitch bend
        int bend = (data[1] & 0x7F) | ((data[2] & 0x7F) << 7);
        event.value = (bend - 8192) / 8192.0f; // -1.0 to 1.0
    } else if (status == 0xB0) {
        event.type = MidiEventType::ControlChange;
        event.note = data[1]; // CC number
        event.value = data[2] / 127.0f;
    } else if (status == 0xD0) { // Channel Aftertouch
        event.type = MidiEventType::ChannelAftertouch;
        event.value = data[1] / 127.0f;
    } else if (status == 0xA0) { // Poly Aftertouch
        event.type = MidiEventType::PolyAftertouch;
        event.note = data[1];
        event.value = data[2] / 127.0f;
    } else {
        return; // Ignore other types for now
    }
    event.sampleTime = timestampNs;
    
    // Routing
    std::lock_guard<std::mutex> lock(mRoutingMutex);
    for (const auto& route : mDeviceTrackRoutes) {
        // Broadcast to mapped tracks, or to the selected track if not mapped
        if (route.first == deviceId || route.first == -1) { // -1 means all devices
            event.trackId = route.second;
            mEngine->sendMidiEventToTrack(route.second, event);
        }
    }
}

void MidiDeviceManager::connectDeviceToTrack(int deviceId, int trackId) {
    std::lock_guard<std::mutex> lock(mRoutingMutex);
    // Remove if already exists
    mDeviceTrackRoutes.erase(std::remove_if(mDeviceTrackRoutes.begin(), mDeviceTrackRoutes.end(),
        [deviceId, trackId](const std::pair<int, int>& p) { return p.first == deviceId && p.second == trackId; }),
        mDeviceTrackRoutes.end());
    mDeviceTrackRoutes.push_back({deviceId, trackId});
}

void MidiDeviceManager::disconnectDeviceFromTrack(int deviceId, int trackId) {
    std::lock_guard<std::mutex> lock(mRoutingMutex);
    mDeviceTrackRoutes.erase(std::remove_if(mDeviceTrackRoutes.begin(), mDeviceTrackRoutes.end(),
        [deviceId, trackId](const std::pair<int, int>& p) { return p.first == deviceId && p.second == trackId; }),
        mDeviceTrackRoutes.end());
}

void MidiDeviceManager::routeMidiToLearnEngine(bool enable) {
    mRouteToLearnEngine = enable;
}
