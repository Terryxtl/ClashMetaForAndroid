cmake_minimum_required(VERSION 3.0)
project(clash-bridge C)

set(MIHOMO_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../../foss/golang/clash")
if(NOT EXISTS "${MIHOMO_DIR}/.git")
    message(FATAL_ERROR "Initialize the mihomo submodule before building")
endif()
execute_process(COMMAND git rev-parse HEAD WORKING_DIRECTORY "${MIHOMO_DIR}"
                OUTPUT_VARIABLE COMMIT_HASH OUTPUT_STRIP_TRAILING_WHITESPACE)
string(SUBSTRING "${COMMIT_HASH}" 0 7 COMMIT_HASH)
execute_process(COMMAND git branch -r --contains HEAD WORKING_DIRECTORY "${MIHOMO_DIR}"
                OUTPUT_VARIABLE BRANCHES)
# Keep the first containing remote branch, as in previous version strings.
string(REGEX MATCH "^[^\r\n]+" CURRENT_BRANCH "${BRANCHES}")
string(REGEX REPLACE "origin/|[ \t]" "" CURRENT_BRANCH "${CURRENT_BRANCH}")
string(TIMESTAMP COMPILE_TIME "%y%m%d")
set(GIT_VERSION "${CURRENT_BRANCH}_${COMMIT_HASH}_${COMPILE_TIME}")
configure_file(version.h.in "${CMAKE_CURRENT_SOURCE_DIR}/version.h" @ONLY)

set(CMAKE_POSITION_INDEPENDENT_CODE on)
set(CMAKE_C_FLAGS_RELEASE "${CMAKE_C_FLAGS_RELEASE} -O3")

if(CMAKE_BUILD_TYPE STREQUAL "Debug")
    set(GO_BUILD_TYPE Debug)
elseif(CMAKE_BUILD_TYPE MATCHES "^(Release|RelWithDebInfo)$")
    set(GO_BUILD_TYPE Release)
else()
    message(FATAL_ERROR "Unknown build type ${CMAKE_BUILD_TYPE}")
endif()

set(GO_LIB_DIR "${GO_OUTPUT}/${FLAVOR_NAME}${GO_BUILD_TYPE}/${CMAKE_ANDROID_ARCH_ABI}")
include_directories("${GO_LIB_DIR}" "${GO_SOURCE}")
link_directories("${GO_LIB_DIR}")

add_library(bridge SHARED main.c jni_helper.c)
target_link_libraries(bridge log clash)
