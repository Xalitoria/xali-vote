import com.xalitoria.vote.config.VoteConfig
import kotlinx.coroutines.runBlocking
import mc.xalitoria.vote.paper.http.VoteWebhook
import java.net.Socket
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class VoteWebhookTest {
    private val client = HttpClient.newHttpClient()

    private fun post(port: Int, body: String, vararg headers: Pair<String, String>): HttpResponse<String> {
        val builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:$port/vote"))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body))
        for ([name, value] in headers) builder.header(name, value)
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString())
    }

    @Test
    fun `refuses to start when secret is empty or blank`() {
        val empty = VoteWebhook(expectedSecret = { "" }, onVote = { _, _, _ -> })
        assertFalse(empty.start(port = 0, host = "127.0.0.1"))
        empty.stop()

        val blank = VoteWebhook(expectedSecret = { "   \t\n " }, onVote = { _, _, _ -> })
        assertFalse(blank.start(port = 0, host = "127.0.0.1"))
        blank.stop()
    }

    @Test
    fun `authenticates requests using body secret or headers and rejects unauthenticated requests`() = runBlocking<Unit> {
        var configuredSecret = "s3cr3t-token"
        val votes = CopyOnWriteArrayList<Triple<String, String, String>>()
        val webhook = VoteWebhook(
            expectedSecret = { configuredSecret },
            onVote = { user, service, addr -> votes.add(Triple(user, service, addr)) },
        )
        assertTrue(webhook.start(port = 0, host = "127.0.0.1"))
        try {
            val port = assertNotNull(webhook.boundPort())

            // Missing secret in JSON body -> 401
            assertEquals(401, post(port, """{"username":"Steve","serviceName":"example.com"}""").statusCode())

            // Wrong secret in JSON body -> 401
            assertEquals(401, post(port, """{"username":"Steve","serviceName":"example.com","secret":"wrong"}""").statusCode())

            // Valid secret in JSON body -> 200
            assertEquals(200, post(port, """{"username":"Steve","serviceName":"example.com","address":"203.0.113.5","secret":"s3cr3t-token"}""").statusCode())

            // Valid Bearer token header -> 200
            assertEquals(200, post(port, """{"username":"Alex","serviceName":"top.example"}""", "Authorization" to "Bearer s3cr3t-token").statusCode())

            // Valid X-Webhook-Secret header -> 200
            assertEquals(200, post(port, """{"username":"Carol","serviceName":"list.example"}""", VoteWebhook.SECRET_HEADER to "s3cr3t-token").statusCode())

            // Wrong Authorization header even with valid body secret -> 401
            assertEquals(
                401,
                post(port, """{"username":"Eve","serviceName":"example.com","secret":"s3cr3t-token"}""", "Authorization" to "Bearer nope").statusCode(),
            )

            // Non-Bearer Authorization scheme -> 401
            assertEquals(
                401,
                post(port, """{"username":"Eve","serviceName":"example.com","secret":"s3cr3t-token"}""", "Authorization" to "Basic dXNlcjpwYXNz").statusCode(),
            )

            // Valid header + conflicting body secret -> 401
            assertEquals(
                401,
                post(port, """{"username":"Eve","serviceName":"example.com","secret":"wrong"}""", "Authorization" to "Bearer s3cr3t-token").statusCode(),
            )

            // Blank username / serviceName with valid secret -> 400
            assertEquals(400, post(port, """{"username":"   ","serviceName":"example.com","secret":"s3cr3t-token"}""").statusCode())
            assertEquals(400, post(port, """{"username":"Steve","serviceName":"","secret":"s3cr3t-token"}""").statusCode())

            // Malformed JSON with valid header -> 400
            assertEquals(400, post(port, """{not json""", "Authorization" to "Bearer s3cr3t-token").statusCode())

            // Fail-closed if configured secret becomes blank at runtime -> 401
            configuredSecret = ""
            assertEquals(401, post(port, """{"username":"Eve","serviceName":"example.com"}""").statusCode())
            assertEquals(401, post(port, """{"username":"Eve","serviceName":"example.com","secret":"s3cr3t-token"}""").statusCode())

            assertEquals(
                [
                    Triple("Steve", "example.com", "203.0.113.5"),
                    Triple("Alex", "top.example", ""),
                    Triple("Carol", "list.example", ""),
                ],
                votes.toList(),
            )
        } finally {
            webhook.stop()
        }
    }

    @Test
    fun `webhook config toString redacts secret`() {
        val cfg = VoteConfig.Webhook(enabled = true, port = 8192, secret = "top-secret-value")
        assertFalse("top-secret-value" in cfg.toString())
        assertTrue("<redacted>" in cfg.toString())
        assertTrue("<empty>" in VoteConfig.Webhook().toString())
    }

    @Test
    fun `blank webhook host fails config validation`() {
        assertFailsWith<IllegalArgumentException> {
            VoteConfig(webhook = VoteConfig.Webhook(host = "   ")).validate()
        }
    }

    @Test
    fun `slow request body times out with HTTP 408`() = runBlocking<Unit> {
        val webhook = VoteWebhook(
            expectedSecret = { "s3cr3t-token" },
            onVote = { _, _, _ -> },
            bodyReadTimeoutMs = 400L,
            idleTimeoutSeconds = 2,
        )
        assertTrue(webhook.start(port = 0, host = "127.0.0.1"))
        try {
            val port = assertNotNull(webhook.boundPort())
            Socket("127.0.0.1", port).use { socket ->
                socket.soTimeout = 5_000
                val out = socket.getOutputStream()
                out.write(
                    (
                        "POST /vote HTTP/1.1\r\n" +
                            "Host: 127.0.0.1:$port\r\n" +
                            "Authorization: Bearer s3cr3t-token\r\n" +
                            "Content-Type: application/json\r\n" +
                            "Content-Length: 100\r\n" +
                            "\r\n" +
                            "{\"username\":\"Steve\""
                        ).toByteArray(Charsets.US_ASCII)
                )
                out.flush()
                val statusLine = socket.getInputStream().bufferedReader().readLine()
                assertNotNull(statusLine)
                assertTrue("408" in statusLine, "Expected HTTP 408 response, got: $statusLine")
            }
        } finally {
            webhook.stop()
        }
    }
}
