package com.example

import com.example.data.remote.PartnerStatusPayload
import com.example.data.remote.PartnerSyncClient
import com.example.data.remote.SyncResult
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PartnerSyncClientTest {

    private val client = PartnerSyncClient()

    private fun fakeClient(statusCode: Int, body: String, onRequest: (okhttp3.Request) -> Unit = {}): PartnerSyncClient {
        val interceptor = Interceptor { chain ->
            val req = chain.request()
            onRequest(req)
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(statusCode)
                .message("Mock")
                .body(body.toResponseBody("application/json; charset=utf-8".toMediaType()))
                .build()
        }
        val okHttp = OkHttpClient.Builder().addInterceptor(interceptor).build()
        return PartnerSyncClient(httpClient = okHttp)
    }

    @Test
    fun `validates PC server URLs properly`() {
        assertTrue(client.isValidServerUrl("http://192.168.1.50:8080"))
        assertTrue(client.isValidServerUrl("https://luna.myhome.org"))
        assertFalse(client.isValidServerUrl(""))
        assertFalse(client.isValidServerUrl("ftp://192.168.1.50"))
        assertFalse(client.isValidServerUrl("192.168.1.50:8080"))
        assertFalse(client.isValidServerUrl("http://192.168.1.50:99999"))
        assertFalse(client.isValidServerUrl("http://192.168.1.50:8080 bad"))
    }

    @Test
    fun `normalizes trailing slash and api suffix`() {
        assertEquals("http://192.168.1.50:8080", client.normalizeBaseUrl("http://192.168.1.50:8080/"))
        assertEquals("http://192.168.1.50:8080", client.normalizeBaseUrl("http://192.168.1.50:8080/api/"))
    }

    @Test
    fun `validates pair codes against path traversal and short strings`() {
        assertTrue(client.isValidPairCode("LUNA72"))
        assertTrue(client.isValidPairCode("ab_12-cd"))
        assertFalse(client.isValidPairCode("AB"))
        assertFalse(client.isValidPairCode("../admin"))
        assertFalse(client.isValidPairCode("LUNA 72"))
    }

    @Test
    fun `payload roundtrip and malformed json handling`() {
        val original = PartnerStatusPayload(
            ownerName = "Аня",
            cycleDay = 23,
            cycleLength = 28,
            periodLength = 5,
            phaseName = "Лютеиновая фаза",
            daysUntilNextPeriod = 6,
            daysUntilOvulation = 20,
            nextPeriodDateLabel = "5 янв. 2027 г.",
            moods = listOf("calm", "tender"),
            symptoms = listOf("needs_care"),
            note = "Хочется чая",
            painLevel = 7,
            lastPeriodAlertAtMillis = 1700000000000L,
            updatedAtMillis = 1700000001000L,
        )
        val json = client.encodeStatusPayload(original)
        val decoded = client.decodeStatusPayload(json)
        assertNotNull(decoded)
        assertEquals(original, decoded)
        assertEquals(7, decoded?.painLevel)

        val legacyDecoded = client.decodeStatusPayload("""{"ownerName":"Аня","cycleDay":1}""")
        assertNotNull(legacyDecoded)
        assertEquals(0, legacyDecoded?.painLevel)
        assertNull(client.decodeStatusPayload("not-json"))
    }

    @Test
    fun `health check and pair lifecycle parse valid responses and surface Russian errors`() = runTest {
        val okHealth = fakeClient(200, """{"status":"ok"}""")
        assertTrue(okHealth.checkHealth("http://192.168.1.50:8080") is SyncResult.Success)

        val badHealth = fakeClient(200, """<html>nginx</html>""")
        val badHealthRes = badHealth.checkHealth("http://192.168.1.50:8080")
        assertTrue(badHealthRes is SyncResult.Error)

        val emptyHealth = fakeClient(200, "")
        assertTrue(emptyHealth.checkHealth("http://192.168.1.50:8080") is SyncResult.Error)

        val missingTokenCreate = fakeClient(200, """{"pairCode":"LUNA42","ownerToken":""}""")
        assertTrue(missingTokenCreate.createPair("http://192.168.1.50:8080", "Аня") is SyncResult.Error)

        val unauthorized = fakeClient(401, """{"error":"unauthorized"}""")
        val unauthRes = unauthorized.fetchStatus("http://192.168.1.50:8080", "LUNA42", "bad")
        assertTrue(unauthRes is SyncResult.Error)
        assertTrue((unauthRes as SyncResult.Error).messageRu.contains("доступ", ignoreCase = true))
        assertFalse(unauthRes.isServerOffline)

        val notFound = fakeClient(404, """{"error":"not_found"}""")
        val notFoundRes = notFound.fetchStatus("http://192.168.1.50:8080", "LUNA42", "tok")
        assertTrue(notFoundRes is SyncResult.Error)
        assertFalse((notFoundRes as SyncResult.Error).isServerOffline)

        val serverErr = fakeClient(500, """{"error":"internal"}""")
        val serverErrRes = serverErr.fetchStatus("http://192.168.1.50:8080", "LUNA42", "tok")
        assertTrue(serverErrRes is SyncResult.Error)
        assertTrue((serverErrRes as SyncResult.Error).isServerOffline)

        val ioFailClient = PartnerSyncClient(
            httpClient = OkHttpClient.Builder()
                .addInterceptor { throw java.io.IOException("timeout") }
                .build()
        )
        val ioRes = ioFailClient.fetchStatus("http://192.168.1.50:8080", "LUNA42", "tok")
        assertTrue(ioRes is SyncResult.Error)
        assertTrue((ioRes as SyncResult.Error).isServerOffline)

        val invalidPushRes = client.pushStatus(
            "http://192.168.1.50:8080/api/",
            "!",
            "secret-owner-token",
            PartnerStatusPayload(ownerName = "Аня"),
        )
        assertTrue(invalidPushRes is SyncResult.Error)
        assertFalse((invalidPushRes as SyncResult.Error).isServerOffline)

        var capturedHeader = ""
        var capturedCacheControl = ""
        val pushOk2 = fakeClient(200, """{"status":"ok"}""") { req ->
            capturedHeader = req.header("X-Pair-Token").orEmpty()
            capturedCacheControl = req.header("Cache-Control").orEmpty()
        }
        val pushRes = pushOk2.pushStatus(
            "http://192.168.1.50:8080/api/",
            "luna42",
            "secret-owner-token",
            PartnerStatusPayload(ownerName = "Аня"),
        )
        assertTrue(pushRes is SyncResult.Success)
        assertEquals("secret-owner-token", capturedHeader)
        assertTrue(capturedCacheControl.contains("no-cache"))

        var hitNetwork = false
        val guardedClient = fakeClient(200, """{"status":"ok"}""") { hitNetwork = true }
        val emptyTokenPush = guardedClient.pushStatus(
            "http://192.168.1.50:8080",
            "LUNA42",
            "   ",
            PartnerStatusPayload(ownerName = "Аня"),
        )
        val emptyTokenFetch = guardedClient.fetchStatus("http://192.168.1.50:8080", "LUNA42", "")
        assertFalse(hitNetwork)
        assertTrue(emptyTokenPush is SyncResult.Error && !emptyTokenPush.isServerOffline)
        assertTrue(emptyTokenFetch is SyncResult.Error && !emptyTokenFetch.isServerOffline)
    }
}
