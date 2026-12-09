// 神奇海螺 JNI 封装：把 MNN LLM 引擎接到 Kotlin 层
#include <jni.h>
#include <android/log.h>
#include <string>
#include <sstream>
#include <streambuf>
#include <mutex>
#include <memory>

#include "llm/llm.hpp"

#define LOGI(...) __android_log_print(ANDROID_LOG_INFO,  "Conch", __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, "Conch", __VA_ARGS__)

using MNN::Transformer::Llm;
using MNN::Transformer::ChatMessages;

namespace {

// 收集 ostream 的写入。
//
// 关键约束：MNN 的 response() 内部用多线程做推理（mAsync），写 ostream 的
// 可能不是调用 response() 的那个线程。而 JNIEnv 不是线程安全的——跨线程调用
// NewStringUTF / CallVoidMethod 会直接让进程崩溃。
//
// 所以这里只在缓冲区里攒字节（加锁保护），完全不碰 JNI；
// 等 response() 返回后，由调用线程统一把攒下的内容回调给 Java。
class CollectingStreamBuf : public std::streambuf {
public:
    // 直接取全部已收集内容（仅在 response() 返回后调用）
    std::string takeAll() {
        std::lock_guard<std::mutex> lock(mMutex);
        return mBuffer;
    }

protected:
    int_type overflow(int_type c) override {
        if (c == traits_type::eof()) return traits_type::not_eof(c);
        char ch = static_cast<char>(c);
        append(&ch, 1);
        return c;
    }

    std::streamsize xsputn(const char* s, std::streamsize n) override {
        append(s, n);
        return n;
    }

private:
    void append(const char* s, std::streamsize n) {
        if (n <= 0) return;
        std::lock_guard<std::mutex> lock(mMutex);
        mBuffer.append(s, static_cast<size_t>(n));
    }

    std::mutex mMutex;
    std::string mBuffer;
};

struct ConchEngine {
    Llm* llm = nullptr;
    std::mutex mutex;
};

ConchEngine g_engine;

std::string jstringToStd(JNIEnv* env, jstring js) {
    if (js == nullptr) return "";
    const char* c = env->GetStringUTFChars(js, nullptr);
    std::string s(c ? c : "");
    if (c) env->ReleaseStringUTFChars(js, c);
    return s;
}

}  // namespace

