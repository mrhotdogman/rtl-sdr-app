cmake_minimum_required(VERSION 3.16)
project(rakel_monitor CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
if(NOT CMAKE_BUILD_TYPE)
  set(CMAKE_BUILD_TYPE Release)
endif()

# Kärnan (delas med Android-bygget)
add_library(rakelcore STATIC
  core/engine.cpp core/analyzer.cpp core/sim_source.cpp core/rtltcp_source.cpp)
find_package(Threads REQUIRED)
target_link_libraries(rakelcore PUBLIC Threads::Threads)
target_include_directories(rakelcore PUBLIC core)

# Kommandoradsverktyg för test på dator
add_executable(rakel_cli tools/rakel_cli.cpp)
target_link_libraries(rakel_cli rakelcore)

enable_testing()
add_test(NAME simulator_selftest COMMAND rakel_cli --selftest)
