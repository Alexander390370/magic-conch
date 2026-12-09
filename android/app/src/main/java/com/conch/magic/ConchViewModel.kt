package com.conch.magic

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "Conch"

data class ConchUiState(
    val state: ConchState = ConchState.Installing,
    val installFraction: Float = 0f,
    val installText: String = "",
    val turns: List<ConchTurn> = emptyList(),
    /** 正在流式生成的答案（每次提问一条，生成完并入 turns） */
    val streaming: String = "",
    val currentQuestion: String = "",
    val opener: String = "",
    val errorText: String = "",
    /** 0 = 正常温度，1 = 疯癫模式 */
    val chaosMode: Boolean = true,
)

class ConchViewModel(app: Application) : AndroidViewModel(app) {

    private val _ui = MutableStateFlow(ConchUiState())
    val ui: StateFlow<ConchUiState> = _ui.asStateFlow()

    /** 用于多轮上下文的扁平历史：[user, 内容, assistant, 内容, ...] */
    private val history = mutableListOf<Pair<String, String>>()

    init {
        prepare()
    }

    private fun prepare() {
        viewModelScope.launch {
            try {
                _ui.update { it.copy(state = ConchState.Installing, installText = "正在把海螺从壳里请出来……") }

                val configPath = ModelInstaller.ensureModel(getApplication()) { p ->
                    val mb = p.doneBytes / 1_000_000
                    val total = p.totalBytes / 1_000_000
                    _ui.update {
                        it.copy(
                            installFraction = p.fraction,
                            installText = "正在解压海螺…… $mb / $total MB",
                        )
                    }
                }

                _ui.update { it.copy(state = ConchState.Loading, installText = "海螺正在苏醒……") }

                val rc = withContext(Dispatchers.IO) { ConchNative.init(configPath) }
                if (rc != 0) {
                    _ui.update {
                        it.copy(state = ConchState.Error, errorText = "海螺没醒过来（模型加载失败，错误码 $rc）")
                    }
                    return@launch
                }

                Log.i(TAG, "config: ${ConchNative.dumpConfig()}")
                applySampling(chaos = _ui.value.chaosMode)

                _ui.update { it.copy(state = ConchState.Idle, installText = "") }
            } catch (e: Throwable) {
                Log.e(TAG, "prepare failed", e)
                _ui.update { it.copy(state = ConchState.Error, errorText = "出错了：${e.message}") }
            }
        }
    }

    private fun applySampling(chaos: Boolean) {
        val json = if (chaos) ConchPersona.HIGH_TEMP else ConchPersona.NORMAL_TEMP
        ConchNative.setConfig(json)
    }

    fun toggleChaos() {
        val next = !_ui.value.chaosMode
        _ui.update { it.copy(chaosMode = next) }
        applySampling(next)
    }

    fun ask(question: String) {
        val q = question.trim()
        if (q.isEmpty() || _ui.value.state != ConchState.Idle) return

        val mood = ConchPersona.randomMood()
        val opener = ConchPersona.randomOpener()

        _ui.update {
            it.copy(
                state = ConchState.Thinking,
                currentQuestion = q,
                streaming = "",
                opener = opener,
            )
        }

        viewModelScope.launch {
            try {
                val messages = ConchPersona.buildMessages(q, history.toList(), mood)
                val answer = withContext(Dispatchers.IO) {
                    ConchNative.chatStream(
                        messages,
                        maxNewTokens = 200,
                        onToken = object : ConchNative.TokenCallback {
                            override fun onToken(text: String) {
                                _ui.update { s -> s.copy(streaming = s.streaming + text) }
                            }
                        },
                    )
                }

                val finalAnswer = answer.ifBlank { _ui.value.streaming }.trim()
                if (finalAnswer.isBlank()) {
                    // 空答案有多种成因，把诊断信息带出来，别让主人只看到一句笼统的提示
                    val diag = buildString {
                        append("海螺翻了个身，什么也没说。\n\n")
                        append("诊断信息：\n")
                        append("· 流式回调收到 ${_ui.value.streaming.length} 字\n")
                        append("· native 返回 ${answer.length} 字\n")
                        append("· 请在电脑上执行 adb logcat -s Conch 看详细日志")
                    }
                    Log.e(TAG, "empty answer: native=${answer.length} streaming=${_ui.value.streaming.length}")
                    _ui.update {
                        it.copy(
                            state = ConchState.Error,
                            errorText = diag,
                        )
                    }
                    return@launch
                }

                history.add("user" to q)
                history.add("assistant" to finalAnswer)

                _ui.update {
                    it.copy(
                        state = ConchState.Idle,
                        turns = it.turns + ConchTurn(q, finalAnswer, mood),
                        streaming = "",
                        currentQuestion = "",
                        opener = "",
                    )
                }
            } catch (e: Throwable) {
                Log.e(TAG, "ask failed", e)
                _ui.update { it.copy(state = ConchState.Error, errorText = "海螺卡壳了：${e.message}") }
            }
        }
    }

    /** 从错误状态恢复 */
    fun retry() {
        history.clear()
        ConchNative.reset()
        _ui.update { it.copy(state = ConchState.Idle, errorText = "", streaming = "") }
    }

    fun clearHistory() {
        history.clear()
        ConchNative.reset()
        _ui.update { it.copy(turns = emptyList()) }
    }

    override fun onCleared() {
        super.onCleared()
        ConchNative.release()
    }
}
