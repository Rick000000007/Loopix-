#pragma once

class StereoImagingEngine {
public:
    StereoImagingEngine();
    
    void setWidth(float width); // 0.0 = mono, 1.0 = original, >1.0 = enhanced
    void process(float& left, float& right);
    
private:
    float mWidth = 1.0f;
};
