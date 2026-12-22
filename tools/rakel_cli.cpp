// Kommandoradsverktyg för att köra kärnan på en dator.
//   rakel_cli --test --seconds 45 --selftest     (simulerade bilar)
//   rakel_cli --host 127.0.0.1 --port 1234       (riktig RTL-SDR via rtl_tcp)
#include <chrono>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <string>
#include <thread>

#include "../core/engine.h"

int main(int argc, char** argv) {
    rakel::Config cfg;
    bool test = false, selftest = false, downlink = false;
    double seconds = 0;
    for (int i = 1; i < argc; ++i) {
        std::string a = argv[i];
        if (a == "--test") test = true;
        else if (a == "--selftest") selftest = true;
        else if (a == "--downlink") downlink = true;
        else if (a == "--host" && i + 1 < argc) cfg.host = argv[++i];
        else if (a == "--port" && i + 1 < argc) cfg.port = atoi(argv[++i]);
        else if (a == "--seconds" && i + 1 < argc) seconds = atof(argv[++i]);
        else if (a == "--cal" && i + 1 < argc) cfg.calOffsetDb = atof(argv[++i]);
        else if (a == "--start" && i + 1 < argc) cfg.bandStartHz = atof(argv[++i]) * 1e6;
        else if (a == "--stop" && i + 1 < argc) cfg.bandStopHz = atof(argv[++i]) * 1e6;
        else if (a == "--channel" && i + 1 < argc) cfg.channelHz = atof(argv[++i]) * 1e3;
        else {
            printf("Användning: %s [--test] [--selftest] [--seconds S] [--host H] [--port P] [--cal dB] [--downlink] [--start MHz --stop MHz --channel kHz]\n", argv[0]);
            return 2;
        }
    }
    if (downlink) { cfg.bandStartHz = 390e6; cfg.bandStopHz = 395e6; }
    if (selftest) { test = true; if (seconds <= 0) seconds = 44.5; }

    rakel::Engine eng;
    eng.configure(cfg);
    eng.start(test);

    bool seen[5] = {false, false, false, false, false};
    int lastLevel = 0, finalLevel = 0;
    bool badOrder = false;
    auto t0 = std::chrono::steady_clock::now();
    for (;;) {
        std::this_thread::sleep_for(std::chrono::milliseconds(500));
        double t = std::chrono::duration<double>(std::chrono::steady_clock::now() - t0).count();
        auto s = eng.status();
        static const char* dots[5] = {"○○○○", "●○○○", "●●○○", "●●●○", "●●●●"};
        const char* tr = s.trend > 0 ? "närmar" : (s.trend < 0 ? "avlägsnar" : "stabil");
        printf("t=%5.1fs [%s] N%d  %7.1f dBm  %.4f MHz  SNR %5.1f dB  brus %6.1f  gain %4.1f  %-9s",
               t, dots[s.level], s.level, s.bestDbm, s.bestFreqHz / 1e6, s.snrDb, s.noiseDbm,
               s.gainDb, tr);
        if (s.simDistanceM >= 0) printf("  sim-avstånd %6.0f m", s.simDistanceM);
        printf("  | %s\n", s.message.c_str());
        fflush(stdout);

        if (s.sweeps > 0) {
            seen[s.level] = true;
            if (s.level > lastLevel + 1) badOrder = true;  // pluppar ska tändas stegvis
            lastLevel = s.level;
            finalLevel = s.level;
        }
        if (seconds > 0 && t >= seconds) break;
    }
    eng.stop();

    if (selftest) {
        bool ok = seen[1] && seen[2] && seen[3] && seen[4] && !badOrder && finalLevel == 0;
        printf("\nSJÄLVTEST: nivå1=%d nivå2=%d nivå3=%d nivå4=%d stegvis=%s slutnivå=%d  =>  %s\n",
               seen[1], seen[2], seen[3], seen[4], badOrder ? "NEJ" : "ja", finalLevel,
               ok ? "GODKÄNT" : "MISSLYCKADES");
        return ok ? 0 : 1;
    }
    return 0;
}
