package com.xtap.app.core

import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Builds the real request against a fake transport (no network). */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class TranslateEngineRequestTest {
    private var seen: Request? = null
    private var seenBody = ""

    private fun engine(code: Int, body: String) = TranslateEngine(
        "com.xtap.app",
        OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            val req = chain.request(); seen = req
            seenBody = Buffer().also { req.body?.writeTo(it) }.readUtf8()
            Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(code).message("x")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }).build()
    )

    @Test fun sendsOldAppKeyHeaderAndParsesResult() = runBlocking {
        val r = engine(200, """{"trans":"Xin chào","realProvider":"g"}""")
            .translateBlocks(listOf("Hello"), "en", "vi", TranslateEngine.ENGINE_GOOGLE)
        assertEquals(TranslateResult.Success("Xin chào", "g"), r)
        // base64("com.xtap.app")
        assertEquals("Y29tLnRhcF90b190cmFuc2xhdGUuc25hcF90cmFuc2xhdGU=", seen!!.header("key"))
        assertEquals("https://api.aihubtranslator.com/api/v1/translator/text", seen!!.url.toString())
        assertTrue(seenBody, seenBody.contains("\"from\":\"en\"") && seenBody.contains("\"to\":\"vi\"") && seenBody.contains("Hello"))
    }

    @Test fun providerEngineAlsoSerializes() = runBlocking {
        val r = engine(200, """{"trans":"A","provider":"DeepL"}""")
            .translateBlocks(listOf("a"), "en", "vi", TranslateEngine.ENGINE_DEEP)
        assertTrue(r is TranslateResult.Success)
        assertTrue(seenBody, seenBody.contains("\"provider\":\"DeepL\""))
    }

    @Test fun http403IsAFailureNotACrash() = runBlocking {
        val r = engine(403, """{"message":"Invalid secret"}""")
            .translateBlocks(listOf("a"), "en", "vi", TranslateEngine.ENGINE_GOOGLE)
        assertTrue(r is TranslateResult.Failure)
    }
}
