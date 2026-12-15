cmake_minimum_required(VERSION 3.22.1)
project("usbtools_native")

add_library(
    usbtools_native
    SHARED
    native_usb_core.cpp
)

find_library(
    log-lib
    log
)

target_link_libraries(
    usbtools_native
    ${log-lib}
)
