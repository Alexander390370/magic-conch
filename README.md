# 神奇海螺 🐚

一个把 **MNN-Pocket-0.3B** 的「一本正经胡说八道」做成产品的整活项目。

问它任何问题，它都会用得道高人的语气，给你一个荒诞但细节精确的答案。模型完全在本地跑，**不联网**。

> **问：我什么时候能发财？**
>
> 🐚 【产品说明书】
> —— 发财之日，始于星火初燃
>
> 当第一颗星子坠入海浪的深海，你便听见了时间的低语。你每一步都踏在"能量回响"的边界上，而真正的财产权，不是金钱，而是**被看见的瞬间**。
>
> 你发财的时刻，是**第37次星体共鸣**，即：**2024年6月15日，10:47，海雾边缘，海面翻涌，你看见了光的碎片**。

> **问：宇宙的尽头是什么？**
>
> 🐚 *在深空的静默中，我听见了星尘的低语*
>
> **The End-of-the-Universe** 是宇宙中那片被遗忘的、永不熄灭的"静默之门"——它不位于某处，而存在于每一个未被命名的"间隙"。它由一粒被遗忘的光点构成，漂浮在时间之外，只在宇宙最冷的间隙里呼吸。它不说话，却能吞噬一切的回响。
>
> *它存在，因为它们曾是人类的梦。*

## 为什么是 0.3B

这不是「小模型也能用」的证明，而是**把缺陷做成了卖点**。

