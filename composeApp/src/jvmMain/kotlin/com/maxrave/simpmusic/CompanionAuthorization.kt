package com.maxrave.simpmusic

import com.maxrave.simpmusic.ui.component.CompanionIdentity
import com.maxrave.simpmusic.ui.component.CompanionAuthorizationState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.*
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/** Local enrollment requires explicit approval; only hashes are persisted on the server. */
internal class CompanionAuthorization(private val file: Path) {
    private data class Entry(val identity: CompanionIdentity, val hash: String)
    private data class Pending(val entry: Entry, val deadline: Long)
    private val random = SecureRandom()
    private val entries = runCatching {
        Json.parseToJsonElement(Files.readString(file)).jsonArray.map { item ->
            val o = item.jsonObject
            Entry(CompanionIdentity(o.getValue("id").jsonPrimitive.content, o.getValue("name").jsonPrimitive.content,
                o.getValue("version").jsonPrimitive.content), o.getValue("hash").jsonPrimitive.content)
        }.toMutableList()
    }.getOrElse { mutableListOf() }
    private val clockOrigin = System.nanoTime()
    private var lastRequest = -10_000L
    private var deadline = 0L
    private var pending: Pending? = null
    private data class Access(val monotonicMs: Long, val wall: java.time.Instant)
    private val accesses = mutableMapOf<String, Access>()
    private val accessFormat = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(java.time.ZoneId.systemDefault())
    private data class Outcome(val status: String, val expires: Long)
    private val outcomes = mutableMapOf<String, Outcome>()
    private fun finish(status: String) {
        pending?.let { outcomes[it.entry.hash] = Outcome(status, now() + 120_000) }
        pending = null
    }
    private val _state = MutableStateFlow(CompanionAuthorizationState())
    val state = _state.asStateFlow()
    init { publish() }
    private fun now() = (System.nanoTime() - clockOrigin) / 1_000_000
    private fun hash(token: String) = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(token.toByteArray(Charsets.UTF_8)))
    private fun publish() {
        val time = now()
        fun seconds(until: Long) = ((until - time).coerceAtLeast(0) + 999L).div(1000L).toInt()
        _state.value = CompanionAuthorizationState(
            accepting = deadline > time,
            authorized = entries.map { entry ->
                val access = accesses[entry.hash]
                entry.identity.copy(online = access != null && time - access.monotonicMs < 5000,
                    lastAccess = access?.let { accessFormat.format(it.wall) })
            },
            pending = pending?.entry?.identity,
            remainingSeconds = seconds(deadline),
            pendingSeconds = pending?.let { seconds(minOf(it.deadline, deadline)) } ?: 0,
        )
    }
    private fun save(next: List<Entry>) {
        Files.createDirectories(file.parent)
        val temp = Files.createTempFile(file.parent, "authorized-", ".tmp")
        try {
            Files.writeString(temp, buildJsonArray {
                next.forEach { entry -> add(buildJsonObject {
                    put("id", entry.identity.id); put("name", entry.identity.name); put("version", entry.identity.version); put("hash", entry.hash)
                }) }
            }.toString())
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } finally { Files.deleteIfExists(temp) }
    }
    @Synchronized fun expire() {
        outcomes.entries.removeAll { it.value.expires <= now() }
        if (deadline <= now()) { deadline = 0; finish("expired") }
        if (pending?.let { it.deadline <= now() } == true) finish("expired")
        publish()
    }
    @Synchronized fun open(value: Boolean) {
        finish("cancelled")
        deadline = if (value) now() + 300_000 else 0
        publish()
    }
    @Synchronized fun request(body: JsonObject): Pair<Int, JsonObject> {
        expire()
        fun error(code: Int, reason: String) = code to buildJsonObject { put("error", reason) }
        if (deadline == 0L) return error(403, "authorization_disabled")
        if (pending != null) return error(409, "authorization_pending")
        if (now() - lastRequest < 2000) return error(429, "authorization_rate_limited")
        lastRequest = now()
        fun field(key: String, max: Int): String? = (body[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
            ?.takeIf { it.isNotBlank() && it.length <= max && it.none { ch -> ch.isISOControl() } }
        val id = field("appId", 128)?.takeIf { it.matches(Regex("[a-zA-Z0-9._-]+")) } ?: return error(400, "invalid_id")
        val name = field("appName", 80) ?: return error(400, "invalid_name")
        val version = field("appVersion", 32) ?: return error(400, "invalid_version")
        val token = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also { random.nextBytes(it) })
        val code = (100000 + random.nextInt(900000)).toString()
        pending = Pending(Entry(CompanionIdentity(id, name, version, code), hash(token)), now() + 60_000)
        publish()
        return 202 to buildJsonObject { put("token", token); put("code", code) }
    }
    @Synchronized fun decide(code: String, allow: Boolean) {
        expire()
        val candidate = pending?.entry ?: return
        if (candidate.identity.code != code) return
        if (allow) {
            val next = entries.filterNot { it.identity.id == candidate.identity.id } + candidate.copy(identity = candidate.identity.copy(code = ""))
            save(next)
            entries.clear(); entries.addAll(next)
            accesses.keys.retainAll(entries.map { it.hash }.toSet())
            deadline = 0
        }
        finish(if (allow) "approved" else "denied")
        publish()
    }
    @Synchronized fun revoke(id: String) {
        val next = entries.filterNot { it.identity.id == id }
        save(next)
        entries.clear(); entries.addAll(next)
        if (pending?.entry?.identity?.id == id) finish("cancelled")
        publish()
    }
    @Synchronized fun requestStatus(header: String): String {
        expire()
        if (!header.startsWith("Bearer ")) return "unknown"
        val token = header.removePrefix("Bearer ")
        if (token.length != 43) return "unknown"
        if (valid(header, recordAccess = false)) return "approved"
        val digest = hash(token)
        if (pending?.entry?.hash == digest) return "pending"
        return outcomes[digest]?.status?.takeUnless { it == "approved" } ?: "unknown"
    }
    @Synchronized fun valid(header: String, recordAccess: Boolean = true): Boolean {
        if (!header.startsWith("Bearer ")) return false
        val token = header.removePrefix("Bearer ")
        if (token.length !in 32..128) return false
        val digest = hash(token).toByteArray()
        val entry = entries.firstOrNull { MessageDigest.isEqual(it.hash.toByteArray(), digest) } ?: return false
        if (recordAccess) {
            val time = now()
            val previous = accesses[entry.hash]
            if (previous == null || time - previous.monotonicMs >= 1000) {
                accesses[entry.hash] = Access(time, java.time.Instant.now())
            }
        }
        return true
    }
}
