package com.example

import com.example.feedback.FeedbackApiClient
import com.example.feedback.FeedbackConfig
import com.example.feedback.FeedbackDraft
import com.example.feedback.FeedbackRepository
import com.example.feedback.FeedbackStorage
import com.example.feedback.FeedbackSubmitRequest
import com.example.feedback.FeedbackSubmitResult
import com.example.feedback.FeedbackType
import com.example.feedback.FeedbackValidator
import com.example.feedback.PolicyLoadResult
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class FeedbackModuleTest {

    private class FakeFeedbackStorage(
        private var senderId: String = "",
    ) : FeedbackStorage {
        var draft: FeedbackDraft = FeedbackDraft()
        var lastSubmittedAtMillis: Long = 0L
        var generatedCount: Int = 0

        override suspend fun getOrCreateSenderId(): String {
            if (senderId.isBlank()) {
                generatedCount++
                senderId = "uuid-fixed-000$generatedCount"
            }
            return senderId
        }

        override suspend fun loadDraft(): FeedbackDraft = draft

        override suspend fun saveDraft(draft: FeedbackDraft) {
            this.draft = draft
        }

        override suspend fun clearDraft() {
            this.draft = FeedbackDraft()
        }

        override suspend fun getLastSubmittedAtMillis(): Long = lastSubmittedAtMillis

        override suspend fun setLastSubmittedAtMillis(timestampMillis: Long) {
            lastSubmittedAtMillis = timestampMillis
        }
    }

    private fun fakeApiClient(
        statusCode: Int,
        body: String,
        headers: Map<String, String> = emptyMap(),
        onRequest: (okhttp3.Request, String) -> Unit = { _, _ -> },
    ): FeedbackApiClient {
        val interceptor = Interceptor { chain ->
            val req = chain.request()
            val reqBodyText = req.body?.let { bodyObj ->
                val buffer = Buffer()
                bodyObj.writeTo(buffer)
                buffer.readUtf8()
            }.orEmpty()
            onRequest(req, reqBodyText)
            val builder = Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(statusCode)
                .message("Mock")
                .body(body.toResponseBody("application/json; charset=utf-8".toMediaType()))
            headers.forEach { (k, v) -> builder.header(k, v) }
            builder.build()
        }
        return FeedbackApiClient(httpClient = OkHttpClient.Builder().addInterceptor(interceptor).build())
    }

    private fun failingIoApiClient(): FeedbackApiClient = FeedbackApiClient(
        httpClient = OkHttpClient.Builder()
            .addInterceptor { throw IOException("timeout") }
            .build()
    )

    @Test
    fun `message validation enforces non-blank and max length`() {
        assertNotNull(FeedbackValidator.validateMessage("", 500))
        assertNotNull(FeedbackValidator.validateMessage("   \n\t  ", 500))
        assertNull(FeedbackValidator.validateMessage("Отлично работает!", 500))
        assertNull(FeedbackValidator.validateMessage("12345", 5))
        assertNotNull(FeedbackValidator.validateMessage("123456", 5))
        assertEquals("abc", FeedbackValidator.clampMessage("abcdef", 3))
    }

    @Test
    fun `policy loading parses rules maintenance state and handles network outage`() = runTest {
        val activeClient = fakeApiClient(
            statusCode = 200,
            body = """
                {
                  "acceptingReports": true,
                  "maintenanceMessage": "",
                  "allowedTypes": ["bug", "question"],
                  "maxMessageLength": 750,
                  "cooldownMinutes": 5
                }
            """.trimIndent(),
        )
        val activeRes = activeClient.fetchPolicy("https://argo.tail7674fb.ts.net:8443", "pulsehub")
        assertTrue(activeRes is PolicyLoadResult.Success)
        val policy = (activeRes as PolicyLoadResult.Success).policy
        assertTrue(policy.acceptingReports)
        assertEquals(listOf(FeedbackType.BUG, FeedbackType.QUESTION), policy.allowedTypes)
        assertEquals(750, policy.maxMessageLength)
        assertEquals(5, policy.cooldownMinutes)

        val closedClient = fakeApiClient(
            statusCode = 200,
            body = """
                {
                  "acceptingReports": false,
                  "maintenanceMessage": "Плановые работы до 18:00 МСК",
                  "allowedTypes": ["bug"],
                  "maxMessageLength": 500,
                  "cooldownMinutes": 0
                }
            """.trimIndent(),
        )
        val closedRes = closedClient.fetchPolicy("https://argo.tail7674fb.ts.net:8443", "pulsehub")
        assertTrue(closedRes is PolicyLoadResult.Success)
        val closedPolicy = (closedRes as PolicyLoadResult.Success).policy
        assertEquals(false, closedPolicy.acceptingReports)
        assertEquals("Плановые работы до 18:00 МСК", closedPolicy.maintenanceMessage)

        val offlineRes = failingIoApiClient().fetchPolicy("https://argo.tail7674fb.ts.net:8443", "pulsehub")
        assertTrue(offlineRes is PolicyLoadResult.Unavailable)
    }

    @Test
    fun `submit maps 200 201 400 403 429 and 503 status codes properly`() = runTest {
        val samplePayload = FeedbackSubmitRequest(
            appId = "pulsehub",
            type = "bug",
            message = "Не нажимается кнопка",
            senderName = "Оля",
            senderId = "uuid-123",
            appVersion = "1.0.7",
            deviceInfo = "Google Pixel, Android 15",
            attachmentCount = 0,
        )

        val ok200 = fakeApiClient(200, """{"status":"ok"}""")
            .submitFeedback("https://argo.tail7674fb.ts.net:8443", samplePayload)
        assertTrue(ok200 is FeedbackSubmitResult.Success)
        assertEquals("Спасибо! Обращение отправлено", (ok200 as FeedbackSubmitResult.Success).messageRu)

        val ok201 = fakeApiClient(201, """{"id":42}""")
            .submitFeedback("https://argo.tail7674fb.ts.net:8443", samplePayload)
        assertTrue(ok201 is FeedbackSubmitResult.Success)

        val bad400 = fakeApiClient(400, """{"error":"Сообщение слишком короткое"}""")
            .submitFeedback("https://argo.tail7674fb.ts.net:8443", samplePayload)
        assertTrue(bad400 is FeedbackSubmitResult.Rejected)
        assertEquals(400, (bad400 as FeedbackSubmitResult.Rejected).httpCode)
        assertEquals("Сообщение слишком короткое", bad400.messageRu)

        val forbidden403 = fakeApiClient(403, """{"error":"Приложение отключено"}""")
            .submitFeedback("https://argo.tail7674fb.ts.net:8443", samplePayload)
        assertTrue(forbidden403 is FeedbackSubmitResult.Rejected)
        assertEquals(403, (forbidden403 as FeedbackSubmitResult.Rejected).httpCode)
        assertEquals("Приложение отключено", forbidden403.messageRu)

        val rate429 = fakeApiClient(429, """{"error":"Подождите перед новой отправкой","retryAfterSeconds":120}""")
            .submitFeedback("https://argo.tail7674fb.ts.net:8443", samplePayload)
        assertTrue(rate429 is FeedbackSubmitResult.RateLimited)
        assertEquals(120L, (rate429 as FeedbackSubmitResult.RateLimited).retryAfterSeconds)
        assertEquals("Подождите перед новой отправкой", rate429.messageRu)

        val maint503 = fakeApiClient(503, """{"maintenanceMessage":"Сервер на обслуживании"}""")
            .submitFeedback("https://argo.tail7674fb.ts.net:8443", samplePayload)
        assertTrue(maint503 is FeedbackSubmitResult.Maintenance)
        assertEquals("Сервер на обслуживании", (maint503 as FeedbackSubmitResult.Maintenance).maintenanceMessageRu)
    }

    @Test
    fun `repository saves draft on network failure and clears draft with persisted senderId on success`() = runTest {
        val storage = FakeFeedbackStorage()
        val config = FeedbackConfig(
            baseUrl = "https://argo.tail7674fb.ts.net:8443",
            appId = "pulsehub",
            appVersion = "1.0.7",
        )

        val offlineRepo = FeedbackRepository(
            config = config,
            apiClient = failingIoApiClient(),
            storage = storage,
            deviceInfoProvider = { "TestPhone X, Android 14" },
            clockMillis = { 1_700_000_000_000L },
        )

        val failRes = offlineRepo.submitFeedback(
            type = FeedbackType.FEATURE,
            message = "Добавьте экспорт в PDF",
            senderName = "@test_user",
            maxMessageLength = 1000,
        )
        assertTrue(failRes is FeedbackSubmitResult.NetworkError)
        assertEquals("feature", storage.draft.typeCode)
        assertEquals("Добавьте экспорт в PDF", storage.draft.message)
        assertEquals("@test_user", storage.draft.senderName)
        assertEquals(0L, storage.lastSubmittedAtMillis)
        assertEquals(1, storage.generatedCount)

        var capturedJson = ""
        val onlineRepo = FeedbackRepository(
            config = config,
            apiClient = fakeApiClient(201, """{"id":"ok"}""") { _, body ->
                capturedJson = body
            },
            storage = storage,
            deviceInfoProvider = { "TestPhone X, Android 14" },
            clockMillis = { 1_700_000_123_456L },
        )

        val okRes = onlineRepo.submitFeedback(
            type = FeedbackType.FEATURE,
            message = "Добавьте экспорт в PDF",
            senderName = "@test_user",
            maxMessageLength = 1000,
        )
        assertTrue(okRes is FeedbackSubmitResult.Success)
        assertEquals("", storage.draft.message)
        assertEquals("", storage.draft.senderName)
        assertEquals(1_700_000_123_456L, storage.lastSubmittedAtMillis)
        assertEquals(1, storage.generatedCount)
        assertTrue(capturedJson.contains(""""appId":"pulsehub""""))
        assertTrue(capturedJson.contains(""""type":"feature""""))
        assertTrue(capturedJson.contains(""""senderId":"uuid-fixed-0001""""))
        assertTrue(capturedJson.contains(""""appVersion":"1.0.7""""))
        assertTrue(capturedJson.contains(""""deviceInfo":"TestPhone X, Android 14""""))
        assertTrue(capturedJson.contains(""""attachmentCount":0"""))
    }
}
