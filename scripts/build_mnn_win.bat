@echo off
setlocal

set CMAKE=%LOCALAPPDATA%\Android\Sdk\cmake\3.22.1\bin\cmake.exe
set SRC=C:\mnn-work\MNN
set BUILD=C:\mnn-work\build-win

if exist "%BUILD%" rmdir /s /q "%BUILD%"
mkdir "%BUILD%"
cd /d "%BUILD%"

REM 用 MinGW-w64 的 gcc/g++ 和 mingw32-make
set CC=C:\mingw64\bin\gcc.exe
set CXX=C:\mingw64\bin\g++.exe
set PATH=C:\mingw64\bin;%PATH%

echo [1/2] configure (MinGW, Release) ...
"%CMAKE%" -G "MinGW Makefiles" "%SRC%" ^
  -DCMAKE_MAKE_PROGRAM=C:\mingw64\bin\mingw32-make.exe ^
  -DCMAKE_C_COMPILER=%CC% ^
  -DCMAKE_CXX_COMPILER=%CXX% ^
  -DCMAKE_BUILD_TYPE=Release ^
  -DCMAKE_CXX_STANDARD=17 ^
  -DMNN_LOW_MEMORY=ON ^
  -DMNN_BUILD_LLM=ON ^
  -DMNN_SUPPORT_TRANSFORMER_FUSE=ON ^
  -DMNN_SEP_BUILD=OFF ^
  -DMNN_USE_SSE=ON ^
  -DMNN_AVX512=OFF ^
  -DMNN_BUILD_TEST=OFF ^
  -DMNN_BUILD_BENCHMARK=OFF ^
  -DMNN_BUILD_DEMO=OFF ^
  -DMNN_OPENCL=OFF ^
  -DMNN_METAL=OFF ^
  -DMNN_BUILD_OPENCV=OFF ^
  -DMNN_IMGCODECS=OFF ^
  -DMNN_BUILD_DIFFUSION=OFF ^
  -DMNN_BUILD_AUDIO=OFF ^
  -DLLM_SUPPORT_VISION=OFF ^
  -DLLM_SUPPORT_AUDIO=OFF ^
  -DMNN_LLM_BUILD_DEMO=ON
if errorlevel 1 ( echo [ERR] configure failed & exit /b 1 )

echo [2/2] build ...
"%CMAKE%" --build . -j 8
if errorlevel 1 ( echo [ERR] build failed & exit /b 1 )

echo ==== DONE WIN ====
endlocal
