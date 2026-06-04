#include "PhaseCorrelationAnalyzer.h"
#include <cmath>

PhaseCorrelationAnalyzer::PhaseCorrelationAnalyzer() {}

void PhaseCorrelationAnalyzer::process(float left, float right) {
    float alpha = 0.001f;
    float beta = 1.0f - alpha;
    
    mRunningL = beta * mRunningL + alpha * (left * left);
    mRunningR = beta * mRunningR + alpha * (right * right);
    mRunningCross = beta * mRunningCross + alpha * (left * right);
}

float PhaseCorrelationAnalyzer::getCorrelation() const {
    float den = std::sqrt(mRunningL * mRunningR) + 1e-10f;
    return mRunningCross / den;
}
