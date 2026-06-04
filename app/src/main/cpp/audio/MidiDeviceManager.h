#pragma once

#include <vector>
#include <string>
#include <mutex>
#include "MidiEvent.h"

// Forward declarations
class MidiLearnEngine;
class NativeAudioEngine;

class MidiDeviceManager {
public:
    MidiDeviceManager(NativeAudioEngine* engine);
    ~MidiDeviceManager();

    // Invoked by Android MIDI service when a message arrives
    void onMidiMessage(int deviceId, int cableId, const uint8_t* data, int length, long timestampNs);

    // Virtual Ports / Routing
    void connectDeviceToTrack(int deviceId, int trackId);
    void disconnectDeviceFromTrack(int deviceId, int trackId);
    void routeMidiToLearnEngine(bool enable);

private:
    NativeAudioEngine* mEngine;
    bool mRouteToLearnEngine = false;
    std::mutex mRoutingMutex;
    
    // Mapping of device ID to track ID. Simplistic routing table.
    // We could support multiple tracks per device, but keep it simple initially.
    std::vector<std::pair<int, int>> mDeviceTrackRoutes;
};
