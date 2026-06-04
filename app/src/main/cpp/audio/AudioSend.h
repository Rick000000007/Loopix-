#pragma once

struct AudioSend {
    int targetTrackId;
    float sendLevel{0.0f};
    bool preFader{false};
    bool isSidechain{false};
    
    AudioSend(int target) : targetTrackId(target) {}
};
