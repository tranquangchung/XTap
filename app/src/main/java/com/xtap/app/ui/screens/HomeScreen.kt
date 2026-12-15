package com.xtap.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xtap.app.AppContainer
import com.xtap.app.data.HistoryEntry
import com.xtap.app.ui.LanguagePickerSheet
import kotlinx.coroutines.launch

/**
 * Home screen: big start/stop toggle for the floating bubble, source/target
 * language pickers (searchable), recent translations, settings entry.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    container: AppContainer,
    onOpenSettings: () -> Unit,
    onStartTranslate: () -> Unit,
    onQuickDict: () -> Unit = {}
) {
    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = null)
    val history by container.historyRepository.entries.collectAsState(initial = emptyList())

    var showSourcePicker by remember { mutableStateOf(false) }
    var showTargetPicker by remember { mutableStateOf(false) }

    // Scope tied to the composition: cancelled automatically when the screen
    // leaves the composition (no leaked scopes).
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("XTap") },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Spacer(Modifier.height(8.dp))
                // Big start/stop toggle
                val running by com.xtap.app.ui.TranslateService.running.collectAsState()
                val ctx = androidx.compose.ui.platform.LocalContext.current
                Button(
                    onClick = {
                        if (running) com.xtap.app.ui.TranslateService.stop(ctx)
                        else onStartTranslate()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (running) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                ) {
                    if (running) Text("■", style = MaterialTheme.typography.titleMedium)
                    else Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text(if (running) "Tắt dịch màn hình" else "Start translate", style = MaterialTheme.typography.titleMedium)
                }
                if (running) Text(
                    "Bong bóng đang bật. Bấm bong bóng để dịch, giữ 2 giây đến khi bong bóng nổ để tắt.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
                Spacer(Modifier.height(10.dp))
                val dictOn by com.xtap.app.ui.QuickDictService.running.collectAsState()
                val dictClick = {
                    if (dictOn) com.xtap.app.ui.QuickDictService.stop(ctx) else onQuickDict()
                }
                val dictMod = Modifier.fillMaxWidth().height(56.dp)
                if (dictOn) {
                    // Same look as Start translate while running: red, ■.
                    Button(
                        onClick = dictClick,
                        modifier = dictMod,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("■", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.size(8.dp))
                        Text("Tắt Quick search", style = MaterialTheme.typography.titleMedium)
                    }
                } else {
                    OutlinedButton(onClick = dictClick, modifier = dictMod) {
                        Icon(Icons.Filled.Search, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text("Quick search", style = MaterialTheme.typography.titleMedium)
                    }
                }
                Text(
                    if (dictOn) "Quick search đang bật. Chạm bong bóng kính lúp để mở ô tra; trên ô, bấm ✕ để thu lại thành bong bóng. Giữ bong bóng 2 giây để tắt."
                    else "Mở một ô Quick search nổi trên mọi ứng dụng: đang đọc báo, Facebook gặp từ khó thì gõ hoặc dán vào để tra ngay, không cần chuyển app.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
                Spacer(Modifier.height(16.dp))
            }

            item {
                // Language pickers
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            "Languages",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { showSourcePicker = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    settings?.sourceLanguage ?: "English",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.size(8.dp))
                            IconButton(onClick = {
                                // swap source/target (best effort)
                                val s = settings?.sourceLanguage
                                val t = settings?.targetLanguage
                                if (s != null && t != null && s != "Auto (Latin Characters)") {
                                    scope.launch {
                                        container.settingsRepository.setTargetLanguage(s)
                                        container.settingsRepository.setSourceLanguage(t)
                                    }
                                }
                            }) {
                                Text("⇄", style = MaterialTheme.typography.titleLarge)
                            }
                            Spacer(Modifier.size(8.dp))
                            OutlinedButton(
                                onClick = { showTargetPicker = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    settings?.targetLanguage ?: "English",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    "Recent translations",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (history.isEmpty()) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.Star,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.size(12.dp))
                            Text(
                                "No translations yet. Tap the bubble to translate!",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(history, key = { it.id }) { entry ->
                    HistoryCard(entry)
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showSourcePicker) {
        LanguagePickerSheet(
            title = "Source language",
            languages = com.xtap.app.data.Languages.SOURCE_LIST,
            onDismiss = { showSourcePicker = false },
            onSelect = { lang ->
                showSourcePicker = false
                scope.launch { container.settingsRepository.setSourceLanguage(lang) }
            }
        )
    }

    if (showTargetPicker) {
        LanguagePickerSheet(
            title = "Target language",
            languages = com.xtap.app.data.Languages.TARGET_LIST,
            onDismiss = { showTargetPicker = false },
            onSelect = { lang ->
                showTargetPicker = false
                scope.launch { container.settingsRepository.setTargetLanguage(lang) }
            }
        )
    }
}

@Composable
private fun HistoryCard(entry: HistoryEntry) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${entry.from} → ${entry.to}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.weight(1f))
                Text(
                    entry.engine,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                entry.sourceText,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                entry.translatedText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}