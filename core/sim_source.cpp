#include "sim_source.h"

#include <algorithm>
#include <cmath>
#include <thread>

namespace rakel {

using Clock = std::chrono::steady_clock;

namespace {
constexpr double kCycleSec = 42.0;   // en hel scen
constexpr double kTxDbm = 37.0;      // ~5 W fordonsradio
constexpr double kFloorDbm = -118.0; // brusgolv per 25 kHz-kanal
constexpr double kPi = 3.14159265358979323846;
}  // namespace

SimSource::SimSource(const Config& c) : cfg_(c), rng_(12345) {}

bool SimSource::open(std::string& err) {
    start_ = Clock::now();
    sampleCount_ = 0;
    err.clear();
    return true;
}

double SimSource::now() const {
    return std::chrono::duration<double>(Clock::now() - start_).count();
}

// Scen (42 s): 0-24 s bilen närmar sig (-112 -> -55 dBm), 24-26 s förbifart,
// 26-38 s bilen avlägsnar sig, 38-42 s tyst. Ny kanal varje varv.
void SimSource::scenario(double t, bool& active, double& dbm, int& cycle) const {
    cycle = (int)(t / kCycleSec);
    double tc = t - cycle * kCycleSec;
    active = true;
    if (tc < 24.0) dbm = -112.0 + 57.0 * (tc / 24.0);
    else if (tc < 26.0) dbm = -55.0;
    else if (tc < 38.0) dbm = -55.0 - 57.0 * ((tc - 26.0) / 12.0);
    else { active = false; dbm = -200.0; }
}

int SimSource::channelForCycle(int cycle) const {
    return (cycle * 37 + 53) % cfg_.totalChannels();
}

double SimSource::simDistance() {
    bool a; double dbm; int cyc;
    scenario(now(), a, dbm, cyc);
    if (!a) return -1.0;
    double fMHz = cfg_.channelCenterHz(channelForCycle(cyc)) / 1e6;
    double pl = kTxDbm - dbm;                          // väglängdsdämpning
    double fspl1m = 20.0 * std::log10(fMHz) - 27.55;   // dämpning vid 1 m
    return std::pow(10.0, (pl - fspl1m) / 30.0);       // exponent 3 (tätort)
}

void SimSource::drain(double ms) {
    sampleCount_ += (int64_t)(ms * cfg_.sampleRate / 1000.0);
    std::this_thread::sleep_for(std::chrono::duration<double, std::milli>(ms));
}

bool SimSource::read(uint8_t* out, size_t n) {
    const auto t0 = Clock::now();
    const double fs = cfg_.sampleRate;
    const size_t ns = n / 2;

    bool active; double dbm; int cyc;
    scenario(now(), active, dbm, cyc);

    // Brus: dBm = dBFS - gain + cal  =>  dBFS = dBm + gain - cal
    double noiseDbfs = kFloorDbm + gain_ - cfg_.calOffsetDb;
    double noiseTot = std::pow(10.0, noiseDbfs / 10.0) * fs / cfg_.channelHz;
    double sigma = std::sqrt(noiseTot / 2.0);

    bool sig = false;
    double amp = 0, off = 0;
    if (active) {
        off = cfg_.channelCenterHz(channelForCycle(cyc)) - center_;
        if (std::fabs(off) < 0.9e6) {
            sig = true;
            double p = std::pow(10.0, (dbm + fade_(rng_) + gain_ - cfg_.calOffsetDb) / 10.0);
            amp = std::sqrt(p / kSub);
        }
    }

    // 16 toner med 1.5 kHz avstånd = ~24 kHz bred signal inom 25 kHz-kanalen.
    double pr[kSub], pi_[kSub], rr[kSub], ri[kSub];
    if (sig) {
        for (int k = 0; k < kSub; ++k) {
            double ph = uni_(rng_) * 2.0 * kPi;
            pr[k] = std::cos(ph); pi_[k] = std::sin(ph);
            double w = 2.0 * kPi * (off + (k - (kSub - 1) / 2.0) * (cfg_.channelHz * 0.06)) / fs;
            rr[k] = std::cos(w); ri[k] = std::sin(w);
        }
    }
    const int64_t frameS = (int64_t)(0.0566667 * fs);  // TETRA-ram
    const int64_t slotS = (int64_t)(0.0141667 * fs);   // en slot

    auto q = [](double v) -> uint8_t {
        int x = (int)std::lround(127.5 + 127.5 * v);
        return (uint8_t)std::clamp(x, 0, 255);
    };

    for (size_t i = 0; i < ns; ++i) {
        double I = gauss_(rng_) * sigma;
        double Q = gauss_(rng_) * sigma;
        if (sig && ((sampleCount_ + (int64_t)i) % frameS) < slotS) {
            double sI = 0, sQ = 0;
            for (int k = 0; k < kSub; ++k) {
                double a = pr[k] * rr[k] - pi_[k] * ri[k];
                double b = pr[k] * ri[k] + pi_[k] * rr[k];
                pr[k] = a; pi_[k] = b;
                sI += a; sQ += b;
            }
            if ((i & 1023) == 0) {
                for (int k = 0; k < kSub; ++k) {
                    double m = 1.0 / std::sqrt(pr[k] * pr[k] + pi_[k] * pi_[k]);
                    pr[k] *= m; pi_[k] *= m;
                }
            }
            I += amp * sI;
            Q += amp * sQ;
        }
        out[2 * i] = q(I);
        out[2 * i + 1] = q(Q);
    }
    sampleCount_ += (int64_t)ns;

    // Håll realtidstakt som en riktig dongel.
    std::this_thread::sleep_until(t0 + std::chrono::duration_cast<Clock::duration>(
                                           std::chrono::duration<double>(ns / fs)));
    return true;
}

}  // namespace rakel
