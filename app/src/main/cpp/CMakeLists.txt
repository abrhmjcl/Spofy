cmake_minimum_required(VERSION 3.22.1)
project("loomplay_dsp" LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

add_library(loomplay_dsp SHARED
    AudioBusEngine.cpp
)

find_library(log-lib log)
target_link_libraries(loomplay_dsp ${log-lib})
