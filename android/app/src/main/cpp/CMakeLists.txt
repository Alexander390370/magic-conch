cmake_minimum_required(VERSION 3.22.1)
project("conch")

# 预编译的 libMNN.so（含 LLM 引擎），由 scripts/build_mnn_android*.bat 产出，
# 放到 jniLibs 下按 ABI 分目录：arm64-v8a/ 和 x86_64/
set(JNI_LIBS "${CMAKE_SOURCE_DIR}/../jniLibs/${ANDROID_ABI}")

# MNN 源码根目录（只为取头文件）。默认读环境变量 MNN_SOURCE_ROOT，
# 克隆到别处时用它指过去。
if(DEFINED ENV{MNN_SOURCE_ROOT})
    set(MNN_SRC_ROOT "$ENV{MNN_SOURCE_ROOT}")
else()
    set(MNN_SRC_ROOT "${CMAKE_SOURCE_DIR}/../../mnn")
endif()
message(STATUS "MNN source root: ${MNN_SRC_ROOT}")

if(NOT EXISTS "${MNN_SRC_ROOT}/include/MNN/expr/Expr.hpp")
    message(FATAL_ERROR
        "找不到 MNN 头文件：${MNN_SRC_ROOT}/include\n"
        "请先克隆 MNN 源码并设置环境变量 MNN_SOURCE_ROOT，例如：\n"
        "  git clone --depth 1 https://github.com/alibaba/MNN.git C:/mnn-work/MNN\n"
        "  set MNN_SOURCE_ROOT=C:/mnn-work/MNN")
endif()

add_library(conch SHARED conch_jni.cpp)

target_include_directories(conch PRIVATE
    "${MNN_SRC_ROOT}/include"
    "${MNN_SRC_ROOT}/transformers/llm/engine/include"
)

target_compile_options(conch PRIVATE -std=c++17 -fno-exceptions -fno-rtti)

add_library(MNN SHARED IMPORTED)
set_target_properties(MNN PROPERTIES
    IMPORTED_LOCATION "${JNI_LIBS}/libMNN.so"
)

target_link_options(conch PRIVATE "-Wl,-z,max-page-size=16384")
target_link_libraries(conch PRIVATE android log MNN)
