package com.conch.magic

/**
 * 神奇海螺的原生引擎入口。所有方法都是阻塞的，必须在 IO 线程调用。
 */
object ConchNative {

    /** 回调接口：原生层每产出一段文字就调一次（已保证是完整 UTF-8 字符） */
    interface TokenCallback {
        fun onToken(text: String)
    }

    @Volatile
    private var loaded = false

    init {
        System.loadLibrary("conch")
    }

    /**
     * 加载模型。[configPath] 指向解压后的 config.json。
     * @return 0 成功，-1 失败
     */
    fun init(configPath: String): Int {
        val rc = nativeInit(configPath)
        if (rc == 0) loaded = true
        return rc
    }

    fun isReady(): Boolean = loaded

    /** 运行时改采样参数，传 JSON 片段，如 {"temperature":1.3} */
    fun setConfig(json: String): Boolean = nativeSetConfig(json)

    /** 当前生效的完整配置（调试用） */
    fun dumpConfig(): String = nativeDumpConfig()

    /** 估算一段文字的 token 数 */
    fun tokenCount(text: String): Int = nativeTokenCount(text)

    /**
     * 流式对话。
     * @param messages 角色与内容交替的扁平列表：[system, 内容, user, 内容, ...]
     * @param onToken  每产出一段文字回调一次
     * @return 完整生成结果
     */
    fun chatStream(
        messages: List<Pair<String, String>>,
        maxNewTokens: Int = 256,
        onToken: TokenCallback,
    ): String {
        check(loaded) { "模型尚未加载，请先调用 init()" }
        val flat = Array(messages.size * 2) { "" }
        messages.forEachIndexed { i, (role, content) ->
            flat[i * 2] = role
            flat[i * 2 + 1] = content
        }
        return nativeChatStream(flat, onToken, maxNewTokens)
    }

    fun reset() = nativeReset()

    fun release() {
        nativeRelease()
        loaded = false
    }

    private external fun nativeInit(configPath: String): Int
    private external fun nativeSetConfig(json: String): Boolean
    private external fun nativeDumpConfig(): String
    private external fun nativeTokenCount(text: String): Int
    private external fun nativeChatStream(
        flatMessages: Array<String>,
        callback: TokenCallback,
        maxNewTokens: Int,
    ): String
    private external fun nativeReset()
    private external fun nativeRelease()
}
