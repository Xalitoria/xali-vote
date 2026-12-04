import com.xalitoria.vote.config.VoteConfig
import kotlinx.coroutines.runBlocking
import mc.xalitoria.vote.paper.http.VoteWebhook
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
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
            val missing = post(port, """{"username":"Steve","serviceName":"example.com"}""")
            assertEquals(401, missing.statusCode())

            // Wrong secret in JSON body -> 401
            val wrong = post(port, """{"username":"Steve","serviceName":"example.com","secret":"wrong"}""")
            assertEquals(401, wrong.statusCode())

            // Valid secret in JSON body -> 200
            val bodyAuth = post(port, """{"username":"Steve","serviceName":"example.com","address":"203.0.113.5","secret":"s3cr3t-token"}""")
            assertEquals(200, bodyAuth.statusCode())

            // Valid Bearer token header -> 200
            val bearerAuth = post(
                port,
                """{"username":"Alex","serviceName":"top.example"}""",
                "Authorization" to "Bearer s3cr3t-token",
            )
            assertEquals(200, bearerAuth.statusCode())

            // Valid X-Webhook-Secret header -> 200
            val headerAuth = post(
                port,
                """{"username":"Carol","serviceName":"list.example"}""",
                VoteWebhook.SECRET_HEADER to "s3cr3t-token",
            )
            assertEquals(200, headerAuth.statusCode())

            // Wrong Authorization header even with valid body secret -> 401
            val badBearer = post(
                port,
                """{"username":"Eve","serviceName":"example.com","secret":"s3cr3t-token"}""",
                "Authorization" to "Bearer nope",
            )
            assertEquals(401, badBearer.statusCode())

            // Non-Bearer Authorization scheme -> 401
            val basicAuth = post(
                port,
                """{"username":"Eve","serviceName":"example.com","secret":"s3cr3t-token"}""",
                "Authorization" to "Basic dXNlcjpwYXNz",
            )
            assertEquals(401, basicAuth.statusCode())

            // Valid header + conflicting body secret -> 401
            val conflict = post(
                port,
                """{"username":"Eve","serviceName":"example.com","secret":"wrong"}""",
                "Authorization" to "Bearer s3cr3t-token",
            )
            assertEquals(401, conflict.statusCode())

            // Blank username / serviceName with valid secret -> 400
            val blankUser = post(port, """{"username":"   ","serviceName":"example.com","secret":"s3cr3t-token"}""")
            assertEquals(400, blankUser.statusCode())
            val blankService = post(port, """{"username":"Steve","serviceName":"","secret":"s3cr3t-token"}""")
            assertEquals(400, blankService.statusCode())

            // Malformed JSON with valid header -> 400
            val badJson = post(port, """{not json""", "Authorization" to "Bearer s3cr3t-token")
            assertEquals(400, badJson.statusCode())

            // Fail-closed if configured secret becomes blank at runtime -> 401
            configuredSecret = ""
            val emptied = post(port, """{"username":"Eve","serviceName":"example.com"}""")
            assertEquals(401, emptied.statusCode())
            val emptiedWithOld = post(port, """{"username":"Eve","serviceName":"example.com","secret":"s3cr3t-token"}""")
            assertEquals(401, emptiedWithOld.statusCode())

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
}
