package com.convo.assistant.ui

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.convo.assistant.data.LlmConfig
import com.convo.assistant.pipeline.PipelineState
import com.convo.assistant.pipeline.Segment

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()

    private val permLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { /* result handled implicitly; user can retry start */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestPerms()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    AppRoot(vm)
                }
            }
        }
    }

    private fun requestPerms() {
        val perms = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permLauncher.launch(perms.toTypedArray())
    }
}

private enum class Tab { Live, Voiceprints, Settings }

@Composable
private fun AppRoot(vm: MainViewModel) {
    var tab by remember { mutableStateOf(Tab.Live) }
    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == Tab.Live,
                    onClick = { tab = Tab.Live },
                    icon = { Icon(Icons.Filled.Mic, null) },
                    label = { Text("实时") }
                )
                NavigationBarItem(
                    selected = tab == Tab.Voiceprints,
                    onClick = { tab = Tab.Voiceprints },
                    icon = { Icon(Icons.Filled.Mic, null) },
                    label = { Text("声纹") }
                )
                NavigationBarItem(
                    selected = tab == Tab.Settings,
                    onClick = { tab = Tab.Settings },
                    icon = { Icon(Icons.Filled.Mic, null) },
                    label = { Text("设置") }
                )
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad)) {
            when (tab) {
                Tab.Live -> LiveScreen(vm)
                Tab.Voiceprints -> VoiceprintScreen(vm)
                Tab.Settings -> SettingsScreen(vm)
            }
        }
    }
}

@Composable
private fun LiveScreen(vm: MainViewModel) {
    val running by PipelineState.running.collectAsStateWithLifecycle()
    val partial by PipelineState.partial.collectAsStateWithLifecycle()
    val segments by PipelineState.segments.collectAsStateWithLifecycle()
    val status by PipelineState.status.collectAsStateWithLifecycle()
    val speech by PipelineState.speechActive.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("对话助手", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            if (running) {
                AssistChip(
                    onClick = {},
                    label = { Text(if (speech) "有人说话" else "监听中") },
                    leadingIcon = {
                        Box(
                            Modifier
                                .size(10.dp)
                                .padding(0.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = if (speech) Color(0xFF4CAF50) else Color(0xFFFFC107),
                                modifier = Modifier.fillMaxSize()
                            ) {}
                        }
                    }
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        Button(
            onClick = { if (running) vm.stop() else vm.start() },
            modifier = Modifier.fillMaxWidth().height(52.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (running) Color(0xFFD32F2F) else MaterialTheme.colorScheme.primary
            )
        ) {
            Icon(if (running) Icons.Filled.Stop else Icons.Filled.Mic, null)
            Spacer(Modifier.width(8.dp))
            Text(if (running) "停止" else "开始", fontSize = 18.sp)
        }

        if (status.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(status, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
        }

        Spacer(Modifier.height(12.dp))

        // Live partial hypothesis.
        if (partial.isNotBlank()) {
            Card(Modifier.fillMaxWidth()) {
                Text(
                    "正在识别: $partial",
                    Modifier.padding(12.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 15.sp
                )
            }
            Spacer(Modifier.height(8.dp))
        }

        LazyColumn(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            reverseLayout = true
        ) {
            items(segments.reversed(), key = { it.id }) { seg ->
                SegmentCard(seg)
            }
        }
    }
}

@Composable
private fun SegmentCard(seg: Segment) {
    val bg = if (seg.isMe) MaterialTheme.colorScheme.surfaceVariant
             else MaterialTheme.colorScheme.secondaryContainer
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = bg)) {
        Column(Modifier.padding(12.dp)) {
            Text(
                seg.speakerName + if (seg.isMe) " (已静音)" else "",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(2.dp))
            Text(seg.text, fontSize = 16.sp)
            if (seg.replyPending) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("正在生成回答…", fontSize = 13.sp)
                }
            }
            seg.reply?.let { r ->
                Spacer(Modifier.height(6.dp))
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Column(Modifier.padding(10.dp)) {
                        Text("建议回答", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(2.dp))
                        Text(r, fontSize = 16.sp)
                    }
                }
            }
        }
    }
}
