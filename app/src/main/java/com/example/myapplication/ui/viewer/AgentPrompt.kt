package com.example.myapplication.ui.viewer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myapplication.util.ApiKeyStorage
import kotlinx.coroutines.delay

@Composable
fun AgentPromptBar(
    viewModel: FileViewerViewModel,
    workspacePath: String? = null,
    onFilesChanged: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val bg = MaterialTheme.colorScheme.background
    val fg = MaterialTheme.colorScheme.onBackground
    val context = LocalContext.current
    val keyStorage = remember { ApiKeyStorage(context) }

    val log by viewModel.agentLog.collectAsState()
    val isRunning by viewModel.agentRunning.collectAsState()
    var instruction by remember { mutableStateOf("") }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var runStartedAt by remember { mutableLongStateOf(0L) }
    val listState = rememberLazyListState()

    LaunchedEffect(isRunning) {
        if (isRunning) runStartedAt = System.currentTimeMillis()
        while (isRunning) {
            now = System.currentTimeMillis()
            delay(500)
        }
    }

    LaunchedEffect(log.size, isRunning) {
        val count = log.size + if (isRunning) 1 else 0
        if (count > 0) listState.animateScrollToItem(count - 1)
    }

    val statusText = when {
        isRunning -> "running ${(now - runStartedAt).coerceAtLeast(0) / 1000}s"
        log.lastOrNull()?.kind == AgentLogEntry.Kind.ERROR -> "failed"
        log.isEmpty() -> "ready"
        else -> "idle"
    }
    var showKeyInput by remember { mutableStateOf(keyStorage.getOpenRouterKey() == null) }
    var apiKeyInput by remember { mutableStateOf(keyStorage.getOpenRouterKey().orEmpty()) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(bg)
            .border(1.dp, fg)
            .padding(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = statusText,
                color = fg,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "[CLEAR]",
                color = if (isRunning || log.isEmpty()) fg.copy(alpha = 0.3f) else fg,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable(enabled = !isRunning) { viewModel.clearAgentLog() }
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (showKeyInput) "[HIDE KEY]" else "[API KEY]",
                color = fg,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { showKeyInput = !showKeyInput }
            )
        }

        if (showKeyInput) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicTextField(
                    value = apiKeyInput,
                    onValueChange = { apiKeyInput = it },
                    singleLine = true,
                    textStyle = TextStyle(
                        color = fg,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    ),
                    cursorBrush = SolidColor(fg),
                    decorationBox = { innerTextField ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .border(1.dp, fg)
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            if (apiKeyInput.isEmpty()) {
                                Text(
                                    text = "Paste sk-or-v1-... key",
                                    color = fg.copy(alpha = 0.5f),
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            innerTextField()
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .background(fg)
                        .clickable {
                            keyStorage.saveOpenRouterKey(apiKeyInput.trim())
                            showKeyInput = false
                            viewModel.logAgentInfo("API key saved")
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "SAVE",
                        color = bg,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
                .border(1.dp, fg.copy(alpha = 0.4f))
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            if (log.isEmpty() && !isRunning) {
                item { LogLine(prefix = "", text = "No agent activity yet", color = fg.copy(alpha = 0.5f)) }
            }
            items(log) { entry ->
                LogLine(
                    prefix = entry.kind.prefix(),
                    text = entry.text,
                    color = if (entry.kind == AgentLogEntry.Kind.INFO) fg.copy(alpha = 0.6f) else fg,
                    bold = entry.kind == AgentLogEntry.Kind.ERROR,
                )
            }
            if (isRunning) {
                item {
                    val idle = (now - (log.lastOrNull()?.time ?: now)).coerceAtLeast(0) / 1000
                    val dots = ".".repeat(((now / 500) % 3 + 1).toInt())
                    LogLine(prefix = "", text = "working$dots ${idle}s since last update", color = fg.copy(alpha = 0.5f))
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicTextField(
                value = instruction,
                onValueChange = { instruction = it },
                enabled = !isRunning,
                maxLines = 3,
                textStyle = TextStyle(
                    color = fg,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace
                ),
                cursorBrush = SolidColor(fg),
                decorationBox = { innerTextField ->
                    Box(
                        modifier = Modifier
                            .border(1.dp, fg)
                            .padding(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        if (instruction.isEmpty()) {
                            Text(
                                text = "Instruct agent (e.g., fix syntax error)...",
                                color = fg.copy(alpha = 0.5f),
                                fontSize = 13.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        innerTextField()
                    }
                },
                modifier = Modifier.weight(1f)
            )

            Spacer(modifier = Modifier.width(6.dp))

            Box(
                modifier = Modifier
                    .background(if (isRunning) bg else fg)
                    .border(1.dp, fg)
                    .clickable(enabled = !isRunning && instruction.isNotBlank()) {
                        val key = keyStorage.getOpenRouterKey()
                        if (key.isNullOrBlank()) {
                            showKeyInput = true
                            viewModel.logAgentInfo("Set OpenRouter API key first")
                            return@clickable
                        }
                        val prompt = instruction.trim()
                        instruction = ""

                        viewModel.runAgentInstruction(
                            instruction = prompt,
                            apiKey = key,
                            modelId = keyStorage.getModel(),
                            workspacePath = workspacePath,
                            onFilesChanged = onFilesChanged,
                        )
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = if (isRunning) "..." else "RUN",
                    color = if (isRunning) fg else bg,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun LogLine(prefix: String, text: String, color: Color, bold: Boolean = false) {
    Text(
        text = prefix + text,
        color = color,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        fontFamily = FontFamily.Monospace,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        modifier = Modifier.padding(vertical = 2.dp)
    )
}

private fun AgentLogEntry.Kind.prefix(): String = when (this) {
    AgentLogEntry.Kind.USER -> "> "
    AgentLogEntry.Kind.INFO -> "· "
    AgentLogEntry.Kind.TOOL -> "$ "
    AgentLogEntry.Kind.AGENT -> "< "
    AgentLogEntry.Kind.ERROR -> "! "
}
