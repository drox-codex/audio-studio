cmake_minimum_required(VERSION 3.22.1)
project(audiostudio_engine LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

find_package(oboe REQUIRED CONFIG)

add_library(audiostudio_engine SHARED
    AudioEngine.cpp
    JniBridge.cpp
)

target_include_directories(audiostudio_engine PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}
    ${CMAKE_CURRENT_SOURCE_DIR}/third_party/signalsmith-stretch/include
    ${CMAKE_CURRENT_SOURCE_DIR}/third_party/signalsmith-linear/include
)

target_link_libraries(audiostudio_engine
    oboe::oboe
    log
    android
)
