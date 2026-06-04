#pragma once
#include <atomic>
#include <cmath>
#include <algorithm>

enum class MacroCurveType {
    Linear = 0,
    Exponential,
    Logarithmic,
    SCurve
};

struct MacroRoute {
    int macroIndex{0}; // 0 to 7
    int destination{0}; // Using ModMatrixDestination values
    float minVal{0.0f};
    float maxVal{1.0f};
    MacroCurveType curve{MacroCurveType::Linear};
    bool active{false};
};

class MacroEngine {
public:
    static constexpr int MAX_MACROS = 8;
    static constexpr int MAX_ROUTES = 128;

    std::atomic<float> macros[MAX_MACROS];
    
    MacroRoute routes[MAX_ROUTES];

    MacroEngine() {
        for (int i = 0; i < MAX_MACROS; i++) {
            macros[i].store(0.0f);
        }
    }

    void setMacro(int index, float value) {
        if (index >= 0 && index < MAX_MACROS) {
            macros[index].store(std::clamp(value, 0.0f, 1.0f), std::memory_order_relaxed);
        }
    }
    
    float getMacro(int index) const {
        if (index >= 0 && index < MAX_MACROS) return macros[index].load(std::memory_order_relaxed);
        return 0.0f;
    }

    void clearRoutes() {
        for (int i = 0; i < MAX_ROUTES; i++) {
            routes[i].active = false;
        }
    }

    void addRoute(int macroId, int dest, float min, float max, MacroCurveType curve) {
        if (macroId < 0 || macroId >= MAX_MACROS || dest < 0 || dest >= 100) return;
        for (int i = 0; i < MAX_ROUTES; i++) {
            if (!routes[i].active) {
                routes[i].macroIndex = macroId;
                routes[i].destination = dest;
                routes[i].minVal = min;
                routes[i].maxVal = max;
                routes[i].curve = curve;
                routes[i].active = true;
                break;
            }
        }
    }
    
    void removeRoute(int macroId, int dest) {
        for (int i = 0; i < MAX_ROUTES; i++) {
            if (routes[i].active && routes[i].macroIndex == macroId && routes[i].destination == dest) {
                routes[i].active = false;
            }
        }
    }

    float evaluate(int destination, float baseValue) const {
        float finalValue = baseValue;
        bool hasRoute = false;
        float offset = 0.0f;

        for (int i = 0; i < MAX_ROUTES; i++) {
            const auto& route = routes[i];
            if (route.active && route.destination == destination) {
                float mv = macros[route.macroIndex].load(std::memory_order_relaxed);
                
                float mapped = mv;
                switch (route.curve) {
                    case MacroCurveType::Linear:
                        break;
                    case MacroCurveType::Exponential:
                        mapped = mv * mv; // x^2
                        break;
                    case MacroCurveType::Logarithmic:
                        mapped = std::sqrt(mv);
                        break;
                    case MacroCurveType::SCurve:
                        mapped = (mv < 0.5f) ? (2.0f * mv * mv) : (1.0f - std::pow(-2.0f * mv + 2.0f, 2.0f) / 2.0f);
                        break;
                }
                
                float mappedVal = route.minVal + mapped * (route.maxVal - route.minVal);
                offset += (mappedVal - route.minVal); 
                if (!hasRoute) {
                    finalValue = route.minVal;
                    hasRoute = true;
                }
            }
        }
        
        if (hasRoute) {
            return finalValue + offset;
        }
        return baseValue;
    }
};
