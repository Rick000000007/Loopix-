#pragma once

#include <vector>
#include <thread>
#include <atomic>

class FFTAnalysisEngine {
public:
    FFTAnalysisEngine(int fftSize = 2048);
    ~FFTAnalysisEngine();

    void process(float sample);
    std::vector<float> getSpectrum();

private:
    void performFft();
    void workerLoop();

    int mFftSize;
    int mFftIndex;
    std::vector<float> mFftInput;
    std::vector<float> mThreadInput;
    std::vector<float> mFftReal;
    std::vector<float> mFftImag;
    std::vector<float> mSpectrum;
    
    std::atomic<bool> mFftDataReady{false};
    std::atomic<bool> mRunning{true};
    std::thread mWorkerThread;
};
