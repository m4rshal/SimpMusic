package com.maxrave.simpmusic

import com.maxrave.simpmusic.viewModel.SharedViewModel
import com.maxrave.simpmusic.viewModel.UIEvent
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.serialization.json.*
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.net.InetSocketAddress
import java.security.MessageDigest
import java.util.concurrent.Executors

/** Opt-in local controller. Never exposes account credentials or enables CORS. */
internal class CompanionServer private constructor(private val server: HttpServer) : AutoCloseable {
    override fun close() {
        server.stop(0)
        (server.executor as java.util.concurrent.ExecutorService).shutdownNow()
    }

    companion object {
        fun start(model: SharedViewModel, token: String?, port: Int, registry: CompanionAuthorization? = null): CompanionServer? {
            if (registry == null && (token == null || token.length < 32)) return null
            if (port !in 1024..65535) return null
            return runCatching {
                val server = HttpServer.create(InetSocketAddress("127.0.0.1", port), 8)
                server.executor = Executors.newSingleThreadExecutor { task ->
                    Thread(task, "simpmusic-companion").apply { isDaemon = true }
                }
                val volumeMemory = VolumeMemory()
                server.createContext("/api/v1/") { exchange ->
                    try {
                        handle(exchange, model, token, port, volumeMemory, registry)
                    } catch (_: Exception) {
                        runCatching { respond(exchange, 500, buildJsonObject { put("error", "internal_error") }) }
                    } finally {
                        exchange.close()
                    }
                }
                server.start()
                CompanionServer(server)
            }.getOrElse {
                System.err.println("SimpMusic Companion API failed to start")
                null
            }
        }

        private class VolumeMemory(var lastAudible: Float = 1f)

        private fun handle(x: HttpExchange, model: SharedViewModel, token: String?, port: Int, volumeMemory: VolumeMemory, registry: CompanionAuthorization?) {
            fun error(status: Int, reason: String) = respond(x, status, buildJsonObject { put("error", reason) })
            if (x.requestHeaders.getFirst("Host") != "127.0.0.1:$port" || x.requestHeaders.containsKey("Origin")) {
                return error(403, "forbidden")
            }
            val path = x.requestURI.path.removePrefix("/api/v1/")
            if (path == "auth/request" && registry != null) {
                if (x.requestMethod != "POST") return error(405, "method_not_allowed")
                val bytes = x.requestBody.readNBytes(2049)
                if (bytes.size > 2048) return error(413, "body_too_large")
                val body = runCatching { Json.parseToJsonElement(bytes.decodeToString()).jsonObject }.getOrNull()
                    ?: return error(400, "invalid_request")
                val (status, result) = registry.request(body)
                return respond(x, status, result)
            }
            val authorization = x.requestHeaders.getFirst("Authorization").orEmpty()
            if (path == "auth/status" && registry != null) {
                if (x.requestMethod != "GET") return error(405, "method_not_allowed")
                val status = registry.requestStatus(authorization)
                if (status == "unknown") return error(401, "unauthorized")
                return respond(x, 200, buildJsonObject { put("status", status) })
            }
            val valid = registry?.valid(authorization) ?: (token != null && MessageDigest.isEqual(authorization.toByteArray(), "Bearer $token".toByteArray()))
            if (!valid) return error(401, "unauthorized")
            val state = model.controllerState.value
            if (state.volume > 0f) volumeMemory.lastAudible = state.volume
            val track = model.nowPlayingScreenData.value
            val timeline = model.timeline.value
            if (x.requestMethod == "GET") {
                val result = when (path) {
                    "health" -> buildJsonObject { put("status", "ok"); put("apiVersion", 1) }
                    "player" -> buildJsonObject {
                        put("title", track.nowPlayingTitle)
                        put("artist", track.artistName)
                        put("artworkUrl", track.thumbnailURL?.let { JsonPrimitive(it) } ?: JsonNull)
                        put("playing", state.isPlaying)
                        put("liked", state.isLiked)
                        put("shuffle", state.isShuffle)
                        put("repeat", state.repeatState.toString())
                        put("volume", state.volume)
                        put("muted", state.volume <= 0f)
                        put("positionMs", timeline.current)
                        put("durationMs", timeline.total)
                        put("nextAvailable", state.isNextAvailable)
                        put("previousAvailable", state.isPreviousAvailable)
                    }
                    else -> return error(404, "not_found")
                }
                return respond(x, 200, result)
            }
            if (x.requestMethod != "POST") return error(405, "method_not_allowed")
            if (track.nowPlayingTitle.isBlank()) return error(409, "no_track")
            val event = when (path) {
                "player/toggle" -> UIEvent.PlayPause
                "player/next" -> UIEvent.Next
                "player/previous" -> UIEvent.Previous
                "player/shuffle" -> UIEvent.Shuffle
                "player/repeat" -> UIEvent.Repeat
                "track/like/toggle" -> UIEvent.ToggleLike
                "player/mute/toggle" -> UIEvent.UpdateVolume(if (state.volume > 0f) 0f else volumeMemory.lastAudible)
                "player/volume/up" -> UIEvent.UpdateVolume((state.volume + 0.05f).coerceIn(0f, 1f))
                "player/volume/down" -> UIEvent.UpdateVolume((state.volume - 0.05f).coerceIn(0f, 1f))
                "player/seek", "player/volume", "player/volume/adjust" -> {
                    val bytes = x.requestBody.readNBytes(1025)
                    if (bytes.size > 1024) return error(413, "body_too_large")
                    val value = runCatching {
                        Json.parseToJsonElement(bytes.decodeToString()).jsonObject["value"]?.jsonPrimitive?.floatOrNull
                    }.getOrNull()?.takeIf { it.isFinite() } ?: return error(400, "invalid_value")
                    if (path == "player/seek") {
                        if (value !in 0f..100f || timeline.total <= 0L) return error(400, "invalid_seek")
                        UIEvent.UpdateProgress(value)
                    } else if (path == "player/volume/adjust") {
                        if (value !in -100f..100f || value % 1f != 0f) return error(400, "invalid_step")
                        UIEvent.UpdateVolume((state.volume + value / 100f).coerceIn(0f, 1f))
                    } else {
                        if (value !in 0f..1f) return error(400, "invalid_volume")
                        UIEvent.UpdateVolume(value)
                    }
                }
                else -> return error(404, "not_found")
            }
            // Serialize volume changes until the existing UI event has finished dispatching.
            if (event is UIEvent.UpdateVolume) {
                val job = model.onUIEvent(event)
                runBlocking { withTimeout(5000L) { job.join() } }
            } else {
                model.onUIEvent(event)
            }
            respond(x, 202, buildJsonObject { put("status", "accepted") })
        }

        private fun respond(x: HttpExchange, status: Int, body: JsonObject) {
            val bytes = body.toString().toByteArray(Charsets.UTF_8)
            x.responseHeaders.set("Content-Type", "application/json; charset=utf-8")
            x.responseHeaders.set("Cache-Control", "no-store")
            x.sendResponseHeaders(status, bytes.size.toLong())
            x.responseBody.use { it.write(bytes) }
        }
    }
}
