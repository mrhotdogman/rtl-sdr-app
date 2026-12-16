// Omvandlar uppmätt effekt till 0-4 pluppar med hysteres och hålltid.
#pragma once
#include <algorithm>

#include "types.h"

namespace rakel {

class LevelTracker {
public:
    explicit LevelTracker(const Config& c) : cfg_(c) {}

    int update(double bestDbm, double snrDb, double nowSec) {
        int raw = 0;
        if (snrDb >= cfg_.minSnrDb) {
            for (int i = 0; i < 4; ++i) {
                double thr = cfg_.levelDbm[i] - (level_ > i ? cfg_.hysteresisDb : 0.0);
                if (bestDbm >= thr) raw = i + 1; else break;
            }
        }
        if (raw >= level_) {            // upp: direkt
            level_ = raw;
            lastSupport_ = nowSec;
        } else if (nowSec - lastSupport_ >= cfg_.holdSec) {  // ner: ett steg i taget
            level_ = std::max(raw, level_ - 1);
            lastSupport_ = nowSec - (cfg_.holdSec - cfg_.releaseSec);
        }
        return level_;
    }

    int level() const { return level_; }

private:
    Config cfg_;
    int level_ = 0;
    double lastSupport_ = 0;
};

}  // namespace rakel
