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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.xtap.app.AppContainer
import com.xtap.app.core.TranslateEngine
import com.xtap.app.data.Languages
import com.xtap.app.ui.LanguagePickerSheet
import kotlinx.coroutines.launch

/**
 * Settings screen: engine pickers, language pickers, bubble appearance,
 * result style, behavior toggles. All persisted via DataStore.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    container: AppContainer,
    onBack: () -> Unit
) {
    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = null)
    // derivedStateOf: downstream recompositions only when a *used* field
    // actually changes, not on every Settings emission.
    val sourceLabel by remember(settings) {
        derivedStateOf { settings?.sourceLanguage ?: "English" }
    }
    var showSourcePicker by remember { mutableStateOf(false) }
    var showTargetPicker by remember { mutableStateOf(false) }
    var showEnginePicker by remember { mutableStateOf(false) }
    var showOcrPicker by remember { mutableStateOf(false) }

    // One scope for the whole screen (replaces per-tap CoroutineScope allocs).
    // rememberCoroutineScope: cancelled automatically when the screen leaves
    // the composition (no leaked scope).
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val s = settings ?: return@Column

            SectionTitle("Translation")
            SettingRow(label = "Translation engine", value = s.translationEngine) {
                showEnginePicker = true
            }
            SettingRow(label = "OCR engine", value = s.ocrEngine) {
                showOcrPicker = true
            }
            SettingRow(label = "Source language", value = sourceLabel) {
                showSourcePicker = true
            }
            SettingRow(label = "Target language", value = s.targetLanguage) {
                showTargetPicker = true
            }
            ToggleRow(
                label = "Smart language detect (follow the language on screen)",
                checked = s.smartLanguage,
                onChange = { v ->
                    scope.launch {
                        container.settingsRepository.update { it[com.xtap.app.data.SettingsRepository.SMART_LANGUAGE] = v }
                    }
                }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            SectionTitle("Floating bubble")
            ToggleRow(
                label = "Auto move & dim",
                checked = s.autoMoveDim,
                onChange = { v ->
                    scope.launch {
                        container.settingsRepository.update { it[com.xtap.app.data.SettingsRepository.AUTO_MOVE_DIM] = v }
                    }
                }
            )
            ToggleRow(
                label = "Touch through when idle",
                checked = s.autoTouchThrough,
                onChange = { v ->
                    scope.launch {
                        container.settingsRepository.update { it[com.xtap.app.data.SettingsRepository.AUTO_TOUCH_THROUGH] = v }
                    }
                }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            SectionTitle("Result style")
            ToggleRow(
                label = "Manga mode",
                checked = s.mangaMode,
                onChange = { v ->
                    scope.launch {
                        container.settingsRepository.update { it[com.xtap.app.data.SettingsRepository.MANGA_MODE] = v }
                    }
                }
            )
            ToggleRow(
                label = "Uppercase",
                checked = s.uppercase,
                onChange = { v ->
                    scope.launch {
                        container.settingsRepository.update { it[com.xtap.app.data.SettingsRepository.UPPERCASE] = v }
                    }
                }
            )
            ToggleRow(
                label = "Center text",
                checked = s.center,
                onChange = { v ->
                    scope.launch {
                        container.settingsRepository.update { it[com.xtap.app.data.SettingsRepository.CENTER] = v }
                    }
                }
            )
            ToggleRow(
                label = "Tap to close result",
                checked = s.tapCloseResult,
                onChange = { v ->
                    scope.launch {
                        container.settingsRepository.update { it[com.xtap.app.data.SettingsRepository.TAP_CLOSE_RESULT] = v }
                    }
                }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            SectionTitle("Appearance")
            val themeOptions = listOf("system" to "System", "light" to "Light", "dark" to "Dark")
            Text("Theme", style = MaterialTheme.typography.titleSmall)
            themeOptions.forEach { (value, label) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(selected = s.theme == value, onClick = {
                            scope.launch {
                                container.settingsRepository.update { it[com.xtap.app.data.SettingsRepository.THEME] = value }
                            }
                        }),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = s.theme == value, onClick = null)
                    Text(label)
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            BugNotebook()
            Spacer(Modifier.height(32.dp))
        }
    }

    if (showSourcePicker) {
        LanguagePickerSheet(
            title = "Source language",
            languages = Languages.SOURCE_LIST,
            onDismiss = { showSourcePicker = false },
            onSelect = { lang ->
                showSourcePicker = false
                scope.launch {
                    container.settingsRepository.setSourceLanguage(lang)
                }
            }
        )
    }
    if (showTargetPicker) {
        LanguagePickerSheet(
            title = "Target language",
            languages = Languages.TARGET_LIST,
            onDismiss = { showTargetPicker = false },
            onSelect = { lang ->
                showTargetPicker = false
                scope.launch {
                    container.settingsRepository.setTargetLanguage(lang)
                }
            }
        )
    }
    if (showEnginePicker) {
        LanguagePickerSheet(
            title = "Translation engine",
            // Offline Translate removed from the picker: the on-device ML Kit
            // translate engine (16 MB/ABI) is no longer bundled.
            languages = TranslateEngine.ALL_ENGINES.filter { it != TranslateEngine.ENGINE_OFFLINE },
            onDismiss = { showEnginePicker = false },
            onSelect = { engine ->
                showEnginePicker = false
                scope.launch {
                    container.settingsRepository.update {
                        it[com.xtap.app.data.SettingsRepository.TRANSLATION_ENGINE] = engine
                    }
                }
            }
        )
    }
    if (showOcrPicker) {
        LanguagePickerSheet(
            title = "OCR engine",
            languages = listOf("Device Text Recognition", "Cloud Text Recognition"),
            onDismiss = { showOcrPicker = false },
            onSelect = { engine ->
                showOcrPicker = false
                scope.launch {
                    container.settingsRepository.update {
                        it[com.xtap.app.data.SettingsRepository.OCR_ENGINE] = engine
                    }
                }
            }
        )
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary
    )
}

@Composable
private fun SettingRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickableRow(onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(
                value,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

private fun Modifier.clickableRow(onClick: () -> Unit): Modifier = this.clickable(onClick = onClick)