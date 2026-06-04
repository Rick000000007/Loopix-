#pragma once
#include "FxNode.h"
class MatchEqNode : public FxNode {
public:
    MatchEqNode() : FxNode(FxType::Eq) {}
    void prepare(int32_t sr, int32_t bs) override {}
    void process(float* l, float* r, int32_t f, DspContext& c) override {}
    void setParameter(int i, float v) override {}
    float getParameter(int i) override { return 0.0f; }
};
