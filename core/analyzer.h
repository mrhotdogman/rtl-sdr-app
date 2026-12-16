// Mäter effekt per 25 kHz RAKEL-kanal inom ett frekvenssegment.
#pragma once
#include <complex>
#include <cstddef>
#include <cstdint>
#include <vector>

#include "fft.h"
#include "types.h"

namespace rakel {

class SegmentAnalyzer {
public:
    explicit SegmentAnalyzer(const Config& cfg);

    // iq: interleavad uint8 I/Q, nBytes byte. outDbfs: channelsPerSegment värden.
    // Effekten är max-hold över korta medelvärden så att TDMA-bursts fångas.
    // 0 dBFS = komplext sampel med |z|^2 = 1.
    void analyze(const uint8_t* iq, size_t nBytes, float* outDbfs);

    float lastClipFraction() const { return clip_; }  // andel klippta bytes
    float lastPeak() const { return peak_; }          // 0..1 av full skala

private:
    Config cfg_;
    FFT fft_;
    int chPer_;
    double winPow_ = 0;
    std::vector<float> win_;
    std::vector<int> binCh_;
    std::vector<std::complex<float>> buf_;
    std::vector<float> binPow_;
    float clip_ = 0, peak_ = 0;
};

}  // namespace rakel
