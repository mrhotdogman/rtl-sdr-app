cmake_minimum_required(VERSION 3.18)
project(rakelcore CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# Delad C++-kärna: rakel-monitor/core
set(CORE ${CMAKE_CURRENT_SOURCE_DIR}/../../../../../core)

add_library(rakelcore SHARED
    jni_bridge.cpp
    ${CORE}/engine.cpp
    ${CORE}/analyzer.cpp
    ${CORE}/sim_source.cpp
    ${CORE}/rtltcp_source.cpp)

target_include_directories(rakelcore PRIVATE ${CORE})
target_link_libraries(rakelcore log)
