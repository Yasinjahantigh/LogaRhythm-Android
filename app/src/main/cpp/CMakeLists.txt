cmake_minimum_required(VERSION 3.22.1)
project(tinyasr_jni LANGUAGES CXX)

set(TINYASR_RUST_LIBRARY "${CMAKE_CURRENT_SOURCE_DIR}/../tinyasr-prebuilt/${ANDROID_ABI}/libtinyasr.a")
if(NOT EXISTS "${TINYASR_RUST_LIBRARY}")
    message(FATAL_ERROR "Missing TinyASR archive: ${TINYASR_RUST_LIBRARY}")
endif()

add_library(tinyasr STATIC IMPORTED)
set_target_properties(tinyasr PROPERTIES IMPORTED_LOCATION "${TINYASR_RUST_LIBRARY}")
add_library(tinyasr_jni SHARED tinyasr_jni.cpp)

target_compile_options(tinyasr_jni PRIVATE
    -ffunction-sections
    -fdata-sections
    -fvisibility=hidden
)
target_link_options(tinyasr_jni PRIVATE
    -Wl,--gc-sections
    -Wl,--exclude-libs,ALL
    -Wl,--strip-all
)
target_link_libraries(tinyasr_jni tinyasr log android)