cmake_minimum_required(VERSION 3.22)
project(nightlisten CXX)
set(CMAKE_CXX_STANDARD 17)
# Rubber Band 4.0.0, unchanged, built as one file. See rubberband/COPYING (GPL).
add_library(nightlisten SHARED stretch.cpp rubberband/single/RubberBandSingle.cpp)
target_include_directories(nightlisten PRIVATE rubberband)
target_compile_options(nightlisten PRIVATE -O3 -ffast-math -fvisibility=hidden -w)
