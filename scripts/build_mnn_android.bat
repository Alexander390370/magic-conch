@echo off
setlocal enabledelayedexpansion

set NDK=%LOCALAPPDATA%\Android\Sdk\ndk\27.2.12479018
set CMAKE=%LOCALAPPDATA%\Android\Sdk\cmake\3.22.1\bin\cmake.exe
set SRC=C:\mnn-work\MNN
set BUILD=C:\mnn-work\build-android

if not exist "%CMAKE%" ( echo [ERR] cmake not found & exit /b 1 )
if not exist "%NDK%\build\cmake\android.toolchain.cmake" ( echo [ERR] NDK toolchain not found & exit /b 1 )

if exist "%BUILD%" rmdir /s /q "%BUILD%"
mkdir "%BUILD%"
cd /d "%BUILD%"

echo [1/2] configure ...
"%CMAKE%" -G Ninja "%SRC%" ^
  -DCMAKE_MAKE_PROGRAM="%LOCALAPPDATA%\Android\Sdk\cmake\3.22.1\bin\ninja.exe" ^
  -DCMAKE_TOOLCHAIN_FILE="%NDK%\build\cmake\android.toolchain.cmake" ^
  -DCMAKE_BUILD_TYPE=Release ^
  -DANDROID_ABI=arm64-v8a ^
  -DANDROID_STL=c++_static ^
  -DANDROID_NATIVE_API_LEVEL=android-26 ^
  -DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON ^
  -DMNN_LOW_MEMORY=ON ^
  -DMNN_BUILD_LLM=ON ^
  -DMNN_BUILD_FOR_ANDROID_COMMAND=ON ^
  -DMNN_SUPPORT_TRANSFORMER_FUSE=ON ^
  -DMNN_ARM82=ON ^
  -DMNN_SEP_BUILD=OFF ^
  -DMNN_USE_LOGCAT=OFF ^
  -DMNN_USE_SSE=OFF ^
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
  -DCMAKE_SHARED_LINKER_FLAGS="-Wl,-z,max-page-size=16384" ^
  -DCMAKE_INSTALL_PREFIX="%BUILD%\install"
if errorlevel 1 ( echo [ERR] configure failed & exit /b 1 )

echo [2/2] build ...
"%CMAKE%" --build . -j 8
if errorlevel 1 ( echo [ERR] build failed & exit /b 1 )

echo ==== DONE ====
dir /b "%BUILD%\*.so" 2>nul
endlocal
