# ---- ML Kit (unbundled: models come from Play services; only the thin
# client API classes are referenced reflectively) ----
-keep class com.google.mlkit.vision.text.** { *; }
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.internal.mlkit_vision_text_**

# ---- OkHttp / OkIO ----
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# ---- kotlinx.serialization ----
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.xtap.app.**$$serializer { *; }
-keepclassmembers class com.xtap.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.xtap.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# ---- Keep app model classes used by reflection/serialization ----
-keep class com.xtap.app.data.model.** { *; }

# NOTE: the previous blanket "-keep class androidx.compose.** { *; }" was
# removed - it disabled most of R8's shrinking. Compose ships its own rules.

# ---- R8 full mode friendly: no reflection on our own classes besides
# serialization (covered above). ----