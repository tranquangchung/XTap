package com.xtap.app.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import android.app.AppOpsManager
import android.content.Context
import android.os.Build
import android.os.Process
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.material3.TextButton
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * Step-by-step permission onboarding: overlay, notifications, (media
 * projection is requested at first use).
 */
@Composable
fun OnboardingScreen(
    onFinished: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    hasOverlayPermission: () -> Boolean,
    hasNotificationPermission: () -> Boolean
) {
    val context = LocalContext.current
    var overlayGranted by remember { mutableStateOf(hasOverlayPermission()) }
    var notificationGranted by remember { mutableStateOf(hasNotificationPermission()) }
    fun overlayOk(): Boolean = hasOverlayPermission() || overlayAppOpAllowed(context)
    var waitingForOverlay by remember { mutableStateOf(false) }
    // While the user is in Settings, poll; as soon as the toggle is on, bring the app back.
    LaunchedEffect(waitingForOverlay) {
        if (!waitingForOverlay) return@LaunchedEffect
        repeat(120) {
            delay(500)
            if (overlayOk()) {
                overlayGranted = true
                waitingForOverlay = false
                context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
                    it.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(it) }
                }
                return@LaunchedEffect
            }
        }
        waitingForOverlay = false
    }

    // Re-check permissions every time the screen resumes: after returning from the
    // overlay settings page and after the notification permission dialog closes.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                overlayGranted = overlayOk()
                notificationGranted = hasNotificationPermission()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "XTap",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Translate anything on your screen with a single tap. No ads, faster, modern.",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(32.dp))

        PermissionStep(
            title = "Display over other apps",
            description = "Needed to show the floating bubble and translation results.",
            icon = { Icon(Icons.Filled.Info, contentDescription = null) },
            granted = overlayGranted,
            onRequest = {
                waitingForOverlay = true
                val direct = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}")
                )
                runCatching { context.startActivity(direct) }.onFailure {
                    runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)) }
                }
            }
        )
        Spacer(Modifier.height(12.dp))

        Spacer(Modifier.height(20.dp))

        if (!overlayGranted) {
            Text(
                text = "Bấm Allow → nếu thấy danh sách, chọn đúng dòng \"XTap\" → bật công tắc. App sẽ tự quay lại.",
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(12.dp))
        }
        // Overlay is required for the core feature; notifications are optional.
        Button(
            onClick = onFinished,
            enabled = true,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (overlayGranted) "Get started" else "Bỏ qua, bật sau")
        }

    }
}

@Composable
private fun PermissionStep(
    title: String,
    description: String,
    icon: @Composable () -> Unit,
    granted: Boolean,
    onRequest: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            icon()
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            if (granted) {
                Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = "Granted",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            } else {
                Button(onClick = onRequest) { Text("Allow") }
            }
        }
    }
}

/** AppOps check: more reliable than canDrawOverlays() right after returning from Settings on some ROMs. */
private fun overlayAppOpAllowed(context: Context): Boolean = runCatching {
    val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
    val mode = if (Build.VERSION.SDK_INT >= 29)
        ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, Process.myUid(), context.packageName)
    else @Suppress("DEPRECATION")
        ops.checkOpNoThrow(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, Process.myUid(), context.packageName)
    mode == AppOpsManager.MODE_ALLOWED
}.getOrDefault(false)
