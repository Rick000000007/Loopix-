#pragma once
#include "AudioBuffer.h"
#include <string>
#include <memory>
#include <math.h>
#include <fstream>
#include <iostream>
#include <vector>
#include <unistd.h>
#include <fcntl.h>
#include <stdio.h>

#ifndef M_PI
#define M_PI 3.14159265358979323846
#endif

class AudioFileLoader {
public:
    static std::shared_ptr<AudioBuffer> loadWav(const std::string& path, int fd = -1) {
        FILE* file = nullptr;
        if (fd >= 0) {
            file = fdopen(fd, "rb");
        } else {
            file = fopen(path.c_str(), "rb");
        }
        
        if (!file) {
            if (fd >= 0) close(fd);
            return nullptr; 
        }

        // Extremely simple RIFF/WAV parser
        char riff[4];
        if (fread(riff, 1, 4, file) < 4) { fclose(file); return nullptr; }
        if (std::string(riff, 4) != "RIFF") { fclose(file); return nullptr; }
        
        fseek(file, 4, SEEK_CUR); // Skip RIFF chunk size
        char wave[4];
        if (fread(wave, 1, 4, file) < 4) { fclose(file); return nullptr; }
        if (std::string(wave, 4) != "WAVE") { fclose(file); return nullptr; }
        
        int numChannels = 1;
        int sampleRate = 44100;
        int bitsPerSample = 16;
        int dataSize = 0;
        bool hasFmt = false, hasData = false;
        
        while (!feof(file)) {
            char chunkId[4];
            size_t readCount = fread(chunkId, 1, 4, file);
            if (readCount < 4) break;
            
            uint32_t chunkSize;
            if (fread(&chunkSize, 1, 4, file) < 4) break;
            
            if (std::string(chunkId, 4) == "fmt ") {
                uint16_t audioFormat;
                fread(&audioFormat, 1, 2, file);
                fread(&numChannels, 1, 2, file);
                fread(&sampleRate, 1, 4, file);
                fseek(file, 6, SEEK_CUR); // Skip byteRate and blockAlign
                fread(&bitsPerSample, 1, 2, file);
                
                if (chunkSize > 16) fseek(file, chunkSize - 16, SEEK_CUR);
                hasFmt = true;
            } else if (std::string(chunkId, 4) == "data") {
                dataSize = chunkSize;
                hasData = true;
                break;
            } else {
                fseek(file, chunkSize, SEEK_CUR);
            }
        }
        
        if (!hasFmt || !hasData || dataSize <= 0) {
            fclose(file);
            return nullptr;
        }
        
        int bytesPerSample = bitsPerSample / 8;
        int numSamples = dataSize / (numChannels * bytesPerSample);
        if (numSamples <= 0 || bytesPerSample == 0) {
            fclose(file);
            return nullptr;
        }
        
        auto buffer = std::make_shared<AudioBuffer>();
        buffer->allocate(numChannels, numSamples);
        buffer->setSampleRate(sampleRate);
        
        std::vector<char> rawData(dataSize);
        if (fread(rawData.data(), 1, dataSize, file) < static_cast<size_t>(dataSize)) {
            // Might have hit EOF early, just use what we read
        }
        
        for (int c = 0; c < numChannels; ++c) {
            float* dest = buffer->getWritePointer(c);
            for (int i = 0; i < numSamples; ++i) {
                int byteOffset = (i * numChannels + c) * bytesPerSample;
                if (byteOffset + bytesPerSample > dataSize) break;
                
                float sampleValue = 0.0f;
                if (bitsPerSample == 16) {
                    short s = *reinterpret_cast<short*>(&rawData[byteOffset]);
                    sampleValue = s / 32768.0f;
                } else if (bitsPerSample == 24) {
                    int32_t s = (rawData[byteOffset] & 0xFF) |
                                ((rawData[byteOffset + 1] & 0xFF) << 8) |
                                ((rawData[byteOffset + 2] & 0xFF) << 16);
                    if (s & 0x800000) s |= 0xFF000000;
                    sampleValue = s / 8388608.0f;
                } else if (bitsPerSample == 32) {
                    sampleValue = *reinterpret_cast<float*>(&rawData[byteOffset]);
                }
                dest[i] = sampleValue;
            }
        }
        
        fclose(file);
        return buffer;
    }
};
