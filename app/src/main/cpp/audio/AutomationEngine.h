#pragma once
#include <vector>
#include <memory>
#include <algorithm>
#include <atomic>
#include <unordered_map>
#include <cmath>
#include "RealtimeEventQueue.h"

struct AutomationPoint {
    double beatPos;
    float value;
    float tension;

    bool operator<(const AutomationPoint& other) const {
        return beatPos < other.beatPos;
    }
};

class AutomationCurve {
public:
    void addPoint(double beatPos, float value, float tension = 0.5f) {
        points.push_back({beatPos, value, tension});
        std::sort(points.begin(), points.end());
    }

    void removePoint(double beatPos) {
        points.erase(std::remove_if(points.begin(), points.end(),
            [beatPos](const AutomationPoint& p) {
                return std::abs(p.beatPos - beatPos) < 0.001; // Epsilon
            }), points.end());
    }

    float evaluate(double beatPos) const {
        if (points.empty()) return -1.0f; // Invalid
        
        if (points.size() == 1) return points.front().value;
        if (beatPos <= points.front().beatPos) return points.front().value;
        if (beatPos >= points.back().beatPos) return points.back().value;

        for (size_t i = 0; i < points.size() - 1; ++i) {
            const auto& p1 = points[i];
            const auto& p2 = points[i + 1];
            if (beatPos >= p1.beatPos && beatPos <= p2.beatPos) {
                float t = static_cast<float>((beatPos - p1.beatPos) / (p2.beatPos - p1.beatPos));
                
                // Tension formula
                float t_curved = t;
                if (p1.tension < 0.0f) {
                    return p1.value; // Step interpolation
                } else if (p1.tension != 0.5f) {
                    float sig = (p1.tension - 0.5f) * 2.0f; // -1 to 1
                    if (sig > 0) {
                        t_curved = std::pow(t, 1.0f + sig * 4.0f); // curve in
                    } else {
                        t_curved = 1.0f - std::pow(1.0f - t, 1.0f - sig * 4.0f); // curve out
                    }
                }
                
                return p1.value + (p2.value - p1.value) * t_curved;
            }
        }
        return -1.0f;
    }

    void clear() {
        points.clear();
    }

private:
    std::vector<AutomationPoint> points;
};

class AutomationEngine {
public:
    AutomationEngine() = default;

    void addPoint(int trackId, int paramTarget, double beatPos, float value, float tension) {
        long long key = ((long long)trackId << 32) | (unsigned int)paramTarget;
        curves[key].addPoint(beatPos, value, tension);
    }

    void removePoint(int trackId, int paramTarget, double beatPos) {
        long long key = ((long long)trackId << 32) | (unsigned int)paramTarget;
        curves[key].removePoint(beatPos);
    }
    
    void clearAll() {
        curves.clear();
    }

    float evaluateParam(int trackId, int paramTarget, double currentBeat) {
        long long key = ((long long)trackId << 32) | (unsigned int)paramTarget;
        auto it = curves.find(key);
        if (it != curves.end()) {
            return it->second.evaluate(currentBeat);
        }
        return -1.0f; // Not automated
    }

    std::vector<std::pair<int, float>> getAllActiveParams(int trackId, double currentBeat) {
        std::vector<std::pair<int, float>> activeParams;
        unsigned long long prefix = ((unsigned long long)trackId << 32);
        for (const auto& pair : curves) {
            if ((pair.first & 0xFFFFFFFF00000000ULL) == prefix) {
                int paramTarget = static_cast<int>(pair.first & 0xFFFFFFFF);
                if (paramTarget >= 100000) { // Only FX params
                    float val = pair.second.evaluate(currentBeat);
                    if (val != -1.0f) {
                        activeParams.push_back({paramTarget, val});
                    }
                }
            }
        }
        return activeParams;
    }

private:
    // Key: trackId (high 32), paramTarget (low 32)
    std::unordered_map<long long, AutomationCurve> curves;
};
