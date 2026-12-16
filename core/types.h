// Gemensamma typer för RAKEL Monitor-kärnan.
#pragma once
#include <cmath>
#include <cstdint>
#include <string>
#include <vector>

namespace rakel {

// RAKEL = TETRA-nät. Terminaler (handburna och fordonsradior) sänder i
// 380-385 MHz (upplänk), basstationer i 390-395 MHz (nedlänk).
// Kanalbredd/kanalraster: 25 kHz, bärvågor på 380.0125 + n*0.025 MHz.
struct Config {
    // --- Band och kanaler ---
    double bandStartHz = 380.0e6;   // 390.0e6 för nedlänk
    double bandStopHz  = 385.0e6;   // 395.0e6 för nedlänk
    double channelHz   = 25.0e3;    // RAKEL-signalbredd
    double segmentHz   = 1.25e6;    // bandbredd som mäts per frekvenssteg
    double sampleRate  = 2.048e6;   // RTL-SDR samplingshastighet

    // --- Signalbehandling ---
    int    fftSize     = 4096;      // 500 Hz per bin vid 2.048 MS/s
    int    groupFfts   = 4;         // FFT:er som medelvärdesbildas (~8 ms)
    double dwellMs     = 70.0;      // mättid per segment (> 1 TETRA-ram = 56.7 ms)
    double settleMs    = 30.0;      // väntetid efter frekvensbyte

    // --- Kalibrering: dBm = dBFS - tunerförstärkning + calOffsetDb ---
    double calOffsetDb = -30.0;     // ungefärligt värde, kalibrera mot känd källa

    // --- Varningsnivåer (dBm i en 25 kHz-kanal) för plupp 1..4 ---
    double levelDbm[4] = {-105.0, -95.0, -85.0, -75.0};
    double minSnrDb    = 6.0;       // minsta marginal över brusgolvet
    double hysteresisDb = 3.0;      // hysteres när nivån sjunker
    double holdSec     = 1.5;       // hålltid innan nivån börjar sjunka
    double releaseSec  = 0.8;       // tid per nedsteg

    // --- Förstärkning ---
    bool   autoGain    = true;
    double gainDb      = 40.2;      // startvärde / fast värde
    double maxGainDb   = 44.5;      // tak för autogain
    int    ppm         = 0;

    // --- rtl_tcp (Android: drivrutinsappen lyssnar på 127.0.0.1:1234) ---
    std::string host   = "127.0.0.1";
    int    port        = 1234;

    int segments() const {
        return (int)std::ceil((bandStopHz - bandStartHz) / segmentHz - 1e-9);
    }
    int channelsPerSegment() const { return (int)std::lround(segmentHz / channelHz); }
    int totalChannels() const { return segments() * channelsPerSegment(); }
    double channelCenterHz(int idx) const { return bandStartHz + (idx + 0.5) * channelHz; }
};

struct Status {
    int      level = 0;             // 0 = ingen, 1..4 = antal tända pluppar
    float    bestDbm = -200.f;      // starkaste kanalen
    double   bestFreqHz = 0;
    float    noiseDbm = -200.f;     // brusgolv (median över kanalerna)
    float    snrDb = 0;
    int      trend = 0;             // +1 närmar sig, -1 avlägsnar sig, 0 stabil
    float    gainDb = 0;
    uint64_t sweeps = 0;
    bool     running = false;
    bool     connected = false;
    bool     testMode = false;
    float    simDistanceM = -1.f;   // bara i testläge
    std::string message;
    std::vector<float> spectrumDbm; // ett värde per 25 kHz-kanal
};

}  // namespace rakel
