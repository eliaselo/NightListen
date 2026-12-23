cmake_minimum_required(VERSION 3.22)
project(nightlisten C CXX)
set(CMAKE_CXX_STANDARD 17)
# Rubber Band 4.0.0, unchanged, built as one file. See rubberband/COPYING (GPL).
add_library(nightlisten SHARED stretch.cpp rubberband/single/RubberBandSingle.cpp)
target_include_directories(nightlisten PRIVATE rubberband)
target_compile_options(nightlisten PRIVATE -O3 -ffast-math -fvisibility=hidden -w)

# eSpeak NG (commit 10da8e2), unchanged, for the Amharic voice. See espeak-ng/COPYING (GPL).
# Its data in assets/espeak-ng-data holds only Amharic, and English for names inside Amharic text.
file(GLOB ESPEAK espeak-ng/src/*.c espeak-ng/ucd/*.c)
add_library(amharic SHARED amharic.c ${ESPEAK})
target_include_directories(amharic PRIVATE espeak-ng/config espeak-ng/include espeak-ng/ucd/include espeak-ng/src)
target_compile_definitions(amharic PRIVATE LIBESPEAK_NG_EXPORT=1 PATH_ESPEAK_DATA="")
target_compile_options(amharic PRIVATE -O2 -fwrapv -fvisibility=hidden -w)
target_link_libraries(amharic PRIVATE m)
