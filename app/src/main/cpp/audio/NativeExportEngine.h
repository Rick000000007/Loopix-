#pragma once
#include <string>
#include <vector>
#include <functional>
#include <memory>
#include "DspGraph.h"
#include "TransportEngine.h"

// Audio Encoder Interface
class AudioEncoder {
public:
    virtual ~AudioEncoder() = default;
    virtual bool open(const std::string& path, int sampleRate, int numChannels) = 0;
    virtual void writeFrames(const float* interleaved, int numFrames) = 0;
    virtual void close() = 0;
};

// WAV Encoder
class WavEncoder : public AudioEncoder {
public:
    bool open(const std::string& path, int sampleRate, int numChannels) override;
    void writeFrames(const float* interleaved, int numFrames) override;
    void close() override;
private:
    FILE* mFile = nullptr;
    int mSampleRate = 48000;
    int mNumChannels = 2;
    uint32_t mDataSize = 0;
};

// MP3 Encoder (LAME Integration struct)
class Mp3Encoder : public AudioEncoder {
public:
    bool open(const std::string& path, int sampleRate, int numChannels) override;
    void writeFrames(const float* interleaved, int numFrames) override;
    void close() override;
private:
    FILE* mFile = nullptr;
};

// FLAC Encoder (libFLAC Integration struct)
class FlacEncoder : public AudioEncoder {
public:
    bool open(const std::string& path, int sampleRate, int numChannels) override;
    void writeFrames(const float* interleaved, int numFrames) override;
    void close() override;
private:
    FILE* mFile = nullptr;
};

// OGG Vorbis Encoder (libvorbis Integration struct)
class OggEncoder : public AudioEncoder {
public:
    bool open(const std::string& path, int sampleRate, int numChannels) override;
    void writeFrames(const float* interleaved, int numFrames) override;
    void close() override;
private:
    FILE* mFile = nullptr;
};


class AudioEngineCallback;

class NativeExportEngine {
public:
    NativeExportEngine(AudioEngineCallback* callback);
    
    // Config
    void setExportConfig(int sampleRate, int bitDepth, int format, int quality);
    
    // Offline rendering
    bool renderOffline(const std::string& path, double startBeat, double endBeat, std::function<void(float)> progressCallback);

private:
    std::unique_ptr<AudioEncoder> createEncoder(int format);
    AudioEngineCallback* mCallback;
    
    int mSampleRate = 48000;
    int mBitDepth = 16;
    int mFormat = 0;
    int mQuality = 0;
};
