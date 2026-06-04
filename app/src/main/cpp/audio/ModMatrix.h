#pragma once
#include <atomic>
#include <algorithm>

enum class ModMatrixSource {
    None = 0,
    LFO1 = 1,
    FilterEnv = 2,
    ModEnv = 3,
    Velocity = 4,
    ModWheel = 5,
    Aftertouch = 6,
    MpePressure = 7,
    MpeTimbre = 8,
    AmpEnv = 9,
    Macro1 = 10,
    Macro2 = 11,
    Macro3 = 12,
    Macro4 = 13,
    Macro5 = 14,
    Macro6 = 15,
    Macro7 = 16,
    Macro8 = 17,
    LFO2 = 18,
    LFO3 = 19,
    LFO4 = 20,
    OscA = 21,
    OscB = 22,
    Sub = 23,
    Noise = 24,
    COUNT
};

enum class ModMatrixDestination {
    None = 0,
    Pitch = 1,
    Cutoff = 2,
    Resonance = 3,
    Pan = 4,
    Volume = 5,
    OscAPitch = 6,
    OscBPitch = 7,
    OscALevel = 8,
    OscBLevel = 9,
    SubLevel = 10,
    NoiseLevel = 11,
    OscAWtPos = 12,
    OscBWtPos = 13,
    OscAWtMorph = 14,
    OscBWtMorph = 15,
    OscAWarp = 16,
    OscBWarp = 17,
    Filter2Cutoff = 18,
    Filter2Resonance = 19,
    FilterBlend = 20,
    Filter2Drive = 21,
    
    // FX Destinations
    DistortionDrive = 22,
    DistortionMix = 23,
    ChorusRate = 24,
    ChorusDepth = 25,
    ChorusMix = 26,
    DelayFeedback = 27,
    DelayMix = 28,
    ReverbDecay = 29,
    ReverbMix = 30,
    PhaserRate = 31,
    PhaserDepth = 32,
    PhaserMix = 33,
    PhaserFeedback = 34,
    FlangerRate = 35,
    FlangerDepth = 36,
    FlangerMix = 37,
    FlangerFeedback = 38,
    WidenerWidth = 39,
    EqLow = 40,
    EqMid = 41,
    EqHigh = 42,
    CompThreshold = 43,
    CompRatio = 44,
    TapeDrive = 45,
    TapeWarmth = 46,
    BitCrushMix = 47,
    BitCrushRate = 48,
    RingModFreq = 49,
    RingModMix = 50,
    FilterFxCutoff = 51,
    FilterFxResonance = 52,
    FilterFxMix = 53,
    
    // Hybrid Synth Engine Ext
    FmOscAtoB = 54,
    FmOscBtoA = 55,
    FmSubToOscA = 56,
    FmSubToOscB = 57,
    RingModOscA_B = 58,
    RingModOscA_Sub = 59,

    COUNT
};

struct ModRoute {
    std::atomic<ModMatrixSource> source{ModMatrixSource::None};
    std::atomic<ModMatrixDestination> destination{ModMatrixDestination::None};
    std::atomic<float> amount{0.0f};
    std::atomic<bool> enabled{false};
    std::atomic<bool> bipolar{true};
    
    ModRoute() = default;
    ModRoute(const ModRoute&) = delete;
    ModRoute& operator=(const ModRoute&) = delete;
};

constexpr int MAX_MOD_ROUTES = 32;

class ModMatrixEngine {
public:
    ModMatrixEngine() = default;
    ModMatrixEngine(const ModMatrixEngine&) = delete;
    ModMatrixEngine& operator=(const ModMatrixEngine&) = delete;

    ModRoute routes[MAX_MOD_ROUTES];

    void setRoute(int index, int src, int dest, float amt, bool en = true, bool bip = true) {
        if (index >= 0 && index < MAX_MOD_ROUTES) {
            if (src < 0 || src >= static_cast<int>(ModMatrixSource::COUNT)) return;
            if (dest < 0 || dest >= static_cast<int>(ModMatrixDestination::COUNT)) return;
            routes[index].source.store(static_cast<ModMatrixSource>(src));
            routes[index].destination.store(static_cast<ModMatrixDestination>(dest));
            routes[index].amount.store(amt);
            routes[index].enabled.store(en);
            routes[index].bipolar.store(bip);
        }
    }

    void clearRoute(int index) {
        if (index >= 0 && index < MAX_MOD_ROUTES) {
            routes[index].enabled.store(false);
            routes[index].source.store(ModMatrixSource::None);
            routes[index].destination.store(ModMatrixDestination::None);
            routes[index].amount.store(0.0f);
        }
    }

    struct FastRoute {
        ModMatrixSource source;
        ModMatrixDestination dest;
        float amount;
    };
    FastRoute fastRoutes[MAX_MOD_ROUTES];
    int fastRouteCount = 0;

    void updateCache() {
        fastRouteCount = 0;
        for (int i = 0; i < MAX_MOD_ROUTES; ++i) {
            if (routes[i].enabled.load(std::memory_order_relaxed)) {
                fastRoutes[fastRouteCount].source = routes[i].source.load(std::memory_order_relaxed);
                fastRoutes[fastRouteCount].dest = routes[i].destination.load(std::memory_order_relaxed);
                fastRoutes[fastRouteCount].amount = routes[i].amount.load(std::memory_order_relaxed);
                fastRouteCount++;
            }
        }
    }

    float evaluate(ModMatrixDestination dest, const float* sourceValues) const {
        float sum = 0.0f;
        for (int i = 0; i < fastRouteCount; ++i) {
            if (fastRoutes[i].dest == dest) {
                sum += sourceValues[static_cast<int>(fastRoutes[i].source)] * fastRoutes[i].amount;
            }
        }
        return sum;
    }

    void evaluateAll(const float* sourceValues, float* destValues) const {
        for (int i = 0; i < static_cast<int>(ModMatrixDestination::COUNT); ++i) {
            destValues[i] = 0.0f;
        }
        for (int i = 0; i < fastRouteCount; ++i) {
            destValues[static_cast<int>(fastRoutes[i].dest)] += 
                sourceValues[static_cast<int>(fastRoutes[i].source)] * fastRoutes[i].amount;
        }
    }

    float evaluateSlow(ModMatrixDestination dest, const float* sourceValues) const {
        float sum = 0.0f;
        for (int i = 0; i < MAX_MOD_ROUTES; ++i) {
            if (routes[i].enabled.load(std::memory_order_relaxed)) {
                ModMatrixDestination d = routes[i].destination.load(std::memory_order_relaxed);
                if (d == dest) {
                    ModMatrixSource s = routes[i].source.load(std::memory_order_relaxed);
                    if (s != ModMatrixSource::None) {
                        float amt = routes[i].amount.load(std::memory_order_relaxed);
                        float val = sourceValues[static_cast<int>(s)];
                        sum += val * amt;
                    }
                }
            }
        }
        return sum;
    }
};