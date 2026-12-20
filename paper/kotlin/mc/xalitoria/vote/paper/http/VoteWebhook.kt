package mc.xalitoria.vote.paper.http

import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.cio.CIO
import io.ktor.server.cio.CIOApplicationEngine
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.applicationEnvironment
import io.ktor.server.engine.connector
import io.ktor.server.engine.embeddedServer
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.respond
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import mc.xalitoria.vote.paper.XaliVote
import mc.xalitoria.vote.paper.listener.VoteListener
import java.io.ByteArrayOutputStream
import java.security.MessageDigest

/** Embedded Ktor CIO HTTP server accepting authenticated `POST /vote` payloads when Votifier is not used. */
class VoteWebhook(
    private val expectedSecret: () -> String,
    private val onVote: (username: String, serviceName: String, address: String) -> Unit,
    private val bodyReadTimeoutMs: Long = DEFAULT_BODY_READ_TIMEOUT_MS,
    private val idleTimeoutSeconds: Int = DEFAULT_IDLE_TIMEOUT_SECONDS,
) {
    constructor(plugin: XaliVote, voteListener: VoteListener) : this(
        expectedSecret = { plugin.voteConfig.webhook.secret },
        onVote = { username, serviceName, address ->
            plugin.scope.launch { voteListener.processVote(username, serviceName, address) }
        },
    )

    /** JSON request body posted to `/vote`. */
    @Serializable
    data class Payload(
        val username: String,
        val serviceName: String,
        val address: String = "",
        val secret: String = "",
    )

    private var server: EmbeddedServer<CIOApplicationEngine, CIOApplicationEngine.Configuration>? = null

    private sealed interface BodyRead {
        class Ok(val bytes: ByteArray) : BodyRead
        data object TooLarge : BodyRead
        data object TimedOut : BodyRead
    }

    /** Starts the webhook on [host]:[port], refusing to start when no non-blank secret is configured. */
    fun start(port: Int, host: String = "0.0.0.0"): Boolean {
        if (expectedSecret().isBlank()) return false
        server = embeddedServer(
            CIO,
            applicationEnvironment(),
            {
                connectionIdleTimeoutSeconds = idleTimeoutSeconds
                connector {
                    this.host = host
                    this.port = port
                }
            },
        ) {
            routing {
                post("/vote") {
                    val expected = expectedSecret()
                    if (expected.isBlank()) return@post call.respond(HttpStatusCode.Unauthorized, "Webhook secret is not configured")

                    val contentLength = call.request.headers[HttpHeaders.ContentLength]?.trim()?.toLongOrNull()
                    if (contentLength != null && contentLength > MAX_BODY_BYTES)
                        return@post call.respond(HttpStatusCode.PayloadTooLarge, "Payload too large")

                    val authHeader = call.request.headers[HttpHeaders.Authorization]
                    val secretHeader = call.request.headers[SECRET_HEADER]
                    var authenticatedByHeader = false

                    if (authHeader != null) {
                        val bearer = if (authHeader.startsWith("Bearer ", ignoreCase = true)) authHeader.substring(7).trim() else null
                        if (bearer == null || !sameSecret(bearer, expected)) return@post call.respond(HttpStatusCode.Unauthorized, "Bad secret")
                        authenticatedByHeader = true
                    }

                    if (secretHeader != null) {
                        if (!sameSecret(secretHeader, expected)) return@post call.respond(HttpStatusCode.Unauthorized, "Bad secret")
                        authenticatedByHeader = true
                    }

                    val body = withTimeoutOrNull(bodyReadTimeoutMs) {
                        readBounded(call.receiveChannel(), MAX_BODY_BYTES)?.let(BodyRead::Ok) ?: BodyRead.TooLarge
                    } ?: BodyRead.TimedOut
                    val rawBytes = when (body) {
                        is BodyRead.Ok -> body.bytes
                        BodyRead.TooLarge -> return@post call.respond(HttpStatusCode.PayloadTooLarge, "Payload too large")
                        BodyRead.TimedOut -> return@post call.respond(HttpStatusCode.RequestTimeout, "Request body timed out")
                    }

                    val payload = runCatching { JSON.decodeFromString(Payload.serializer(), rawBytes.decodeToString()) }
                        .getOrElse { return@post call.respond(HttpStatusCode.BadRequest, "Invalid payload") }

                    if ((!authenticatedByHeader || payload.secret.isNotEmpty()) && !sameSecret(payload.secret, expected))
                        return@post call.respond(HttpStatusCode.Unauthorized, "Bad secret")

                    val username = payload.username.trim()
                    val serviceName = payload.serviceName.trim()
                    val address = payload.address.trim()
                    if (username.isBlank() || serviceName.isBlank() || username.length > 32 || serviceName.length > 64 || address.length > 128)
                        return@post call.respond(HttpStatusCode.BadRequest, "Invalid username, serviceName, or address")

                    onVote(username, serviceName, address)
                    call.respond(HttpStatusCode.OK, "Vote queued")
                }
            }
        }.start(wait = false)
        return true
    }

    private suspend fun readBounded(channel: ByteReadChannel, maxBytes: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        var total = 0
        while (!channel.isClosedForRead) {
            val read = channel.readAvailable(buf, 0, buf.size)
            if (read < 0) break
            if (read == 0) continue
            total += read
            if (total > maxBytes) return null
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    /** The port the server actually bound to, or null when not running. */
    suspend fun boundPort(): Int? = server?.engine?.resolvedConnectors()?.firstOrNull()?.port

    /** Compared in constant time, so the time a refusal takes does not tell how much of a guess was right. */
    private fun sameSecret(given: String, expected: String): Boolean =
        MessageDigest.isEqual(given.toByteArray(Charsets.UTF_8), expected.toByteArray(Charsets.UTF_8))

    fun stop() {
        server?.stop(1_000L, 5_000L)
        server = null
    }

    companion object {
        const val SECRET_HEADER = "X-Webhook-Secret"
        private const val MAX_BODY_BYTES = 16 * 1024
        private const val DEFAULT_BODY_READ_TIMEOUT_MS = 10_000L
        private const val DEFAULT_IDLE_TIMEOUT_SECONDS = 15
        private val JSON = Json { ignoreUnknownKeys = true }
    }
}
