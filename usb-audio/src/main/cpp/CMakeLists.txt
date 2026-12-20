cmake_minimum_required(VERSION 3.22.1)
project(usbnative LANGUAGES CXX)
add_library(usbnative SHARED usb_native.cpp)
target_compile_features(usbnative PRIVATE cxx_std_17)
target_link_libraries(usbnative PRIVATE log)
target_link_options(usbnative PRIVATE -Wl,-z,max-page-size=16384)

# Write-driven (decent-player / md3Music) bit-perfect engine -- independent of usbnative so the
# classic UsbIsoStreamEngine path is untouched. write-driven = native submitPcmToUrbs + backpressure.
add_library(writedriven SHARED write_driven_output.cpp)
target_compile_features(writedriven PRIVATE cxx_std_17)
target_link_libraries(writedriven PRIVATE log)
target_link_options(writedriven PRIVATE -Wl,-z,max-page-size=16384)
