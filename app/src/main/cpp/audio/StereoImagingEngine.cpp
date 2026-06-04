#include "StereoImagingEngine.h"

StereoImagingEngine::StereoImagingEngine() {}

void StereoImagingEngine::setWidth(float width) {
    mWidth = width;
}

void StereoImagingEngine::process(float& left, float& right) {
    // Basic M/S processing
    float mid = (left + right) * 0.5f;
    float side = (left - right) * 0.5f;
    
    side *= mWidth;
    
    left = mid + side;
    right = mid - side;
}
