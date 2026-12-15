plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// Release signing credentials come from gradle.properties (not committed) or env vars.
val tapStorePassword: String? = (findProperty("xtap.store.password") ?: System.getenv("XTAP_STORE_PASSWORD"))?.toString()
val tapKeyPassword: String? = (findProperty("xtap.key.password") ?: System.getenv("XTAP_KEY_PASSWORD"))?.toString()

android {
    namespace = "com.xtap.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.xtap.app"
        minSdk = 32
        targetSdk = 35
        versionCode = 11
        versionName = "1.6.2"
        vectorDrawables.useSupportLibrary = true
        // App UI is English-only (all user-visible strings live in values/strings.xml,
        // the rest of the UI is dynamic). Keep only English + RTL fallbacks.
        resourceConfigurations += listOf("en")
    }

    signingConfigs {
        if (tapStorePassword != null) {
            create("release") {
                storeFile = file("../keystore/xtap-release.jks")
                storePassword = tapStorePassword
                keyAlias = "xtap"
                keyPassword = tapKeyPassword
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            // R8 full mode (AGP 8.x enables it by default with minify; be explicit)
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.isReturnDefaultValues = true
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    // IELTS listening audio: mp3/m4a are already compressed - store them
    // uncompressed in the APK so ExoPlayer can stream straight from the
    // asset (no unpack step, no double-compression waste).
    androidResources {
        noCompress += setOf("ttf")
    }
    packaging {
        jniLibs {
            // Compress native libs in the APK (stored uncompressed only wastes
            // space; .so files compress ~50%).
            useLegacyPackaging = false
        }
        resources {
            excludes += setOf(
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE*",
                "META-INF/NOTICE*",
                "META-INF/*.version",
                "META-INF/proguard/*",
                "META-INF/{AL2.0,LGPL2.1}",
                "META-INF/*.kotlin_module",
                "kotlin/**",
                "kotlin-tooling-metadata.json",
                "DebugProbesKt.bin",
                "google-services.json"
            )
        }
    }
    lint {
        abortOnError = false
    }

    // ABI splits: ship one APK per ABI, no universal.
    // arm64-v8a only: minSdk 32 (Android 12+) devices in the wild are all arm64;
    // the old 32-bit support is dropped (see OPTIMIZE.md trade-offs).
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a")
            isUniversalApk = false
        }
    }

    bundle {
        abi { enableSplit = true }
        language { enableSplit = false }
        density { enableSplit = false }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-service:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.activity:activity-ktx:1.9.3")

    // Compose Material 3
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    // Only the icons actually used (Search/Settings/SwapHoriz/Translate/History/
    // PhotoCamera/Notifications/CheckCircle/ArrowBack) - NOT icons-extended.
    implementation("androidx.compose.material:material-icons-core")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.compose.ui:ui-tooling-preview")

    // Navigation
    implementation("androidx.navigation:navigation-compose:2.8.4")

    // DataStore preferences
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    // Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // JSON serialization
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")

    // OkHttp for the translation backend
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // ML Kit text recognition - UNBUNDLED variant: the language models are
    // downloaded on demand by Google Play services instead of being shipped in
    // the APK (saves ~5.4 MB of bundled models + keeps the APK small).
    // Latin is the default script; zh/ja/ko/hi are fetched lazily by Play.
    // Latin OCR model bundled in the APK: works on first tap, no Play Services download.
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("com.google.mlkit:text-recognition-chinese:16.0.1")
    implementation("com.google.mlkit:text-recognition-devanagari:16.0.1")
    implementation("com.google.mlkit:text-recognition-japanese:16.0.1")
    implementation("com.google.mlkit:text-recognition-korean:16.0.1")
    // On-device language identification for the "Auto" source language
    implementation("com.google.mlkit:language-id:17.0.6")

    // NOTE: com.google.mlkit:translate (on-device translate) was REMOVED.
    // It bundled ~16 MB of libtranslate_jni.so per ABI and no language models
    // were ever wired up (OfflineTranslator was never implemented). Offline
    // translation now fails gracefully with a clear message.

    // NOTE: CameraX removed - the app captures via MediaProjection only;
    // nothing referenced ProcessCameraProvider (saves ~2 MB + dex).

    // NOTE: Coil removed - no AsyncImage usage anywhere (saves ~1.5 MB).

    // Baseline profiles: pre-compiled startup/translate-path AOT code.
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")

    // XZ for Java (pure Java, ~120 KB): unpack the dictionary DB assets on
    // first launch (see tools/build_dict_db.py + DictDatabaseManager).

    // WorkManager: first-launch dictionary unpack job with progress notification.

    // LocalBroadcastManager: lightweight in-app broadcasts (player state -> UI).
    implementation("androidx.localbroadcastmanager:localbroadcastmanager:1.1.0")

    // Media3: ExoPlayer for dictionary pronunciation + the IELTS listening
    // player (MediaSessionService, foreground mediaPlayback, lock screen /
    // Bluetooth media buttons, audio focus).

    // Unit tests
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("org.robolectric:robolectric:4.13")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
}