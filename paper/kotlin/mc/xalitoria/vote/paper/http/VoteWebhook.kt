package mc.xalitoria.vote.paper.http

import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.cio.*
import io.ktor.server.engine.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.utils.io.*
import kotlinx.coroutines.launch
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

    /** Starts the webhook on [host]:[port], refusing to start when no non-blank secret is configured. */
    fun start(port: Int, host: String = "0.0.0.0"): Boolean {
        if (expectedSecret().isBlank()) return false
        server = embeddedServer(CIO, port = port, host = host) {
            routing {
                post("/vote") {
                    val expected = expectedSecret()
                    if (expected.isBlank()) {
                        call.respond(HttpStatusCode.Unauthorized, "Webhook secret is not configured")
                        return@post
                    }

                    val contentLength = call.request.headers[HttpHeaders.ContentLength]?.trim()?.toLongOrNull()
                    if (contentLength != null && contentLength > MAX_BODY_BYTES) {
                        call.respond(HttpStatusCode.PayloadTooLarge, "Payload too large")
                        return@post
                    }

                    val authHeader = call.request.headers[HttpHeaders.Authorization]
                    val secretHeader = call.request.headers[SECRET_HEADER]
                    var authenticatedByHeader = false

                    if (authHeader != null) {
                        val bearer = bearerToken(authHeader)
                        if (bearer == null || !sameSecret(bearer, expected)) {
                            call.respond(HttpStatusCode.Unauthorized, "Bad secret")
                            return@post
                        }
                        authenticatedByHeader = true
                    }

                    if (secretHeader != null) {
                        if (!sameSecret(secretHeader, expected)) {
                            call.respond(HttpStatusCode.Unauthorized, "Bad secret")
                            return@post
                        }
                        authenticatedByHeader = true
                    }

                    val rawBytes = readBounded(call.receiveChannel(), MAX_BODY_BYTES)
                    if (rawBytes == null) {
                        call.respond(HttpStatusCode.PayloadTooLarge, "Payload too large")
                        return@post
                    }

                    val payload = runCatching { JSON.decodeFromString(Payload.serializer(), rawBytes.decodeToString()) }.getOrElse {
                        call.respond(HttpStatusCode.BadRequest, "Invalid payload")
                        return@post
                    }

                    if ((!authenticatedByHeader || payload.secret.isNotEmpty()) && !sameSecret(payload.secret, expected)) {
                        call.respond(HttpStatusCode.Unauthorized, "Bad secret")
                        return@post
                    }

                    val username = payload.username.trim()
                    val serviceName = payload.serviceName.trim()
                    val address = payload.address.trim()
                    if (username.isBlank() || serviceName.isBlank() || username.length > 32 || serviceName.length > 64 || address.length > 128) {
                        call.respond(HttpStatusCode.BadRequest, "Invalid username, serviceName, or address")
                        return@post
                    }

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

    private fun bearerToken(header: String): String? =
        if (header.startsWith("Bearer ", ignoreCase = true)) header.substring(7).trim() else null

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
        private val JSON = Json { ignoreUnknownKeys = true }
    }
}
