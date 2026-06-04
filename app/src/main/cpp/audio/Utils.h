#pragma once
#include <cmath>
#include <cstdint>

#ifndef M_PI
#define M_PI 3.14159265358979323846
#endif

namespace Utils {
    // Quick denormal protection via anti-denormal noise
    static constexpr float ANTI_DENORMAL_DC = 1e-15f;
    inline float preventDenormal(float value) {
        if (std::isnan(value) || std::isinf(value)) return 0.0f;
        if (std::abs(value) < 1e-15f) return 0.0f;
        return value;
    }

    // Fast 2^x
    inline float fastPow2(float p) {
        float offset = (p < 0.0f) ? 1.0f : 0.0f;
        float clipp = (p < -126.0f) ? -126.0f : p;
        int w = (int)clipp;
        float z = clipp - w + offset;
        union { uint32_t i; float f; } v = { static_cast<uint32_t>((1 << 23) * (clipp + 121.2740575f + 27.7280233f / (4.84252568f - z) - 1.49012907f * z)) };
        return v.f;
    }

    // Fast exp(x)
    inline float fastExp(float x) {
        return fastPow2(x * 1.44269504089f);
    }

    // Fast 10^x
    inline float fastPow10(float x) {
        return fastPow2(x * 3.32192809489f);
    }

    // Fast sin(x) approximation, x in radians, works smoothly for positive and negative values
    inline float fastSin(float x) {
        x = std::fmod(x, 2.0f * (float)M_PI);
        if (x < 0.0f) x += 2.0f * (float)M_PI;
        x -= (float)M_PI;
        
        const float B = 4.0f / (float)M_PI;
        const float C = -4.0f / ((float)M_PI * (float)M_PI);
        float y = B * x + C * x * std::abs(x);

        const float P = 0.225f;
        return P * (y * std::abs(y) - y) + y;
    }
}