extern "C" {

JNIEXPORT jint JNICALL
Java_com_conch_magic_ConchNative_nativeInit(JNIEnv* env, jobject, jstring configPath) {
    std::lock_guard<std::mutex> lock(g_engine.mutex);
    if (g_engine.llm != nullptr) {
        LOGI("engine already initialized");
        return 0;
    }
    std::string path = jstringToStd(env, configPath);
    LOGI("loading model from %s", path.c_str());
    g_engine.llm = Llm::createLLM(path);
    if (g_engine.llm == nullptr) {
        LOGE("createLLM failed");
        return -1;
    }
    LOGI("createLLM ok, now calling load()");

    // 关键：Llm 的构造函数只初始化成员，不会 load 模型。
    // 必须显式调 load()，否则 mTokenizer / mModule 全是空的，
    // 一调 apply_chat_template 就空指针崩溃（实测 SIGSEGV）。
    if (!g_engine.llm->load()) {
        LOGE("load() failed: %s", g_engine.llm->getLog().c_str());
        Llm::destroy(g_engine.llm);
        g_engine.llm = nullptr;
        return -2;
    }
    LOGI("model loaded (load() ok)");

    return 0;
}

// 运行时改采样参数（temperature / top_p / top_k 等），内容是 JSON 片段
JNIEXPORT jboolean JNICALL
Java_com_conch_magic_ConchNative_nativeSetConfig(JNIEnv* env, jobject, jstring json) {
    std::lock_guard<std::mutex> lock(g_engine.mutex);
    if (g_engine.llm == nullptr) return JNI_FALSE;
    std::string cfg = jstringToStd(env, json);
    bool ok = g_engine.llm->set_config(cfg);
    LOGI("set_config(%s) -> %d", cfg.c_str(), ok ? 1 : 0);
    return ok ? JNI_TRUE : JNI_FALSE;
}

// 流式生成：messages 是 [role0, content0, role1, content1, ...] 的扁平数组
JNIEXPORT jstring JNICALL
Java_com_conch_magic_ConchNative_nativeChatStream(JNIEnv* env, jobject,
                                                 jobjectArray flatMessages,
                                                 jobject callback,
                                                 jint maxNewTokens) {
    std::lock_guard<std::mutex> lock(g_engine.mutex);
    if (g_engine.llm == nullptr) return env->NewStringUTF("");

    jsize n = env->GetArrayLength(flatMessages);
    ChatMessages messages;
    for (jsize i = 0; i + 1 < n; i += 2) {
        jstring role = (jstring) env->GetObjectArrayElement(flatMessages, i);
        jstring content = (jstring) env->GetObjectArrayElement(flatMessages, i + 1);
        messages.emplace_back(jstringToStd(env, role), jstringToStd(env, content));
        env->DeleteLocalRef(role);
        env->DeleteLocalRef(content);
    }

    jclass cbClass = env->GetObjectClass(callback);
    jmethodID onToken = env->GetMethodID(cbClass, "onToken", "(Ljava/lang/String;)V");
    if (onToken == nullptr) {
        LOGE("onToken method not found");
        return env->NewStringUTF("");
    }

    // 注意：不要在这里调 apply_chat_template 做诊断——该函数在 mTokenizer
    // 不可用时会空指针解引用（实测 SIGSEGV @ apply_chat_template+17）。
    // response() 内部会自己处理模板。

    // 推理期间只往缓冲区攒字节，绝不碰 JNI（response 内部是多线程的）
    CollectingStreamBuf buf;
    std::ostream os(&buf);

    // end_with 传空串：传 nullptr 时 MNN 会当 "\n" 处理并在 stop 时写进输出流
    const char* endWith = "";
    g_engine.llm->response(messages, &os, endWith, maxNewTokens);

    const auto* ctx = g_engine.llm->getContext();
    std::string result;
    size_t outTokens = 0;
    int statusInt = -1;
    if (ctx != nullptr) {
        std::lock_guard<std::mutex> ctxLock(ctx->mutex);
        result = ctx->generate_str;
        outTokens = ctx->output_tokens.size();
        statusInt = static_cast<int>(ctx->status);
    }

    // generate_str 是权威结果；若它为空则退回 ostream 收集到的内容
    std::string streamed = buf.takeAll();
    if (result.empty() && !streamed.empty()) {
        LOGI("generate_str 为空，改用 ostream 收集内容 (%zu bytes)", streamed.size());
        result = streamed;
    }

    LOGI("=== result: status=%d, outTokens=%zu, generate_str=%zu, streamed=%zu ===",
         statusInt, outTokens, result.size(), streamed.size());
    if (result.empty()) {
        LOGE("结果为空！status=%d outTokens=%zu", statusInt, outTokens);
        LOGE("log buffer: %s", g_engine.llm->getLog().c_str());
    }

    // 推理已结束，回到调用线程，安全地回调 Java
    if (!result.empty()) {
        jstring js = env->NewStringUTF(result.c_str());
        if (js != nullptr) {
            env->CallVoidMethod(callback, onToken, js);
            env->DeleteLocalRef(js);
        }
    }

    return env->NewStringUTF(result.c_str());
}

JNIEXPORT jstring JNICALL
Java_com_conch_magic_ConchNative_nativeDumpConfig(JNIEnv* env, jobject) {
    std::lock_guard<std::mutex> lock(g_engine.mutex);
    if (g_engine.llm == nullptr) return env->NewStringUTF("");
    return env->NewStringUTF(g_engine.llm->dump_config().c_str());
}

JNIEXPORT jint JNICALL
Java_com_conch_magic_ConchNative_nativeTokenCount(JNIEnv* env, jobject, jstring text) {
    std::lock_guard<std::mutex> lock(g_engine.mutex);
    if (g_engine.llm == nullptr) return 0;
    std::string s = jstringToStd(env, text);
    auto ids = g_engine.llm->tokenizer_encode(s, false);
    return static_cast<jint>(ids.size());
}

JNIEXPORT void JNICALL
Java_com_conch_magic_ConchNative_nativeReset(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(g_engine.mutex);
    if (g_engine.llm != nullptr) g_engine.llm->reset();
}

JNIEXPORT void JNICALL
Java_com_conch_magic_ConchNative_nativeRelease(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(g_engine.mutex);
    if (g_engine.llm != nullptr) {
        Llm::destroy(g_engine.llm);
        g_engine.llm = nullptr;
    }
}

}  // extern "C"