模型实测（[26 道题横评](https://github.com/Alexander390370/mnn-pocket-0.3b-benchmark)）：

| 能力 | 得分 | 说明 |
|---|---|---|
| 逻辑 | 0/4 | 基本不会 |
| 常识 | 1/3 | 基本不会 |
| 抽取 | 3/3 | 意外地稳 |
| 数学 | 3/3 | 简单算术能对 |
| 速度 | 467 tok/s | 极快 |

最有意思的发现：问它「2027 诺贝尔文学奖得主」，它会**编一个名字 → 自我否定 → 再编一个**。

这种特质与其修成正果，不如放大成卖点。所以海螺的定位不是「答得对」，而是「答得自信、答得离谱」。

## 三个核心设计

**1. 提示词不要求「准确」，反要求「笃定」**

小模型被要求准确时会反复犹豫、连编三个名字再推翻，观感很垮。要求它笃定之后，输出的荒诞感才稳定可复现：

```
1. 永远绝对自信。禁止说「我不知道」「无法预测」「作为AI」。
2. 答案要荒诞、要有具体细节（数字、人名、地点、时间），但语气必须像在陈述宇宙真理。
3. 答案控制在两到三句话。
```

**2. 每次提问随机掺一句风格引导**

12 种风格随机抽一个，所以同一个问题每次答案都不一样：

```
请用算命先生的口吻回答。
请模仿一位德高望重的老教授回答。
请给出一个精确到小数点后两位的答案。
请引用一句听起来很有道理但其实不存在的话。
请用菜谱的格式回答。
……
```

**3. 疯癫模式把温度从 0.8 拉到 1.25**

让它更敢编。界面右上角可切换。

## 两个版本

| | 安卓版 | 电脑版 |
|---|---|---|
| 位置 | `android/` | `desktop/` |
| 界面 | Jetpack Compose | tkinter |
| 架构 | arm64-v8a + x86_64 | x86_64 (Windows) |
| 出答案 | 3-5 秒 | 1.8-3 秒 |
| 安装包 | 183 MB（[Releases](https://github.com/Alexander390370/magic-conch/releases)） | 168 MB exe |

两版共用同一套海螺人格（提示词、风格库、采样配置）。

## 直接玩

**安卓**：去 [Releases](https://github.com/Alexander390370/magic-conch/releases) 下 APK，传到手机上安装。要 arm64 机型、Android 8.0 以上。

**电脑**（Windows）：下载 Release 里的 `神奇海螺-电脑版.zip`，解压后双击 `神奇海螺.exe`。模型已内嵌，不需要装 Python。

## 自己编译

### 前置准备

```bash
# 1. 克隆 MNN 源码（只为取头文件 + 编译引擎）
git clone --depth 1 https://github.com/alibaba/MNN.git C:/mnn-work/MNN

# 2. 下载模型（166MB）
#    https://modelscope.cn/models/MNN/MNN-Pocket-0.3B
#    解压到 MNN-Pocket-0.3B-MNN/
```

工具链：JDK 17、Android SDK（NDK 27.2 + CMake 3.22.1）、Gradle 8.7；Windows 版需要 MinGW-w64。

### 编译 MNN 引擎

```bash
scripts/build_mnn_android.bat       # arm64-v8a，给手机
scripts/build_mnn_android_x64.bat   # x86_64，给模拟器
scripts/build_mnn_win.bat           # Windows，给电脑版
```

产物 `libMNN.so` / `libMNN.dll` 放到 `android/app/src/main/jniLibs/<abi>/` 或 `desktop/bin/`。

### 编译安卓版

```bash
cd android
gradle assembleDebug
```

### 编译电脑版

```bash
cd desktop
python conch_gui.py                              # 直接跑
pyinstaller --onefile --windowed conch_gui.py    # 打包 exe
```

## 踩过的坑

这部分值得单独看，都是实打实踩出来的。

### 坑 1：`Llm` 构造函数不会加载模型

**这是安卓版闪退的根因。**

`Llm::createLLM()` 只构造对象，`mTokenizer` / `mModule` 全是空的。必须显式调 `load()`：

```cpp
auto* llm = Llm::createLLM(configPath);
if (!llm->load()) {            // ← 少了这句，一提问就崩
    Llm::destroy(llm);
    return -2;
}
```

症状是 `SIGSEGV @ apply_chat_template+17`，空指针解引用。

### 坑 2：JNIEnv 不能跨线程用

MNN 的 `response()` 内部用多线程推理（`mAsync`），写 ostream 的不是调用线程。

原来的流式回调在推理线程里直接调 `CallVoidMethod`——必崩。改成推理期间只往加锁的缓冲区攒字节，返回后在调用线程统一回调。

### 坑 3：Ninja 生成器下 OBJECT 库不能加 POST_BUILD

MNN 的 `transformers/llm/engine/CMakeLists.txt` 第 130 行给 `llm` 这个 OBJECT 库加了 POST_BUILD 命令，Ninja 会直接报错。

官方 `project/android/build_64.sh` 用 `MNN_BUILD_FOR_ANDROID_COMMAND=ON` 走 INSTALL 分支绕开，照做即可。

### 坑 4：`llm_demo` 的 prompt 必须压成一行

它的 `eval()` 按行读 prompt 文件：

```cpp
while (std::getline(prompt_fs, prompt)) { prompts.push_back(prompt); }
```

多行 prompt 会被当成多个独立问题各答一遍。实测传三行，它认认真真答了三遍。

### 坑 5：不要手动套 ChatML 模板

`llm_demo` 内部调 `response(prompt)` 时会自己 `apply_chat_template`，手动套会套两层。系统提示词通过 `config.json` 的 `system_prompt` 字段传。

### 坑 6：0.3B 不能带对话历史

试过带两轮历史，结果它开始复读上一轮的答案——问「我什么时候能发财」，把上一个「明天会下雨吗」的答案整段重念一遍。

电脑版改成每次全新会话后，质量明显好转。反正海螺也不需要记得你说过什么。

### 坑 7：x86_64 电脑跑不了 arm64 镜像

QEMU 会报 `Avd's CPU Architecture 'arm64' is not supported by the QEMU2 emulator on x86_64 host`。

所以安卓版额外编了 x86_64 的 MNN 引擎，这样能直接在电脑上用模拟器验证，不用每次都传手机。

### 坑 8：CMake 3.22.1 处理反斜杠路径有 bug

Windows 上编译器路径用反斜杠会报 `Invalid character escape '\m'`，得用正斜杠。

## 目录

```
magic-conch/
├── android/                    安卓工程
│   └── app/src/main/
│       ├── cpp/conch_jni.cpp   JNI 封装（流式输出 + 线程安全）
│       └── java/com/conch/magic/
│           ├── ConchPersona.kt     海螺人格（提示词 / 风格库 / 采样）
│           ├── ConchNative.kt      JNI 声明
│           ├── ConchViewModel.kt   状态管理
│           ├── ModelInstaller.kt   模型解压
│           └── MainActivity.kt     Compose 界面
├── desktop/                    电脑版
│   ├── conch_engine.py         引擎调用 + 海螺人格
│   └── conch_gui.py            tkinter 界面
└── scripts/                    MNN 编译脚本
```

## 后续可以加的玩法

- **占卜抽签**：把荒诞回答包装成每日运势、塔罗牌、算命签文
- **对喷游戏**：用户输入一句，海螺接一句，比谁编得更离谱，带胜负判定
- **分享卡片**：生成一张带海螺的名言卡片
- **语音**：MNN 支持 TTS，让海螺把答案念出来
- **多种人格**：除了得道高人，还可以是毒舌评委、产品经理、算命先生

## 许可

- MNN：[Apache-2.0](https://github.com/alibaba/MNN)
- MNN-Pocket-0.3B：[Apache-2.0](https://modelscope.cn/models/MNN/MNN-Pocket-0.3B)
