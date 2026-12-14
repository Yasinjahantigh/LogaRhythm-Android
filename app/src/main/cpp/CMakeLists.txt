# CMakeLists.txt for Android JNI binding
# Builds libtinyasr_jni.so which wraps the static libtinyasr.a from tinyasr build

cmake_minimum_required(VERSION 3.18.1)
project("tinyasr_jni" LANGUAGES CXX)

# Tinyasr prebuilt library path
# This should point to the directory containing libtinyasr.a and include/tinyasr.h
# Built from: git clone https://github.com/dkaraush/tinyasr.git && cd tinyasr && cargo build --release --features c-api
set(TINYASR_PREBUILT_DIR "${CMAKE_SOURCE_DIR}/../../tinyasr-prebuilt" CACHE PATH "Path to tinyasr prebuilt directory")

# The archive may sit in lib/ (canonical layout) or directly in the prebuilt root.
set(TINYASR_ARCHIVE_CANDIDATES
    "${TINYASR_PREBUILT_DIR}/lib/libtinyasr.a"
    "${TINYASR_PREBUILT_DIR}/libtinyasr.a"
)
set(TINYASR_ARCHIVE "")
foreach(candidate ${TINYASR_ARCHIVE_CANDIDATES})
    if(EXISTS "${candidate}")
        set(TINYASR_ARCHIVE "${candidate}")
        break()
    endif()
endforeach()

# Verify prebuilt exists
if(NOT TINYASR_ARCHIVE)
    message(WARNING "tinyasr prebuilt not found at ${TINYASR_PREBUILT_DIR}/lib/libtinyasr.a")
    message(WARNING "Run: git clone https://github.com/dkaraush/tinyasr.git && cd tinyasr && cargo build --release --features c-api")
    message(WARNING "Then copy target/release/libtinyasr.a and include/tinyasr.h to tinyasr-prebuilt/")
endif()

# Include directories
include_directories(
    "${TINYASR_PREBUILT_DIR}/include"
    "${CMAKE_SOURCE_DIR}/cpp"
)

# Source files
set(SOURCES
    cpp/tinyasr_jni.cpp
)

# Create shared library
add_library(tinyasr_jni SHARED ${SOURCES})

# Link against tinyasr static library and Android log
target_link_libraries(tinyasr_jni
    "${TINYASR_ARCHIVE}"
    log
    android
)

# C++ standard
target_compile_options(tinyasr_jni PRIVATE -std=c++17 -fexceptions -frtti)

# Android ABI targets
# The app/build.gradle.kts splits ABI, so we build for all supported ABIs
# armeabi-v7a, arm64-v8a, x86, x86_64