#pragma once
#include "FxNode.h"
class FrequencyAnalyzerNode : public FxNode {
public:
    FrequencyAnalyzerNode() : FxNode(FxType::Compressor) {}
    void prepare(int32_t sr, int32_t bs) override {}
    void process(float* l, float* r, int32_t f, DspContext& c) override {}
    void setParameter(int i, float v) override {}
    float getParameter(int i) override { return 0.0f; }
};
