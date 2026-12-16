// Gränssnitt för IQ-källor: riktig RTL-SDR (via rtl_tcp) eller simulator.
#pragma once
#include <cstddef>
#include <cstdint>
#include <string>

namespace rakel {

class SampleSource {
public:
    virtual ~SampleSource() = default;
    virtual bool open(std::string& err) = 0;
    virtual void close() = 0;
    virtual bool tune(double hz) = 0;
    virtual bool setGain(double db) = 0;
    // Blockerande läsning av exakt n bytes (interleavad uint8 I/Q). false = fel.
    virtual bool read(uint8_t* buf, size_t n) = 0;
    // Kasta bort data under ms millisekunder (PLL-inställning efter frekvensbyte).
    virtual void drain(double ms) = 0;
    virtual std::string info() const = 0;
    // Bara simulatorn: aktuellt avstånd till simulerad bil, annars -1.
    virtual double simDistance() { return -1.0; }
};

}  // namespace rakel
