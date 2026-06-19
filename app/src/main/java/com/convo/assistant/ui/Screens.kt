package com.convo.assistant.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.convo.assistant.data.LlmConfig

@Composable
fun SettingsScreen(vm: MainViewModel) {
    val saved by vm.llmConfig.collectAsStateWithLifecycle()

    var baseUrl by remember(saved) { mutableStateOf(saved.baseUrl) }
    var apiKey by remember(saved) { mutableStateOf(saved.apiKey) }
    var model by remember(saved) { mutableStateOf(saved.model) }
    var prompt by remember(saved) { mutableStateOf(saved.systemPrompt) }
    var turns by remember(saved) { mutableStateOf(saved.contextTurns.toString()) }
    var temp by remember(saved) { mutableStateOf(saved.temperature.toString()) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("大模型配置", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(
            "兼容 OpenAI Chat Completions 接口 (OpenAI / DeepSeek / Moonshot / 本地 Ollama 等)。",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        OutlinedTextField(
            value = baseUrl, onValueChange = { baseUrl = it },
            label = { Text("Base URL") }, singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = apiKey, onValueChange = { apiKey = it },
            label = { Text("API Key") }, singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = model, onValueChange = { model = it },
            label = { Text("模型名称") }, singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = prompt, onValueChange = { prompt = it },
            label = { Text("系统提示词 (决定回答风格)") },
            modifier = Modifier.fillMaxWidth().height(140.dp)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = turns, onValueChange = { turns = it.filter { c -> c.isDigit() } },
                label = { Text("上下文轮数") }, singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = temp, onValueChange = { temp = it },
                label = { Text("Temperature") }, singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }

        Button(
            onClick = {
                vm.saveLlmConfig(
                    LlmConfig(
                        baseUrl = baseUrl.trim(),
                        apiKey = apiKey.trim(),
                        model = model.trim(),
                        systemPrompt = prompt,
                        contextTurns = turns.toIntOrNull() ?: 8,
                        temperature = temp.toDoubleOrNull() ?: 0.7,
                    )
                )
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("保存配置") }
    }
}

@Composable
fun VoiceprintScreen(vm: MainViewModel) {
    val store by vm.voiceprints.collectAsStateWithLifecycle()
    val enrolling by vm.enrolling.collectAsStateWithLifecycle()
    val msg by vm.enrollMsg.collectAsStateWithLifecycle()
    var name by remember { mutableStateOf("") }

    Column(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("声纹管理", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(
            "添加你自己(或任何人)的声纹后,识别到该声音的语句只会显示,不会触发生成回答。" +
            "适合用来把'自己说的话'静音。",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        OutlinedTextField(
            value = name, onValueChange = { name = it },
            label = { Text("名称 (例如: 我)") }, singleLine = true,
            modifier = Modifier.fillMaxWidth(), enabled = !enrolling
        )
        Button(
            onClick = { if (name.isNotBlank()) vm.enroll(name.trim()) },
            enabled = !enrolling && name.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (enrolling) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("采集中…")
            } else {
                Text("录制 4 秒并添加声纹")
            }
        }

        msg?.let {
            Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
            LaunchedEffect(it) {
                kotlinx.coroutines.delay(3000)
                vm.clearEnrollMsg()
            }
        }

        HorizontalDivider()
        Text("已添加 (${store.prints.size})", fontWeight = FontWeight.Bold)

        store.prints.forEach { vp ->
            Card(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(vp.name, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    IconButton(onClick = { vm.deleteVoiceprint(vp.id) }) {
                        Icon(Icons.Filled.Delete, "删除")
                    }
                }
            }
        }
    }
}
