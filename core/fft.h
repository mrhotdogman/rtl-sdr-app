// Liten radix-2 FFT (in-place, float).
#pragma once
#include <complex>
#include <utility>
#include <vector>

namespace rakel {

class FFT {
public:
    explicit FFT(int n) : n_(n), rev_(n), cs_(n / 2), sn_(n / 2) {
        int bits = 0;
        while ((1 << bits) < n) ++bits;
        for (int i = 0; i < n; ++i) {
            int r = 0;
            for (int b = 0; b < bits; ++b)
                if (i & (1 << b)) r |= 1 << (bits - 1 - b);
            rev_[i] = r;
        }
        const double kPi = 3.14159265358979323846;
        for (int i = 0; i < n / 2; ++i) {
            double a = -2.0 * kPi * i / n;
            cs_[i] = (float)std::cos(a);
            sn_[i] = (float)std::sin(a);
        }
    }

    // re/im: interleavad komplex data, n_ element
    void forward(std::complex<float>* x) const {
        float* d = reinterpret_cast<float*>(x);
        for (int i = 0; i < n_; ++i) {
            int j = rev_[i];
            if (j > i) {
                std::swap(d[2 * i], d[2 * j]);
                std::swap(d[2 * i + 1], d[2 * j + 1]);
            }
        }
        for (int len = 2; len <= n_; len <<= 1) {
            int half = len >> 1, step = n_ / len;
            for (int i = 0; i < n_; i += len) {
                for (int k = 0; k < half; ++k) {
                    float wr = cs_[k * step], wi = sn_[k * step];
                    int a = 2 * (i + k), b = 2 * (i + k + half);
                    float tr = d[b] * wr - d[b + 1] * wi;
                    float ti = d[b] * wi + d[b + 1] * wr;
                    d[b] = d[a] - tr;
                    d[b + 1] = d[a + 1] - ti;
                    d[a] += tr;
                    d[a + 1] += ti;
                }
            }
        }
    }

    int size() const { return n_; }

private:
    int n_;
    std::vector<int> rev_;
    std::vector<float> cs_, sn_;
};

}  // namespace rakel
