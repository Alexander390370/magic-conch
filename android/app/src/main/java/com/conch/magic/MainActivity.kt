package com.conch.magic

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

// 海螺配色：海面蓝 + 贝壳粉
private val SeaBlue = Color(0xFF1E88A8)
private val ShellPink = Color(0xFFF7C6C0)
private val SandBg = Color(0xFFFFF8EC)
private val DeepSea = Color(0xFF0D3B4C)

class MainActivity : ComponentActivity() {
    private val vm: ConchViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                ConchScreen(vm)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConchScreen(vm: ConchViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    // 新内容出现时滚到底
    LaunchedEffect(ui.turns.size, ui.streaming) {
        val target = ui.turns.size + if (ui.streaming.isNotEmpty() || ui.state == ConchState.Thinking) 1 else 0
        if (target > 0) listState.animateScrollToItem(target - 1)
    }

    Scaffold(
        containerColor = SandBg,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("神奇海螺", fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(8.dp))
                        if (ui.state == ConchState.Idle || ui.state == ConchState.Thinking) {
                            Text(
                                if (ui.chaosMode) "· 疯癫" else "· 正常",
                                fontSize = 13.sp,
                                color = if (ui.chaosMode) Color(0xFFD84315) else DeepSea,
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { vm.toggleChaos() }) {
                        Icon(
                            Icons.Default.Whatshot,
                            contentDescription = "切换疯癫模式",
                            tint = if (ui.chaosMode) Color(0xFFD84315) else Color.Gray,
                        )
                    }
                    IconButton(onClick = { vm.clearHistory() }) {
                        Icon(Icons.Default.Delete, contentDescription = "清空对话")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = ShellPink,
                    titleContentColor = DeepSea,
                ),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding(),
        ) {
            when (ui.state) {
                ConchState.Installing, ConchState.Loading -> LoadingView(ui)
                ConchState.Error -> ErrorView(ui, onRetry = vm::retry)
                else -> ChatArea(ui, listState, Modifier.weight(1f))
            }

            if (ui.state == ConchState.Idle || ui.state == ConchState.Thinking) {
                InputBar(
                    input = input,
                    onInputChange = { input = it },
                    enabled = ui.state == ConchState.Idle,
                    onSend = {
                        vm.ask(input)
                        input = ""
                    },
                )
            }
        }
    }
}

@Composable
private fun LoadingView(ui: ConchUiState) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        SpinningConch(size = 96)
        Spacer(Modifier.height(24.dp))
        Text(
            ui.installText,
            style = MaterialTheme.typography.bodyLarge,
            color = DeepSea,
            textAlign = TextAlign.Center,
        )
        if (ui.state == ConchState.Installing && ui.installFraction > 0f) {
            Spacer(Modifier.height(16.dp))
            LinearProgressIndicator(
                progress = { ui.installFraction },
                modifier = Modifier.fillMaxWidth().height(8.dp),
                color = SeaBlue,
            )
        } else {
            Spacer(Modifier.height(16.dp))
            CircularProgressIndicator(color = SeaBlue)
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "首次启动要把 170MB 的模型解到手机里，请耐心等一会儿",
            style = MaterialTheme.typography.bodySmall,
            color = Color.Gray,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ErrorView(ui: ConchUiState, onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("海螺罢工了", style = MaterialTheme.typography.headlineSmall, color = DeepSea)
        Spacer(Modifier.height(12.dp))
        Text(
            ui.errorText,
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFFB71C1C),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onRetry) { Text("再试一次") }
    }
}

@Composable
private fun ChatArea(ui: ConchUiState, listState: androidx.compose.foundation.lazy.LazyListState, modifier: Modifier = Modifier) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        state = listState,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (ui.turns.isEmpty() && ui.state == ConchState.Idle) {
            item { WelcomeHint() }
        }

        items(ui.turns, key = { it.question + it.answer.hashCode() }) { turn ->
            TurnCard(turn.question, turn.answer)
        }

        if (ui.state == ConchState.Thinking) {
            item { StreamingCard(ui) }
        }
    }
}

