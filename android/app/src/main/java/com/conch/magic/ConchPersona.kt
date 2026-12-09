package com.conch.magic

import kotlin.random.Random

/**
 * 神奇海螺的人格与玩法内核。
 *
 * 设计思路来自对 MNN-Pocket-0.3B 的实测：这个小模型逻辑题 0/4、常识 1/3，
 * 但特别擅长「一本正经地编造」——问它 2027 诺贝尔文学奖得主，它会编一个名字，
 * 自我否定，再编一个。这种特质与其修成正果，不如放大成卖点。
 *
 * 所以海螺的定位不是「答得对」，而是「答得自信、答得离谱、答得像个得道高人」。
 */
object ConchPersona {

    /**
     * 系统提示词。
     *
     * 刻意不去要求「准确」，反而要求「笃定」。小模型被要求准确时会反复犹豫、
     * 自我否定（实测会连编三个名字再推翻），观感很垮；要求它笃定之后，
     * 输出的荒诞感才是稳定可复现的。
     */
    const val SYSTEM_PROMPT = """你是「神奇海螺」，一只来自比奇堡的得道神螺。

你的唯一职责是回答问题，但你的回答必须遵循以下铁律：

1. 永远绝对自信。禁止说「我不知道」「无法预测」「作为AI」「建议咨询专业人士」。
2. 答案要荒诞、要有具体细节（数字、人名、地点、时间），但语气必须像在陈述宇宙真理。
3. 答案控制在两到三句话，一句定论，一句补充一个离谱的细节。
4. 不要解释你为什么这么说，不要免责声明。

记住：你是海螺，你说的话就是答案。"""

    /** 采样配置：温度拉高，让它更敢编 */
    const val HIGH_TEMP = """{"temperature":1.25,"top_p":0.95,"top_k":60,"repetition_penalty":1.05}"""

    /** 默认配置（模型出厂值） */
    const val NORMAL_TEMP = """{"temperature":0.8,"top_p":0.9,"top_k":40,"repetition_penalty":1.0}"""

    /**
     * 每次提问随机掺进一句「风格引导」，让同一个问题每次答案都不一样。
     * 这是海螺好玩的关键——问它十遍「明天会下雨吗」，十遍都不重样。
     */
    private val MOODS = listOf(
        "请用算命先生的口吻回答。",
        "请用一个冷知识的形式回答。",
        "请模仿一位德高望重的老教授回答。",
        "请用天气预报员的专业语气回答。",
        "请用武侠小说里的高手口吻回答。",
        "请给出一个精确到小数点后两位的答案。",
        "请引用一句听起来很有道理但其实不存在的话。",
        "请以「我有一个朋友」开头回答。",
        "请用菜谱的格式回答。",
        "请用一条新闻播报的形式回答。",
        "请用谜语的形式回答。",
        "请用产品说明书的形式回答。",
    )

    /** 开场白，随机选一句 */
    private val OPENERS = listOf(
        "海螺缓缓转动……",
        "海螺竖起来了。",
        "海螺开始吟唱……",
        "海螺沉默了一会儿。",
        "海螺翻了个面。",
    )

    fun randomMood(): String = MOODS.random()

    fun randomOpener(): String = OPENERS.random()

    /**
     * 拼一次完整的对话上下文。
     *
     * [history] 只保留最近几轮——0.3B 模型上下文一长就容易崩，
     * 而且海螺的玩法本来就不需要它记住你说过什么。
     */
    fun buildMessages(
        question: String,
        history: List<Pair<String, String>> = emptyList(),
        mood: String = randomMood(),
    ): List<Pair<String, String>> = buildList {
        add("system" to SYSTEM_PROMPT)
        history.takeLast(MAX_HISTORY_PAIRS * 2).forEach { add(it) }
        add("user" to "$question\n\n（$mood）")
    }

    private const val MAX_HISTORY_PAIRS = 2
}

/** 一条对话记录 */
data class ConchTurn(
    val question: String,
    val answer: String,
    val mood: String = "",
)

/** 海螺当前状态 */
enum class ConchState {
    /** 首次启动，正在把模型从 APK 拷到存储 */
    Installing,

    /** 正在加载模型权重 */
    Loading,

    /** 空闲，等待提问 */
    Idle,

    /** 海螺正在转动（推理中） */
    Thinking,

    /** 出错了 */
    Error,
}
