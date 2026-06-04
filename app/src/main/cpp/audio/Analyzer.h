#pragma once
#include <vector>
#include <cmath>
#include <atomic>
#include <mutex>
#include <algorithm>
#include "LockFreeQueue.h"

constexpr float PI = 3.14159265358979323846f;

class Analyzer {
public:
    Analyzer() : mAudioQueue(8192) {
        mFftInput.resize(mFftSize, 0.0f);
        mFftReal.resize(mFftSize, 0.0f);
        mFftImag.resize(mFftSize, 0.0f);
        mSpectrum.resize(mFftSize / 2, 0.0f);
        mLufsWindow.resize(48000, 0.0f); // ~1 sec window at 48k
    }

    void process(float l, float r) {
        float mono = (l + r) * 0.5f;
        mAudioQueue.push(mono);
        
        updateLufs(l, r);
        updateCorrelation(l, r);
    }

    std::vector<float> getSpectrum() {
        processBackgroundFft();
        std::lock_guard<std::mutex> lock(mMutex);
        return mSpectrum;
    }

    float getLufs() const { return mLufs.load(std::memory_order_relaxed); }
    float getPeak() const { return mPeak.load(std::memory_order_relaxed); }
    float getCorrelation() const { return mCorrelation.load(std::memory_order_relaxed); }

private:
    void processBackgroundFft() {
        float sample;
        int processedCount = 0;
        while (mAudioQueue.pop(sample)) {
            mFftInput[mFftIndex++] = sample;
            if (mFftIndex >= mFftSize) {
                performFft();
                mFftIndex = 0;
            }
            if (++processedCount > 8192) break; // Arbitrary limit to avoid blocking too long
        }
    }

    void performFft() {
        // Simple Cooley-Tukey Radix-2 FFT (Out of place/In-place)
        // For real-time, we apply Hann window
        for (int i = 0; i < mFftSize; i++) {
            float window = 0.5f * (1.0f - cosf(2.0f * PI * i / (mFftSize - 1)));
            mFftReal[i] = mFftInput[i] * window;
            mFftImag[i] = 0.0f;
        }

        // Bit reversal
        int j = 0;
        for (int i = 0; i < mFftSize - 1; i++) {
            if (i < j) {
                std::swap(mFftReal[i], mFftReal[j]);
                std::swap(mFftImag[i], mFftImag[j]);
            }
            int k = mFftSize / 2;
            while (k <= j) {
                j -= k;
                k /= 2;
            }
            j += k;
        }

        // FFT
        for (int len = 2; len <= mFftSize; len <<= 1) {
            float angle = -2.0f * PI / len;
            float wlen_r = cosf(angle);
            float wlen_i = sinf(angle);
            for (int i = 0; i < mFftSize; i += len) {
                float w_r = 1.0f;
                float w_i = 0.0f;
                for (int m = 0; m < len / 2; m++) {
                    int idx1 = i + m;
                    int idx2 = i + m + len / 2;
                    float u_r = mFftReal[idx1];
                    float u_i = mFftImag[idx1];
                    float t_r = w_r * mFftReal[idx2] - w_i * mFftImag[idx2];
                    float t_i = w_r * mFftImag[idx2] + w_i * mFftReal[idx2];
                    mFftReal[idx1] = u_r + t_r;
                    mFftImag[idx1] = u_i + t_i;
                    mFftReal[idx2] = u_r - t_r;
                    mFftImag[idx2] = u_i - t_i;
                    float next_w_r = w_r * wlen_r - w_i * wlen_i;
                    float next_w_i = w_r * wlen_i + w_i * wlen_r;
                    w_r = next_w_r;
                    w_i = next_w_i;
                }
            }
        }

        std::lock_guard<std::mutex> lock(mMutex);
        for (int i = 0; i < mFftSize / 2; i++) {
            float mag = sqrtf(mFftReal[i] * mFftReal[i] + mFftImag[i] * mFftImag[i]);
            mag = mag / (mFftSize / 2.0f);
            float db = 20.0f * log10f(mag + 1e-6f);
            mSpectrum[i] = db;
        }
    }

    void updateLufs(float l, float r) {
        // Simple K-weighting approximation then RMS
        float absL = std::abs(l);
        float absR = std::abs(r);
        float maxPeak = std::max(absL, absR);
        float currentPeak = mPeak.load(std::memory_order_relaxed);
        if (maxPeak > currentPeak) {
            mPeak.store(maxPeak, std::memory_order_relaxed);
        } else {
            mPeak.store(currentPeak * 0.9999f + maxPeak * 0.0001f, std::memory_order_relaxed);
        }

        mLufsWindow[mLufsIndex] = l * l + r * r;
        mLufsIndex = (mLufsIndex + 1) % mLufsWindow.size();

        if (mLufsIndex % 4800 == 0) { // update Lufs relatively infrequently
            float sum = 0.0f;
            for (float v : mLufsWindow) sum += v;
            float rms = sqrtf(sum / mLufsWindow.size());
            float lufs = 10.0f * log10f(rms + 1e-10f) - 0.691f; // approximation
            mLufs.store(lufs, std::memory_order_relaxed);
        }
    }

    void updateCorrelation(float l, float r) {
        // Rxy / sqrt(Rxx * Ryy)
        mRunningL = 0.999f * mRunningL + 0.001f * (l * l);
        mRunningR = 0.999f * mRunningR + 0.001f * (r * r);
        mRunningCross = 0.999f * mRunningCross + 0.001f * (l * r);
        
        float den = sqrtf(mRunningL * mRunningR) + 1e-10f;
        float corr = mRunningCross / den;
        mCorrelation.store(corr, std::memory_order_relaxed);
    }

    std::mutex mMutex;
    static const int mFftSize = 1024;
    int mFftIndex = 0;
    std::vector<float> mFftInput;
    std::vector<float> mFftReal;
    std::vector<float> mFftImag;
    std::vector<float> mSpectrum;

    LockFreeQueue<float> mAudioQueue;

    std::vector<float> mLufsWindow;
    int mLufsIndex = 0;
    std::atomic<float> mLufs{-100.0f};
    std::atomic<float> mPeak{0.0f};

    std::atomic<float> mCorrelation{1.0f};
    float mRunningL = 0.0f;
    float mRunningR = 0.0f;
    float mRunningCross = 0.0f;
};
