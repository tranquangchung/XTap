package com.xtap.app.core

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import android.util.Base64
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * Translation backend client.
 *
 * Endpoints:
 *  - POST https://api.aihubtranslator.com/api/v1/translator/text
 *    body {"from":..,"to":..,"text":..}  -> {"trans":..,"realProvider":..}
 *    (trans is newline-joined; line count must equal input block count)
 *  - key = fixed API key (header "key")
 *
 * Also supports the offline ML Kit translate engine.
 */
sealed class TranslateResult {
    data class Success(val translated: String, val realProvider: String) : TranslateResult()
    data class Failure(val message: String, val cause: Throwable? = null) : TranslateResult()
}

class TranslateEngine(
    private val packageName: String,
    private val client: OkHttpClient = defaultClient()
) {

    companion object {
        const val BASE_URL = "https://api.aihubtranslator.com/api/v1"
        const val ENGINE_GOOGLE = "Google Translate"
        const val ENGINE_DEEP = "Deep Translate"
        const val ENGINE_GEMINI = "Gemini AI Translate"
        const val ENGINE_CHATGPT = "ChatGPT Translate"
        const val ENGINE_OFFLINE = "Offline Translate"
        const val ENGINE_YANDEX = "Yandex"
        const val ENGINE_MICROSOFT = "Microsoft"
        const val ENGINE_BAIDU = "Baidu"

        val ALL_ENGINES = listOf(
            ENGINE_GOOGLE, ENGINE_DEEP, ENGINE_GEMINI, ENGINE_CHATGPT,
            ENGINE_OFFLINE, ENGINE_YANDEX, ENGINE_MICROSOFT, ENGINE_BAIDU
        )

        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()

        /** Backend API key (owner-issued, fixed value). */
        const val BACKEND_KEY = "Y29tLnRhcF90b190cmFuc2xhdGUuc25hcF90cmFuc2xhdGU="

        /** Sent in the "key" header of every request. */
        fun apiKey(): String =
            BACKEND_KEY
    }

    @Serializable
    data class GoogleRequest(val from: String, val to: String, val text: String)

    @Serializable
    data class ProviderRequest(
        val from: String,
        val to: String,
        val text: String,
        val provider: String,
        val vip: Boolean = false
    )

    @Serializable
    data class GoogleResponse(
        val trans: String = "",
        @SerialName("realProvider") val realProvider: String = ""
    )

    @Serializable
    data class ProviderResponse(
        val trans: String = "",
        val provider: String = "",
        @SerialName("realProvider") val realProvider: String = ""
    )


    /**
     * Translates [blocks] (already joined with "\n") in a single call.
     * [from]/[to] are BCP-47 codes ("auto" allowed for source).
     */
    suspend fun translateBlocks(
        blocks: List<String>,
        from: String,
        to: String,
        engine: String
    ): TranslateResult {
        if (blocks.isEmpty()) return TranslateResult.Success("", "")
        val text = TextBlockGrouper.join(blocks)
        return when (engine) {
            ENGINE_GOOGLE -> callGoogle(text, from, to)
            ENGINE_OFFLINE -> TranslateResult.Failure(
                "Offline translate needs the on-device engine which is no longer " +
                    "bundled (16 MB). Pick an online engine instead."
            )
            else -> callProvider(text, from, to, engine)
        }
    }

    private suspend fun callGoogle(text: String, from: String, to: String): TranslateResult =
        post("$BASE_URL/translator/text", GoogleRequest(from, to, text)) { body ->
            json.decodeFromString<GoogleResponse>(body)
        }?.let { TranslateResult.Success(it.trans, it.realProvider) }
            ?: TranslateResult.Failure("Máy chủ dịch từ chối hoặc không kết nối được")

    private suspend fun callProvider(text: String, from: String, to: String, engine: String): TranslateResult {
        val provider = when (engine) {
            ENGINE_DEEP -> "DeepL"
            ENGINE_GEMINI -> "Gemini"
            ENGINE_CHATGPT -> "ChatGPT"
            ENGINE_YANDEX -> "Yandex"
            ENGINE_MICROSOFT -> "Microsoft"
            ENGINE_BAIDU -> "Baidu"
            else -> "Google"
        }
        return post("$BASE_URL/translator/text", ProviderRequest(from, to, text, provider)) { body ->
            json.decodeFromString<ProviderResponse>(body)
        }?.let { TranslateResult.Success(it.trans, it.realProvider) }
            ?: TranslateResult.Failure("Máy chủ dịch từ chối hoặc không kết nối được")
    }

    // reified payload type: with `payload: Any` the serializer lookup threw for
    // every call, so every translation silently failed ("Failed translate").
    private suspend inline fun <reified P, T> post(url: String, payload: P, crossinline parse: (String) -> T): T? =
        withContext(Dispatchers.IO) { postBlocking(url, json.encodeToString(kotlinx.serialization.serializer<P>(), payload), parse) }

    private inline fun <T> postBlocking(url: String, payloadJson: String, parse: (String) -> T): T? {
        return try {
            val body = payloadJson
                .toRequestBody("application/json; charset=utf-8".toMediaType())
            val request = Request.Builder()
                .url(url)
                .post(body)
                .addHeader("key", apiKey())
                .addHeader("Content-Type", "application/json")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    DiagLog.log("translate HTTP ${response.code}: ${response.body?.string()?.take(200)}")
                    return null
                }
                val raw = response.body?.string() ?: return null
                parse(raw)
            }
        } catch (e: Exception) {
            DiagLog.log("translate error: ${e.javaClass.simpleName}: ${e.message}")
            null
        }
    }
}