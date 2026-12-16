#include "rtltcp_source.h"

#include <arpa/inet.h>
#include <errno.h>
#include <fcntl.h>
#include <netinet/in.h>
#include <netinet/tcp.h>
#include <poll.h>
#include <sys/socket.h>
#include <unistd.h>

#include <chrono>
#include <cmath>
#include <cstring>

namespace rakel {

using Clock = std::chrono::steady_clock;

bool RtlTcpSource::open(std::string& err) {
    close();
    fd_ = ::socket(AF_INET, SOCK_STREAM, 0);
    if (fd_ < 0) { err = "Kunde inte skapa socket"; return false; }

    sockaddr_in addr{};
    addr.sin_family = AF_INET;
    addr.sin_port = htons((uint16_t)cfg_.port);
    if (inet_pton(AF_INET, cfg_.host.c_str(), &addr.sin_addr) != 1) {
        err = "Ogiltig adress: " + cfg_.host;
        close();
        return false;
    }

    int flags = fcntl(fd_, F_GETFL, 0);
    fcntl(fd_, F_SETFL, flags | O_NONBLOCK);
    int r = ::connect(fd_, (sockaddr*)&addr, sizeof(addr));
    if (r < 0 && errno != EINPROGRESS) {
        err = "Ingen RTL-SDR-drivrutin hittades på " + cfg_.host + ":" + std::to_string(cfg_.port);
        close();
        return false;
    }
    if (r < 0) {
        pollfd p{fd_, POLLOUT, 0};
        int pr = ::poll(&p, 1, 2000);
        int soerr = 0;
        socklen_t sl = sizeof(soerr);
        if (pr <= 0 || getsockopt(fd_, SOL_SOCKET, SO_ERROR, &soerr, &sl) != 0 || soerr != 0) {
            err = "Starta RTL-SDR-drivrutinen (rtl_tcp på " + cfg_.host + ":" +
                  std::to_string(cfg_.port) + ")";
            close();
            return false;
        }
    }
    fcntl(fd_, F_SETFL, flags);

    int one = 1;
    setsockopt(fd_, IPPROTO_TCP, TCP_NODELAY, &one, sizeof(one));
    int rb = 1 << 20;
    setsockopt(fd_, SOL_SOCKET, SO_RCVBUF, &rb, sizeof(rb));

    uint8_t hdr[12];
    if (!readFull(hdr, 12, 3000) || std::memcmp(hdr, "RTL0", 4) != 0) {
        err = "Svar från porten är inte rtl_tcp (ingen RTL0-header)";
        close();
        return false;
    }
    tunerType_ = ((uint32_t)hdr[4] << 24) | ((uint32_t)hdr[5] << 16) |
                 ((uint32_t)hdr[6] << 8) | hdr[7];

    bool ok = sendCmd(0x02, (uint32_t)cfg_.sampleRate) &&  // samplingshastighet
              sendCmd(0x03, 1) &&                           // manuell förstärkning
              sendCmd(0x08, 0);                             // RTL-AGC av
    if (ok && cfg_.ppm != 0) ok = sendCmd(0x05, (uint32_t)cfg_.ppm);
    if (!ok) {
        err = "Kunde inte konfigurera rtl_tcp";
        close();
        return false;
    }
    return true;
}

void RtlTcpSource::close() {
    if (fd_ >= 0) {
        ::close(fd_);
        fd_ = -1;
    }
}

bool RtlTcpSource::sendCmd(uint8_t cmd, uint32_t param) {
    if (fd_ < 0) return false;
    uint8_t b[5] = {cmd, (uint8_t)(param >> 24), (uint8_t)(param >> 16),
                    (uint8_t)(param >> 8), (uint8_t)param};
    return ::send(fd_, b, 5, MSG_NOSIGNAL) == 5;
}

bool RtlTcpSource::tune(double hz) { return sendCmd(0x01, (uint32_t)std::llround(hz)); }

bool RtlTcpSource::setGain(double db) {
    return sendCmd(0x04, (uint32_t)std::lround(db * 10.0));  // tiondels dB
}

bool RtlTcpSource::readFull(uint8_t* b, size_t n, int timeoutMs) {
    size_t got = 0;
    while (got < n) {
        pollfd p{fd_, POLLIN, 0};
        int pr = ::poll(&p, 1, timeoutMs);
        if (pr < 0 && errno == EINTR) continue;
        if (pr <= 0) return false;
        ssize_t r = ::recv(fd_, b + got, n - got, 0);
        if (r <= 0) return false;
        got += (size_t)r;
    }
    return true;
}

bool RtlTcpSource::read(uint8_t* buf, size_t n) { return readFull(buf, n, 2000); }

void RtlTcpSource::drain(double ms) {
    if (fd_ < 0) return;
    const auto end = Clock::now() + std::chrono::duration_cast<Clock::duration>(
                                        std::chrono::duration<double, std::milli>(ms));
    for (;;) {
        auto left = std::chrono::duration_cast<std::chrono::milliseconds>(end - Clock::now()).count();
        if (left <= 0) break;
        pollfd p{fd_, POLLIN, 0};
        int pr = ::poll(&p, 1, (int)left);
        if (pr < 0 && errno == EINTR) continue;
        if (pr <= 0) break;
        if (::recv(fd_, scratch_.data(), scratch_.size(), 0) <= 0) break;
    }
}

std::string RtlTcpSource::info() const {
    const char* t = "okänd tuner";
    switch (tunerType_) {
        case 1: t = "E4000"; break;
        case 2: t = "FC0012"; break;
        case 3: t = "FC0013"; break;
        case 4: t = "FC2580"; break;
        case 5: t = "R820T"; break;   // RTL-SDR Blog V3
        case 6: t = "R828D"; break;   // RTL-SDR Blog V4
    }
    return std::string("RTL-SDR ansluten (") + t + ")";
}

}  // namespace rakel
