package com.xtap.app.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.xtap.app.AppContainer
import com.xtap.app.XTapApp
import com.xtap.app.ui.screens.HomeScreen
import com.xtap.app.ui.screens.OnboardingScreen
import com.xtap.app.ui.screens.SettingsScreen
import com.xtap.app.ui.theme.XTapTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch

/**
 * Single Activity (architecture requirement). Navigation via Compose NavHost:
 * onboarding -> home -> settings.
 */
class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_START_TRANSLATE = "start_translate"
    }

    private val container: AppContainer by lazy { (application as XTapApp).container }

    /** Xiaomi/Redmi/POCO (MIUI/HyperOS) hide overlays of background apps unless
     *  "Display pop-up windows while running in the background" is on. */
    private val isXiaomi: Boolean
        get() = Build.MANUFACTURER.lowercase().let { it.contains("xiaomi") || it.contains("redmi") || it.contains("poco") }
    private var showMiuiGuide by androidx.compose.runtime.mutableStateOf(false)
    private val prefs by lazy { getSharedPreferences("ui_flags", Context.MODE_PRIVATE) }

    private fun openMiuiPermissions() {
        val miui = Intent("miui.intent.action.APP_PERM_EDITOR").apply {
            setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
            putExtra("extra_pkgname", packageName)
        }
        val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
        runCatching { startActivity(miui) }.onFailure { runCatching { startActivity(fallback) } }
    }

    private val mediaProjectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data
            if (data != null) {
                // Hand the projection result to the translate service.
                TranslateService.startWithProjection(this, result.resultCode, data)
            }
        }
        finish()
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* result handled by onboarding UI state */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        // System splash screen: dismissed as soon as the first Compose frame
        // is ready - no artificial delay (cold-start requirement).
        installSplashScreen()
        super.onCreate(savedInstanceState)
        val activityContext = this
        setContent {
            val settings by container.settingsRepository.settingsFlow
                .collectAsState(initial = null)

            XTapTheme(themeMode = settings?.theme ?: "system") {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val navController = rememberNavController()
                    val startDestination = "home" // no permission screen: permissions are asked when needed

                    if (showMiuiGuide) {
                        // Shown BEFORE any settings screen opens, so the user knows what to switch on there.

                        androidx.compose.material3.AlertDialog(
                            onDismissRequest = { showMiuiGuide = false },
                            title = { androidx.compose.material3.Text("Cần bật quyền để dịch màn hình") },
                            text = {
                                androidx.compose.material3.Text(
                                    if (isXiaomi)
                                        "Bấm \"Mở cài đặt\" → mục Quyền khác (Other permissions), bật cho XTap:\n\n" +
                                            "• Hiển thị cửa sổ bật lên (Display pop-up windows)\n" +
                                            "• Hiển thị cửa sổ bật lên khi đang chạy trong nền (Display pop-up windows while running in the background)\n" +
                                            "• Mở cửa sổ mới khi đang chạy trong nền (Open new windows while running in the background)\n\n" +
                                            "Chọn \"Luôn cho phép\", rồi quay lại app và bấm \"Đã bật xong\"."
                                    else
                                        "Bấm \"Mở cài đặt\", chọn XTap và bật \"Hiển thị trên ứng dụng khác\" (Display over other apps), " +
                                            "rồi quay lại app và bấm \"Đã bật xong\"."
                                )
                            },
                            confirmButton = {
                                androidx.compose.material3.TextButton(onClick = {
                                    if (!Settings.canDrawOverlays(activityContext)) {
                                        android.widget.Toast.makeText(activityContext,
                                            "Chưa bật \"Hiển thị cửa sổ bật lên\" — bấm Mở cài đặt", android.widget.Toast.LENGTH_LONG).show()
                                        return@TextButton
                                    }
                                    if (isXiaomi) prefs.edit().putBoolean("miui_bg_popup_ok", true).apply()
                                    showMiuiGuide = false
                                    requestMediaProjection()
                                }) { androidx.compose.material3.Text("Đã bật xong") }
                            },
                            dismissButton = {
                                androidx.compose.material3.TextButton(onClick = {
                                    if (isXiaomi) openMiuiPermissions()
                                    else runCatching {
                                        startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                                    }
                                }) { androidx.compose.material3.Text("Mở cài đặt") }
                            }
                        )
                    }
                    NavHost(navController = navController, startDestination = startDestination) {
                        composable("onboarding") {
                            OnboardingScreen(
                                onFinished = {
                                    lifecycleScope.launch {
                                        container.settingsRepository.setOnboarded(true)
                                    }
                                    navController.navigate("home") {
                                        popUpTo("onboarding") { inclusive = true }
                                    }
                                },
                                onRequestNotificationPermission = { /* app shows no notifications */ },
                                onRequestOverlayPermission = {
                                    startActivity(
                                        Intent(
                                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                            Uri.parse("package:$packageName")
                                        )
                                    )
                                },
                                hasOverlayPermission = { Settings.canDrawOverlays(activityContext) },
                                hasNotificationPermission = { true }
                            )
                        }
                        composable("home") {
                            HomeScreen(
                                container = container,
                                onOpenSettings = { navController.navigate("settings") },
                                onStartTranslate = {
                                    val ready = Settings.canDrawOverlays(activityContext) &&
                                        (!isXiaomi || prefs.getBoolean("miui_bg_popup_ok", false))
                                    if (ready) requestMediaProjection() else showMiuiGuide = true
                                }
                                ,
                                onQuickDict = {
                                    if (Settings.canDrawOverlays(activityContext)) {
                                        // Same as Start translate: show the bubble, hide the app.
                                        com.xtap.app.ui.QuickDictService.start(activityContext, asBubble = true)
                                        finish()
                                    } else {
                                        android.widget.Toast.makeText(activityContext,
                                            "Hãy bật \"Hiển thị trên ứng dụng khác\" cho XTap rồi bấm lại",
                                            android.widget.Toast.LENGTH_LONG).show()
                                        activityContext.startActivity(android.content.Intent(
                                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                            android.net.Uri.parse("package:" + activityContext.packageName)))
                                    }
                                }
                            )
                        }
                        composable("settings") {
                            SettingsScreen(
                                container = container,
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }

    private fun requestMediaProjection() {
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val intent = manager.createScreenCaptureIntent()
        mediaProjectionLauncher.launch(intent)
    }
}