// Motorn: kör mätslingan i en egen tråd och publicerar Status.
#pragma once
#include <atomic>
#include <functional>
#include <mutex>
#include <thread>

#include "types.h"

namespace rakel {

class Engine {
public:
    Engine();
    ~Engine();

    void configure(const Config& c);   // gäller vid nästa start()
    Config config() const;
    bool start(bool testMode);         // testMode = simulerade bilar
    void stop();
    bool running() const { return running_.load(); }
    Status status() const;

private:
    void loop(Config cfg, bool test);
    void publish(const std::function<void(Status&)>& fn);
    void sleepMs(int ms);

    mutable std::mutex mu_;
    Config cfg_;
    Status st_;
    std::thread th_;
    std::atomic<bool> stop_{false};
    std::atomic<bool> running_{false};
};

}  // namespace rakel
