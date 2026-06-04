#include "FFTAnalysisEngine.h"
#include <cmath>
#include <algorithm>
#include <chrono>

constexpr float PI = 3.14159265358979323846f;

FFTAnalysisEngine::FFTAnalysisEngine(int fftSize) : mFftSize(fftSize), mFftIndex(0) {
    mFftInput.resize(mFftSize, 0.0f);
    mThreadInput.resize(mFftSize, 0.0f);
    mFftReal.resize(mFftSize, 0.0f);
    mFftImag.resize(mFftSize, 0.0f);
    mSpectrum.resize(mFftSize / 2, -100.0f);
    mRunning.store(true);
    mWorkerThread = std::thread(&FFTAnalysisEngine::workerLoop, this);
}

FFTAnalysisEngine::~FFTAnalysisEngine() {
    mRunning.store(false);
    if (mWorkerThread.joinable()) {
        mWorkerThread.join();
    }
}

void FFTAnalysisEngine::process(float sample) {
    mFftInput[mFftIndex] = sample;
    mFftIndex++;
    if (mFftIndex >= mFftSize) {
        if (!mFftDataReady.load(std::memory_order_relaxed)) {
            std::copy(mFftInput.begin(), mFftInput.end(), mThreadInput.begin());
            mFftDataReady.store(true, std::memory_order_release);
        }
        mFftIndex = 0;
    }
}

std::vector<float> FFTAnalysisEngine::getSpectrum() {
    return mSpectrum;
}

void FFTAnalysisEngine::workerLoop() {
    while (mRunning.load(std::memory_order_relaxed)) {
        if (mFftDataReady.load(std::memory_order_acquire)) {
            performFft();
            mFftDataReady.store(false, std::memory_order_release);
        } else {
            std::this_thread::sleep_for(std::chrono::milliseconds(2));
        }
    }
}

void FFTAnalysisEngine::performFft() {
    // Windowing (Hann)
    for (int i = 0; i < mFftSize; i++) {
        float window = 0.5f * (1.0f - cosf(2.0f * PI * i / (mFftSize - 1)));
        mFftReal[i] = mThreadInput[i] * window;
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

    // Compute magnitudes
    for (int i = 0; i < mFftSize / 2; i++) {
        float mag = std::sqrt(mFftReal[i] * mFftReal[i] + mFftImag[i] * mFftImag[i]);
        mag = mag / (mFftSize / 2.0f);
        float db = 20.0f * std::log10(mag + 1e-6f);
        mSpectrum[i] = db;
    }
}
