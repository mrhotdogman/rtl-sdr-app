#include "analyzer.h"

#include <algorithm>
#include <cmath>

namespace rakel {

SegmentAnalyzer::SegmentAnalyzer(const Config& cfg)
    : cfg_(cfg), fft_(cfg.fftSize), chPer_(cfg.channelsPerSegment()) {
    const int N = cfg_.fftSize;
    const double kPi = 3.14159265358979323846;
    win_.resize(N);
    winPow_ = 0;
    for (int i = 0; i < N; ++i) {  // Hann
        win_[i] = (float)(0.5 - 0.5 * std::cos(2.0 * kPi * i / N));
        winPow_ += (double)win_[i] * win_[i];
    }
    buf_.resize(N);
    binPow_.resize(N);

    // Koppla varje FFT-bin till en 25 kHz-kanal i segmentet.
    binCh_.assign(N, -1);
    const double binHz = cfg_.sampleRate / N;
    const double half = cfg_.segmentHz / 2.0;
    for (int k = 0; k < N; ++k) {
        double off = (k < N / 2 ? k : k - N) * binHz;
        if (off >= -half && off < half) {
            int ch = (int)std::floor((off + half) / cfg_.channelHz);
            binCh_[k] = std::min(std::max(ch, 0), chPer_ - 1);
        }
    }
}

void SegmentAnalyzer::analyze(const uint8_t* iq, size_t nBytes, float* outDbfs) {
    const int N = cfg_.fftSize;
    const size_t ns = nBytes / 2;

    // Statistik (klippning, topp) och DC-medelvärde.
    double sumI = 0, sumQ = 0;
    size_t clipped = 0;
    int maxDev = 0;
    for (size_t i = 0; i < ns; ++i) {
        int a = iq[2 * i], b = iq[2 * i + 1];
        sumI += a;
        sumQ += b;
        if (a == 0 || a == 255) ++clipped;
        if (b == 0 || b == 255) ++clipped;
        maxDev = std::max(maxDev, std::max(std::abs(2 * a - 255), std::abs(2 * b - 255)));
    }
    clip_ = ns ? (float)clipped / (2.0f * ns) : 0.f;
    peak_ = maxDev / 255.0f;
    const float mi = ns ? (float)(sumI / ns) : 127.5f;
    const float mq = ns ? (float)(sumQ / ns) : 127.5f;
    const float inv = 1.0f / 127.5f;

    std::vector<double> acc(chPer_, 0.0), best(chPer_, 0.0);
    int g = 0;
    bool anyGroup = false;
    const size_t frames = ns / N;
    const double norm = 1.0 / ((double)N * winPow_);

    for (size_t f = 0; f < frames; ++f) {
        const uint8_t* p = iq + 2 * f * (size_t)N;
        for (int i = 0; i < N; ++i) {
            buf_[i] = {((float)p[2 * i] - mi) * inv * win_[i],
                       ((float)p[2 * i + 1] - mq) * inv * win_[i]};
        }
        fft_.forward(buf_.data());
        for (int k = 0; k < N; ++k) {
            binPow_[k] = (float)((double)(buf_[k].real() * buf_[k].real() +
                                          buf_[k].imag() * buf_[k].imag()) * norm);
        }
        // DC-spiken (RTL-SDR) ersätts med grannvärde.
        float ref = 0.5f * (binPow_[3] + binPow_[N - 3]);
        binPow_[0] = binPow_[1] = binPow_[2] = ref;
        binPow_[N - 1] = binPow_[N - 2] = ref;

        for (int k = 0; k < N; ++k)
            if (binCh_[k] >= 0) acc[binCh_[k]] += binPow_[k];

        if (++g == cfg_.groupFfts) {
            for (int c = 0; c < chPer_; ++c) {
                best[c] = std::max(best[c], acc[c] / g);
                acc[c] = 0;
            }
            g = 0;
            anyGroup = true;
        }
    }
    if (g > 0 && !anyGroup)
        for (int c = 0; c < chPer_; ++c) best[c] = acc[c] / g;

    for (int c = 0; c < chPer_; ++c)
        outDbfs[c] = (float)(10.0 * std::log10(std::max(best[c], 1e-14)));
}

}  // namespace rakel
