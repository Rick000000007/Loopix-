#pragma once
#include <vector>
#include <cstdint>

class AudioBuffer {
public:
    AudioBuffer() = default;
    
    void allocate(int numChannels, int32_t numFrames) {
        mNumChannels = numChannels;
        mNumFrames = numFrames;
        mData.resize(numChannels * numFrames, 0.0f);
    }
    
    float* getWritePointer(int channel) {
        if (channel >= mNumChannels) return nullptr;
        return mData.data() + channel * mNumFrames;
    }
    
    const float* getReadPointer(int channel) const {
        if (channel >= mNumChannels) return nullptr;
        return mData.data() + channel * mNumFrames;
    }
    
    int getNumChannels() const { return mNumChannels; }
    int32_t getNumFrames() const { return mNumFrames; }
    int32_t getSampleRate() const { return mSampleRate; }
    void setSampleRate(int32_t sampleRate) { mSampleRate = sampleRate; }

private:
    std::vector<float> mData;
    int mNumChannels = 0;
    int32_t mNumFrames = 0;
    int32_t mSampleRate = 48000;
};
