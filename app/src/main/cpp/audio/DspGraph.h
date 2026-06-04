#pragma once

#include "DspNode.h"
#include "MixerBus.h"
#include "MasterBus.h"
#include <memory>
#include <vector>

class DspGraph : public DspNode {
public:
    DspGraph();
    void prepare(int32_t sampleRate, int32_t bufferSize) override;
    void process(float* left, float* right, int32_t frames, DspContext& context) override;
    
    MixerBus* getMixer() const { return mMixer.get(); }
    MasterBus* getMaster() const { return mMaster.get(); }

private:
    std::unique_ptr<MixerBus> mMixer;
    std::unique_ptr<MasterBus> mMaster;
    
    std::vector<float> mScratchLeft;
    std::vector<float> mScratchRight;
};
