package com.xtap.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.xtap.app.BuildConfig

/**
 * Tester's bug notebook (Settings > Báo lỗi): notes are kept on the device
 * (SharedPreferences, one note per line) and copied as one list to paste
 * into a chat. No network.
 */
private const val PREFS = "bug_notebook"
private const val KEY = "notes"

private fun load(ctx: Context): List<String> =
    ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "").orEmpty()
        .split('\n').filter { it.isNotBlank() }

private fun store(ctx: Context, notes: List<String>) {
    ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        .putString(KEY, notes.joinToString("\n")).apply()
}

@Composable
fun BugNotebook() {
    val ctx = LocalContext.current
    val notes = remember { mutableStateListOf<String>().apply { addAll(load(ctx)) } }
    var text by rememberSaveable { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text("Báo lỗi", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Text(
            "Ghi lại lỗi gặp khi dùng, rồi bấm Sao chép tất cả và dán cho người sửa app.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            placeholder = { Text("Ví dụ: bấm ⇄ không đổi ngôn ngữ") },
            minLines = 2
        )
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(onClick = {
                val t = text.trim().replace('\n', ' ')
                if (t.isNotEmpty()) {
                    notes.add(t); store(ctx, notes); text = ""
                    Toast.makeText(ctx, "Đã ghi (${notes.size})", Toast.LENGTH_SHORT).show()
                }
            }) { Text("Ghi lỗi") }
            FilledTonalButton(onClick = {
                val diag = com.xtap.app.core.DiagLog.read().lines().takeLast(60).joinToString("\n")
                val all = "Lỗi XTap (${BuildConfig.VERSION_NAME}, ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}, Android ${android.os.Build.VERSION.RELEASE}):\n" +
                    notes.mapIndexed { i, n -> "${i + 1}. $n" }.joinToString("\n") +
                    "\n\n--- Nhật ký kỹ thuật ---\n" + diag
                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                if (cm != null) {
                    cm.setPrimaryClip(ClipData.newPlainText("bugs", all))
                    Toast.makeText(ctx, "Đã sao chép ${notes.size} lỗi", Toast.LENGTH_SHORT).show()
                }
            }) { Text("Sao chép tất cả") }
        }
        notes.forEachIndexed { i, n ->
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 1}. $n", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { notes.removeAt(i); store(ctx, notes) }) { Text("Xoá") }
            }
        }
        if (notes.isNotEmpty()) {
            TextButton(onClick = {
                if (confirmClear) { notes.clear(); store(ctx, notes); confirmClear = false } else confirmClear = true
            }) { Text(if (confirmClear) "Bấm lần nữa để xoá hết" else "Xoá hết") }
        }
    }
}
