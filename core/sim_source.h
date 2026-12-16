// Testläge: simulerar en RAKEL-radio i en bil som kommer närmare och sedan
// kör förbi. Genererar riktiga IQ-sampel (brus + 25 kHz bred burst-signal i
// TETRA-rytm, 1 slot av 4 per 56.7 ms ram) som går genom hela detektorkedjan,
// inklusive autogain och klippning. Testar alltså både appen och kedjan.
#pragma once
#include <chrono>
#include <random>

#include "source.h"
#include "types.h"

namespace rakel {

class SimSource : public SampleSource {
public:
    explicit SimSource(const Config& c);
    bool open(std::string& err) override;
    void close() override {}
    bool tune(double hz) override { center_ = hz; return true; }
    bool setGain(double db) override { gain_ = db; return true; }
    bool read(uint8_t* buf, size_t n) override;
    void drain(double ms) override;
    std::string info() const override { return "Simulator (testläge)"; }
    double simDistance() override;

private:
    void scenario(double t, bool& active, double& dbm, int& cycle) const;
    int channelForCycle(int cycle) const;
    double now() const;

    static constexpr int kSub = 16;
    Config cfg_;
    double center_ = 0, gain_ = 40.0;
    std::chrono::steady_clock::time_point start_;
    int64_t sampleCount_ = 0;
    std::mt19937 rng_;
    std::normal_distribution<double> gauss_{0.0, 1.0};
    std::normal_distribution<double> fade_{0.0, 1.5};
    std::uniform_real_distribution<double> uni_{0.0, 1.0};
};

}  // namespace rakel
