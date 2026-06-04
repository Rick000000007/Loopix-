#pragma once

class PhaseCorrelationAnalyzer {
public:
    PhaseCorrelationAnalyzer();
    
    void process(float left, float right);
    float getCorrelation() const;
    
private:
    float mRunningL = 0.0f;
    float mRunningR = 0.0f;
    float mRunningCross = 0.0f;
};
