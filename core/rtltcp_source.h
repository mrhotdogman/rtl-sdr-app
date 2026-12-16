// IQ-källa via rtl_tcp-protokollet. På Android startar man en rtl_tcp-driver
// (t.ex. "RTL-SDR driver" / marto.rtl_tcp_andro) som äger USB-donglen och
// lyssnar på 127.0.0.1:1234. Fungerar även mot rtl_tcp på en dator.
#pragma once
#include <string>
#include <vector>

#include "source.h"
#include "types.h"

namespace rakel {

class RtlTcpSource : public SampleSource {
public:
    explicit RtlTcpSource(const Config& c) : cfg_(c) {}
    ~RtlTcpSource() override { close(); }
    bool open(std::string& err) override;
    void close() override;
    bool tune(double hz) override;
    bool setGain(double db) override;
    bool read(uint8_t* buf, size_t n) override;
    void drain(double ms) override;
    std::string info() const override;

private:
    bool sendCmd(uint8_t cmd, uint32_t param);
    bool readFull(uint8_t* b, size_t n, int timeoutMs);

    Config cfg_;
    int fd_ = -1;
    uint32_t tunerType_ = 0;
    std::vector<uint8_t> scratch_ = std::vector<uint8_t>(65536);
};

}  // namespace rakel
