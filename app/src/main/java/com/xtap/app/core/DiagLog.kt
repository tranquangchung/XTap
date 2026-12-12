package com.xtap.app.core

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Small on-device diagnostic log (filesDir/diag.txt, last ~300 lines) so a
 * tester can copy what happened (Settings > Báo lỗi) without adb.
 * Also records uncaught crashes.
 */
object DiagLog {
    private const val MAX_LINES = 300
    @Volatile private var file: File? = null
    private val fmt = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US)

    fun init(context: Context) {
        file = File(context.filesDir, "diag.txt")
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching { log("CRASH in ${t.name}: ${android.util.Log.getStackTraceString(e).take(3000)}") }
            prev?.uncaughtException(t, e)
        }
    }

    @Synchronized
    fun log(msg: String) {
        val f = file ?: return
        runCatching {
            f.appendText("${fmt.format(Date())} $msg\n")
            if (f.length() > 64_000) {
                val lines = f.readLines().takeLast(MAX_LINES)
                f.writeText(lines.joinToString("\n", postfix = "\n"))
            }
        }
    }

    fun read(): String = runCatching { file?.readText().orEmpty() }.getOrDefault("")

    fun clear() { runCatching { file?.writeText("") } }
}
