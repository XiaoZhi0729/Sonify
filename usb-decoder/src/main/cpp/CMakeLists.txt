cmake_minimum_required(VERSION 3.22.1)
project(sonify_usb_decoders LANGUAGES C CXX)

# Build from pinned source: no prebuilt binaries and no shared FLAC symbols that
# could bind to the existing FFmpeg extension's private libFLAC copy.
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
set(CMAKE_C_VISIBILITY_PRESET hidden)
set(CMAKE_CXX_VISIBILITY_PRESET hidden)
set(CMAKE_VISIBILITY_INLINES_HIDDEN ON)
set(BUILD_CXXLIBS OFF CACHE BOOL "" FORCE)
set(BUILD_PROGRAMS OFF CACHE BOOL "" FORCE)
set(BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(BUILD_TESTING OFF CACHE BOOL "" FORCE)
set(BUILD_DOCS OFF CACHE BOOL "" FORCE)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(WITH_OGG OFF CACHE BOOL "" FORCE)
set(INSTALL_MANPAGES OFF CACHE BOOL "" FORCE)
set(INSTALL_CMAKE_CONFIG_MODULE OFF CACHE BOOL "" FORCE)
set(INSTALL_PKGCONFIG_MODULES OFF CACHE BOOL "" FORCE)
add_subdirectory(vendor/flac EXCLUDE_FROM_ALL)

set(ALAC_DIR ${CMAKE_CURRENT_SOURCE_DIR}/vendor/alac/codec)
add_library(sonify_usb_decoders SHARED
    flac_jni.cc flac_parser.cc alac_jni.cpp
    ${ALAC_DIR}/ALACDecoder.cpp
    ${ALAC_DIR}/ALACBitUtilities.c
    ${ALAC_DIR}/EndianPortable.c
    ${ALAC_DIR}/ag_dec.c
    ${ALAC_DIR}/dp_dec.c
    ${ALAC_DIR}/matrix_dec.c)
target_include_directories(sonify_usb_decoders PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR} ${ALAC_DIR}
    ${CMAKE_CURRENT_SOURCE_DIR}/vendor/flac/include)
target_compile_features(sonify_usb_decoders PRIVATE cxx_std_17)
# Apple's 2011 endian helper only autodetects x86. Both Android ABIs are
# little-endian; leaving this undefined would parse ALAC cookies incorrectly.
target_compile_definitions(sonify_usb_decoders PRIVATE
    FLAC__NO_DLL TARGET_RT_LITTLE_ENDIAN=1 TARGET_RT_BIG_ENDIAN=0)
target_compile_options(sonify_usb_decoders PRIVATE -fvisibility=hidden -fno-strict-aliasing)
target_link_options(sonify_usb_decoders PRIVATE
    -Wl,--exclude-libs,ALL -Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384)
target_link_libraries(sonify_usb_decoders PRIVATE FLAC log)
