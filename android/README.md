# 神奇海螺 🐚

一个基于 **MNN-Pocket-0.3B** 的安卓离线问答 App。问它任何问题，它都会一本正经地给你一个荒诞的答案。

灵感来自《海绵宝宝》里的神奇海螺——小模型「胡言乱语」的属性，正好做成一个搞笑软件。

## 为什么是 0.3B

模型实测数据（26 道题横评）：

| 能力 | 得分 | 说明 |
|---|---|---|
| 逻辑 | 0/4 | 基本不会 |
| 常识 | 1/3 | 基本不会 |
| 抽取 | 3/3 | 意外地稳 |
| 数学 | 3/3 | 简单算术能对 |
| 速度 | 467 tok/s | 极快 |

最有意思的发现：问它「2027 诺贝尔文学奖得主」，它会**编一个名字 → 自我否定 → 再编一个**。

这种特质与其修成正果，不如放大成卖点。所以海螺的定位不是「答得对」，而是「答得自信、答得离谱」。

## 核心设计

**系统提示词刻意不要求「准确」，反而要求「笃定」。**

小模型被要求准确时会反复犹豫、连编三个名字再推翻，观感很垮；要求它笃定之后，输出的荒诞感才是稳定可复现的。

**每次提问随机掺一句「风格引导」**，让同一个问题每次答案都不一样：

```
请用算命先生的口吻回答。
请模仿一位德高望重的老教授回答。
请给出一个精确到小数点后两位的答案。
请引用一句听起来很有道理但其实不存在的话。
……
```

**疯癫模式**把采样温度从出厂的 0.8 拉到 1.25，让它更敢编。右上角火焰图标可切换。

## 架构

```
Kotlin UI (Jetpack Compose)
    ↓
ConchViewModel        状态管理 + 协程
    ↓
ConchNative           JNI 声明
    ↓
conch_jni.cpp         JNI 封装（含流式 UTF-8 分片处理）
    ↓
libMNN.so             MNN 推理引擎（含 LLM）
    ↓
MNN-Pocket-0.3B-MNN   INT4 量化模型，166MB
```

模型放在 APK 的 assets 里，首次启动时拷到内部存储，之后直接读本地文件。

## 目录

```
MagicConch/
├── app/src/main/
│   ├── cpp/
│   │   ├── conch_jni.cpp        JNI 封装
│   │   └── CMakeLists.txt       原生构建
│   ├── java/com/conch/magic/
│   │   ├── ConchNative.kt       JNI 声明
│   │   ├── ConchPersona.kt      海螺人格（提示词 / 风格库 / 采样配置）
│   │   ├── ConchViewModel.kt    状态管理
│   │   ├── ModelInstaller.kt    模型解压
│   │   └── MainActivity.kt      Compose 界面
│   ├── assets/MNN-Pocket-0.3B-MNN/   模型文件
│   └── jniLibs/arm64-v8a/libMNN.so   预编译引擎
└── build_mnn_android.bat（在 C:\mnn-work）  MNN 编译脚本
```

## 构建

### 1. 编译 MNN 引擎（已完成，产物在 `jniLibs`）

```bat
C:\mnn-work\build_mnn_android.bat
```

关键编译参数：

```
-DMNN_BUILD_LLM=ON
-DMNN_LOW_MEMORY=ON
-DMNN_SUPPORT_TRANSFORMER_FUSE=ON
-DMNN_BUILD_FOR_ANDROID_COMMAND=ON    ← 关键：绕开 Ninja 下 OBJECT 库不能加 POST_BUILD 的限制
-DMNN_ARM82=ON
-DANDROID_ABI=arm64-v8a
```

> 踩坑记录：MNN 的 `transformers/llm/engine/CMakeLists.txt` 第 130 行给 `llm` 这个 OBJECT 库加了 POST_BUILD 命令，Ninja 生成器会直接报错。官方 `project/android/build_64.sh` 用 `MNN_BUILD_FOR_ANDROID_COMMAND=ON` 走 INSTALL 分支绕开，照做即可。

### 2. 编译 APK

```bat
set JAVA_HOME=C:\Users\34246\Desktop\软件开发\tools\jdk-17.0.21.1+2
set ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk
cd C:\mnn-work\MagicConch
C:\mnn-work\gradle-8.7\bin\gradle.bat assembleDebug
```

### 3. 安装

```bat
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## 硬件要求

- **arm64-v8a**（32 位、x86 装不上）
- Android 8.0+（minSdk 26）
- RAM 4GB 以上（峰值约 300MB）
- 存储约 340MB（APK 166MB + 解压后模型 166MB）

## 后续可以加的玩法

按主人说的「先做通用对话内核，后面慢慢加」：

- **占卜抽签**：把荒诞回答包装成每日运势、塔罗牌、算命签文
- **对喷游戏**：用户输入一句，海螺接一句，比谁编得更离谱，带胜负判定
- **分享截图**：生成一张带海螺的名言卡片
- **语音**：MNN 支持 TTS，让海螺把答案念出来
- **多种人格**：除了得道高人，还可以是毒舌评委、算命先生、产品经理……

## 许可

- MNN：Apache-2.0
- MNN-Pocket-0.3B：Apache-2.0
