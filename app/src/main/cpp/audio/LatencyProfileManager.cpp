#include "LatencyProfileManager.h"
#include <oboe/Oboe.h>
#include <android/log.h>

#define TAG "LatencyProfileManager"

void LatencyProfileManager::applyProfile(oboe::AudioStreamBuilder& builder, LatencyMode mode) {
    builder.setPerformanceMode(oboe::PerformanceMode::LowLatency);
    builder.setSharingMode(oboe::SharingMode::Exclusive); // Try exclusive for lower latency

    switch (mode) {
        case LatencyMode::UltraLow:
            builder.setBufferCapacityInFrames(builder.getBufferCapacityInFrames()); // Allow minimal
            __android_log_print(ANDROID_LOG_INFO, TAG, "Applied Ultra Low Latency Profile");
            break;
        case LatencyMode::Balanced:
            builder.setPerformanceMode(oboe::PerformanceMode::LowLatency);
            builder.setSharingMode(oboe::SharingMode::Shared);
            __android_log_print(ANDROID_LOG_INFO, TAG, "Applied Balanced Latency Profile");
            break;
        case LatencyMode::Safe:
            builder.setPerformanceMode(oboe::PerformanceMode::None);
            builder.setSharingMode(oboe::SharingMode::Shared);
            __android_log_print(ANDROID_LOG_INFO, TAG, "Applied Safe Latency Profile");
            break;
    }
}
