#include "engine.h"

#include <algorithm>
#include <chrono>
#include <cmath>
#include <deque>
#include <memory>

#include "analyzer.h"
#include "level_tracker.h"
#include "rtltcp_source.h"
#include "sim_source.h"

namespace rakel {

namespace {
double nowSec() {
    using namespace std::chrono;
    return duration<double>(steady_clock::now().time_since_epoch()).count();
}
// Verkliga R820T/R828D-förstärkningssteg (dB), glesat till ≤ ~9 dB mellan stegen.
const double kGainTable[] = {0.0, 8.7, 15.7, 22.9, 29.7, 36.4, 40.2, 44.5, 49.6};
const int kGainCount = 9;
}  // namespace

Engine::Engine() {}
Engine::~Engine() { stop(); }

void Engine::configure(const Config& c) {
    std::lock_guard<std::mutex> l(mu_);
    cfg_ = c;
}
Config Engine::config() const {
    std::lock_guard<std::mutex> l(mu_);
    return cfg_;
}
Status Engine::status() const {
    std::lock_guard<std::mutex> l(mu_);
    return st_;
}
void Engine::publish(const std::function<void(Status&)>& fn) {
    std::lock_guard<std::mutex> l(mu_);
    fn(st_);
}
void Engine::sleepMs(int ms) {
    for (int t = 0; t < ms && !stop_; t += 50)
        std::this_thread::sleep_for(std::chrono::milliseconds(std::min(50, ms - t)));
}

bool Engine::start(bool testMode) {
    stop();
    Config c;
    {
        std::lock_guard<std::mutex> l(mu_);
        c = cfg_;
        st_ = Status();
        st_.running = true;
        st_.testMode = testMode;
        st_.message = testMode ? "Startar testläge…" : "Ansluter till RTL-SDR…";
        st_.spectrumDbm.assign(c.totalChannels(), -150.f);
    }
    stop_ = false;
    running_ = true;
    th_ = std::thread(&Engine::loop, this, c, testMode);
    return true;
}

void Engine::stop() {
    stop_ = true;
    if (th_.joinable()) th_.join();
    running_ = false;
    std::lock_guard<std::mutex> l(mu_);
    st_.running = false;
    st_.connected = false;
    st_.level = 0;
    st_.trend = 0;
}

void Engine::loop(Config cfg, bool test) {
    std::unique_ptr<SampleSource> src;
    if (test) src.reset(new SimSource(cfg));
    else src.reset(new RtlTcpSource(cfg));

    SegmentAnalyzer analyzer(cfg);
    LevelTracker tracker(cfg);

    const int nSeg = cfg.segments();
    const int chPer = cfg.channelsPerSegment();
    const int total = nSeg * chPer;
    const int frames = std::max(1, (int)(cfg.sampleRate * cfg.dwellMs / 1000.0 / cfg.fftSize));
    const size_t nBytes = (size_t)frames * cfg.fftSize * 2;
    std::vector<uint8_t> buf(nBytes);
    std::vector<float> chDbm(total, -150.f), dbfs(chPer);

    // Autogain: startindex närmast önskat värde, tak enligt maxGainDb.
    int gi = 0;
    for (int i = 0; i < kGainCount; ++i)
        if (std::fabs(kGainTable[i] - cfg.gainDb) < std::fabs(kGainTable[gi] - cfg.gainDb)) gi = i;
    int maxGi = 0;
    for (int i = 0; i < kGainCount; ++i)
        if (kGainTable[i] <= cfg.maxGainDb + 0.01) maxGi = i;
    gi = std::min(gi, std::max(maxGi, 0));
    double gain = cfg.autoGain ? kGainTable[gi] : cfg.gainDb;

    int quietSweeps = 0;
    uint64_t sweeps = 0;
    bool connected = false;
    std::deque<std::pair<double, double>> hist;  // (tid, bästa dBm)

    while (!stop_) {
        if (!connected) {
            std::string err;
            if (!src->open(err)) {
                publish([&](Status& s) { s.connected = false; s.message = err; });
                sleepMs(1500);
                continue;
            }
            connected = true;
            src->setGain(gain);
            tracker = LevelTracker(cfg);
            hist.clear();
            std::string info = src->info();
            publish([&](Status& s) { s.connected = true; s.message = info; });
        }

        bool ok = true, clippedNow = false;
        float maxPeak = 0;
        for (int seg = 0; seg < nSeg && !stop_; ++seg) {
            double center = cfg.bandStartHz + (seg + 0.5) * cfg.segmentHz;
            if (!src->tune(center)) { ok = false; break; }
            src->drain(cfg.settleMs);
            if (!src->read(buf.data(), nBytes)) { ok = false; break; }
            analyzer.analyze(buf.data(), nBytes, dbfs.data());
            for (int c = 0; c < chPer; ++c)
                chDbm[seg * chPer + c] = dbfs[c] - (float)gain + (float)cfg.calOffsetDb;
            maxPeak = std::max(maxPeak, analyzer.lastPeak());
            if (cfg.autoGain && analyzer.lastClipFraction() > 0.002f && gi > 0) {
                --gi;
                gain = kGainTable[gi];
                src->setGain(gain);
                clippedNow = true;
            }
        }
        if (stop_) break;
        if (!ok) {
            src->close();
            connected = false;
            publish([&](Status& s) {
                s.connected = false;
                s.level = 0;
                s.message = "Anslutningen till RTL-SDR tappades – försöker igen…";
            });
            sleepMs(500);
            continue;
        }

        // Höj förstärkningen försiktigt när det är tyst (aldrig i närheten av klippning).
        if (cfg.autoGain && !clippedNow && maxPeak < 0.25f) {
            if (++quietSweeps >= 3 && gi < maxGi) {
                ++gi;
                gain = kGainTable[gi];
                src->setGain(gain);
                quietSweeps = 0;
            }
        } else {
            quietSweeps = 0;
        }

        // Brusgolv = median över alla kanaler, starkast = kandidat.
        std::vector<float> tmp(chDbm);
        std::nth_element(tmp.begin(), tmp.begin() + total / 2, tmp.end());
        float noise = tmp[total / 2];
        int bi = (int)(std::max_element(chDbm.begin(), chDbm.end()) - chDbm.begin());
        float best = chDbm[bi];
        float snr = best - noise;

        double t = nowSec();
        int level = tracker.update(best, snr, t);

        // Trend: medel senaste 2 s mot 2-4 s tillbaka.
        hist.emplace_back(t, best);
        while (!hist.empty() && t - hist.front().first > 5.0) hist.pop_front();
        double sr = 0, sp = 0;
        int nr = 0, np = 0;
        for (auto& h : hist) {
            double age = t - h.first;
            if (age <= 2.0) { sr += h.second; ++nr; }
            else if (age <= 4.0) { sp += h.second; ++np; }
        }
        int trend = 0;
        if (level > 0 && nr > 0 && np > 0) {
            double d = sr / nr - sp / np;
            trend = d > 1.5 ? 1 : (d < -1.5 ? -1 : 0);
        }

        ++sweeps;
        float simD = (float)src->simDistance();
        double bestHz = cfg.channelCenterHz(bi);
        publish([&](Status& s) {
            s.level = level;
            s.bestDbm = best;
            s.bestFreqHz = bestHz;
            s.noiseDbm = noise;
            s.snrDb = snr;
            s.trend = trend;
            s.gainDb = (float)gain;
            s.sweeps = sweeps;
            s.simDistanceM = simD;
            s.spectrumDbm = chDbm;
        });
    }
    src->close();
}

}  // namespace rakel