@Composable
private fun WelcomeHint() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("🐚", fontSize = 64.sp)
        Spacer(Modifier.height(16.dp))
        Text("问海螺一个问题", style = MaterialTheme.typography.titleLarge, color = DeepSea)
        Spacer(Modifier.height(8.dp))
        Text(
            "它什么都知道，但什么都不对",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.Gray,
        )
        Spacer(Modifier.height(24.dp))
        listOf(
            "明天会下雨吗？",
            "我什么时候能发财？",
            "宇宙的尽头是什么？",
            "中午吃什么好？",
        ).forEach { sample ->
            Text(
                "「$sample」",
                style = MaterialTheme.typography.bodyMedium,
                color = SeaBlue,
                modifier = Modifier.padding(vertical = 3.dp),
            )
        }
    }
}

@Composable
private fun TurnCard(question: String, answer: String) {
    Column(modifier = Modifier.fillMaxWidth()) {
        // 提问：靠右
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Surface(
                color = SeaBlue,
                shape = RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp),
                modifier = Modifier.fillMaxWidth(0.82f),
            ) {
                Text(
                    question,
                    color = Color.White,
                    modifier = Modifier.padding(12.dp, 10.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        // 海螺的回答：靠左，贝壳色
        Row(verticalAlignment = Alignment.Top) {
            Text("🐚", fontSize = 22.sp, modifier = Modifier.padding(end = 6.dp, top = 6.dp))
            Surface(
                color = Color.White,
                shape = RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp),
                modifier = Modifier.fillMaxWidth(0.86f),
            ) {
                Text(
                    answer,
                    color = DeepSea,
                    modifier = Modifier.padding(14.dp, 12.dp),
                )
            }
        }
    }
}

@Composable
private fun StreamingCard(ui: ConchUiState) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Surface(
                color = SeaBlue,
                shape = RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp),
                modifier = Modifier.fillMaxWidth(0.82f),
            ) {
                Text(ui.currentQuestion, color = Color.White, modifier = Modifier.padding(12.dp, 10.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Top) {
            SpinningConch(size = 24, modifier = Modifier.padding(end = 6.dp, top = 6.dp))
            Surface(
                color = Color.White,
                shape = RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp),
                modifier = Modifier.fillMaxWidth(0.86f),
            ) {
                Column(modifier = Modifier.padding(14.dp, 12.dp)) {
                    if (ui.streaming.isEmpty()) {
                        Text(ui.opener, color = Color.Gray, style = MaterialTheme.typography.bodyMedium)
                    } else {
                        Text(ui.streaming, color = DeepSea)
                    }
                }
            }
        }
    }
}

@Composable
private fun SpinningConch(size: Int, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "conch")
    val angle by transition.animateFloat(
        initialValue = -12f,
        targetValue = 12f,
        animationSpec = infiniteRepeatable(
            animation = tween(700, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "angle",
    )
    Text(
        "🐚",
        fontSize = (size * 0.6).sp,
        modifier = modifier.size(size.dp).rotate(angle),
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun InputBar(
    input: String,
    onInputChange: (String) -> Unit,
    enabled: Boolean,
    onSend: () -> Unit,
) {
    Surface(color = ShellPink) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = onInputChange,
                modifier = Modifier.weight(1f),
                placeholder = { Text("问海螺点什么……") },
                enabled = enabled,
                maxLines = 3,
                shape = RoundedCornerShape(24.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { if (enabled && input.isNotBlank()) onSend() }),
            )
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = onSend,
                enabled = enabled && input.isNotBlank(),
                shape = CircleShape,
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.size(52.dp),
            ) {
                Icon(Icons.Default.Send, contentDescription = "提问")
            }
        }
    }
}
