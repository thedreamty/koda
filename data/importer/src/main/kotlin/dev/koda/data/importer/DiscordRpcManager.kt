package dev.koda.data.importer

import android.util.Log
import dev.koda.core.model.DiscordRpcStatus
import dev.koda.core.model.PlaybackState
import dev.koda.core.model.Track
import dev.koda.data.library.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.Base64
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.math.abs

const val DISCORD_APP_ID = "1587603128113434718"
const val DISCORD_SMALL_ASSET_NAME = "koda-logo-transparent"
const val DISCORD_SMALL_ASSET_ID = "1587603361434312734"
const val KODA_GITHUB_URL = "https://github.com/thedreamty/koda"
const val KODA_GITHUB_DISPLAY = "github.com/thedreamty/koda"
const val DEFAULT_DISCORD_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

private const val DISCORD_ORIGIN = "https://discord.com"
private const val DISCORD_REFERER = "https://discord.com/channels/@me"
private const val DISCORD_GATEWAY_URL = "wss://gateway.discord.gg/?encoding=json&v=9"
private const val DISCORD_API_BASE = "https://discord.com/api/v9"
private const val JSON_MEDIA_TYPE = "application/json; charset=utf-8"

fun sanitizeDiscordWebUserAgent(rawUa: String): String {
    val cleaned = rawUa
        .replace("; wv", "")
        .replace(Regex("""Version/\d+\.\d+\s*"""), "")
        .trim()
    return cleaned.ifBlank { DEFAULT_DISCORD_USER_AGENT }
}

object DiscordRpcPayloadBuilder {
    private val json = Json { ignoreUnknownKeys = true }

    fun normalizeToken(raw: String): String {
        var value = raw.trim()
        while (value.length >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
            value = value.substring(1, value.length - 1).replace("\\\"", "\"").trim()
        }
        return if (value.equals("null", ignoreCase = true) || value.equals("undefined", ignoreCase = true)) {
            ""
        } else {
            value
        }
    }

    private fun sanitizeField(value: String, fallback: String): String {
        val clean = value.trim().ifBlank { fallback }.take(128)
        return if (clean.length == 1) "$clean\u200B" else clean
    }

    fun decodeSuperProperties(base64: String): JsonObject? {
        val clean = base64.trim()
        if (clean.isEmpty()) return null
        return try {
            val decoded = String(Base64.getDecoder().decode(clean), Charsets.UTF_8)
            json.parseToJsonElement(decoded).jsonObject
        } catch (_: Exception) {
            null
        }
    }

    fun buildIdentifyJson(
        token: String,
        superPropertiesBase64: String = "",
        userAgent: String = DEFAULT_DISCORD_USER_AGENT
    ): String {
        val props = decodeSuperProperties(superPropertiesBase64) ?: buildJsonObject {
            put("os", "Android")
            put("browser", "Chrome")
            put("device", "")
            put("browser_user_agent", sanitizeDiscordWebUserAgent(userAgent))
            put("release_channel", "stable")
        }
        return buildJsonObject {
            put("op", 2)
            put("d", buildJsonObject {
                put("token", token)
                put("capabilities", 1767421)
                put("properties", props)
                put("presence", buildJsonObject {
                    put("status", "online")
                    put("since", 0)
                    put("activities", buildJsonArray { })
                    put("afk", false)
                })
                put("compress", false)
                put("client_state", buildJsonObject {
                    put("guild_versions", buildJsonObject { })
                })
            })
        }.toString()
    }

    fun buildHeartbeatJson(sequence: Long?): String {
        return buildJsonObject {
            put("op", 1)
            if (sequence != null) {
                put("d", sequence)
            } else {
                put("d", JsonNull)
            }
        }.toString()
    }

    fun buildClearPresenceJson(): String {
        return buildJsonObject {
            put("op", 3)
            put("d", buildJsonObject {
                put("since", 0)
                put("activities", buildJsonArray { })
                put("status", "online")
                put("afk", false)
            })
        }.toString()
    }

    fun buildTrackPresenceJson(
        track: Track,
        positionMs: Long,
        durationMs: Long,
        appVersion: String,
        largeImageAsset: String?,
        smallImageAsset: String = DISCORD_SMALL_ASSET_ID,
        nowMs: Long = System.currentTimeMillis()
    ): String {
        val safeLarge = largeImageAsset?.takeIf { it.isNotBlank() } ?: smallImageAsset
        val versionLabel = appVersion.trim().ifBlank { "1.1.0" }
        val albumOrApp = track.album.ifBlank { "Koda v$versionLabel" }
        val buttonLabel = "GitHub · Koda v$versionLabel".take(32)
        val safePos = positionMs.coerceAtLeast(0L)

        val activity = buildJsonObject {
            put("name", "Koda")
            put("type", 2)
            put("application_id", DISCORD_APP_ID)
            put("created_at", nowMs)
            put("details", sanitizeField(track.title, "Unknown track"))
            put("state", sanitizeField(track.artist, "Unknown artist"))
            if (durationMs > 0L) {
                val startMs = (nowMs - safePos).coerceAtLeast(0L)
                put("timestamps", buildJsonObject {
                    put("start", startMs)
                    put("end", startMs + durationMs)
                })
            }
            put("assets", buildJsonObject {
                put("large_image", safeLarge)
                put("large_text", sanitizeField(albumOrApp, "Koda v$versionLabel"))
                put("small_image", smallImageAsset)
                put("small_text", sanitizeField("Koda v$versionLabel · $KODA_GITHUB_DISPLAY", "Koda"))
            })
            put("buttons", buildJsonArray {
                add(buttonLabel)
            })
            put("metadata", buildJsonObject {
                put("button_urls", buildJsonArray {
                    add(KODA_GITHUB_URL)
                })
            })
        }

        val sinceMs = if (durationMs > 0L) (nowMs - safePos).coerceAtLeast(0L) else nowMs
        return buildJsonObject {
            put("op", 3)
            put("d", buildJsonObject {
                put("since", sinceMs)
                put("activities", buildJsonArray { add(activity) })
                put("status", "online")
                put("afk", true)
            })
        }.toString()
    }

    fun parseExternalAssetPath(rawJson: String): String? {
        return try {
            val arr = json.parseToJsonElement(rawJson) as? JsonArray ?: return null
            val first = arr.firstOrNull() as? JsonObject ?: return null
            val path = first["external_asset_path"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            when {
                path.isEmpty() -> null
                path.startsWith("mp:") -> path
                else -> "mp:$path"
            }
        } catch (_: Exception) {
            null
        }
    }

    fun parseUserDisplayName(rawJson: String): String? {
        return try {
            val obj = json.parseToJsonElement(rawJson).jsonObject
            obj["global_name"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
                ?: obj["username"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }

    fun parseAssetIdByName(rawJson: String, assetName: String): String? {
        return try {
            val arr = json.parseToJsonElement(rawJson) as? JsonArray ?: return null
            arr.firstNotNullOfOrNull { el ->
                val obj = el as? JsonObject ?: return@firstNotNullOfOrNull null
                val name = obj["name"]?.jsonPrimitive?.contentOrNull
                val id = obj["id"]?.jsonPrimitive?.contentOrNull?.trim()
                if (name.equals(assetName, ignoreCase = true) && !id.isNullOrEmpty()) id else null
            }
        } catch (_: Exception) {
            null
        }
    }
}

@Singleton
class DiscordRpcManager @Inject constructor(
    httpClient: OkHttpClient,
    private val coverArtResolver: CoverArtResolver,
    private val settingsRepository: SettingsRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Gateway WebSockets require an unlimited read timeout so quiet periods do not drop the socket.
    private val wsClient: OkHttpClient = httpClient.newBuilder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .connectTimeout(15, TimeUnit.SECONDS)
        .build()

    private val restClient: OkHttpClient = httpClient.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }
    private val started = AtomicBoolean(false)
    private val isReady = AtomicBoolean(false)
    private val lastSeq = AtomicReference<Long?>(null)

    private val _status = MutableStateFlow<DiscordRpcStatus>(DiscordRpcStatus.Disabled)
    val status: StateFlow<DiscordRpcStatus> = _status.asStateFlow()

    @Volatile private var latestPlayback: StateFlow<PlaybackState>? = null
    @Volatile private var appVersion: String = "1.1.0"
    @Volatile private var activeToken: String = ""
    @Volatile private var activeUsername: String = ""
    @Volatile private var activeSuperProperties: String = ""
    @Volatile private var activeUserAgent: String = DEFAULT_DISCORD_USER_AGENT
    @Volatile private var activeCookies: String = ""
    @Volatile private var rpcEnabled: Boolean = false
    @Volatile private var webSocket: WebSocket? = null
    @Volatile private var smallAssetId: String = DISCORD_SMALL_ASSET_ID

    private var heartbeatJob: Job? = null
    private var reconnectJob: Job? = null
    private var presenceJob: Job? = null
    private var reconnectAttempt: Int = 0

    @Volatile private var targetSignature: TrackSignature? = null
    @Volatile private var targetIsPlaying: Boolean = false
    @Volatile private var targetPosMs: Long = 0L
    @Volatile private var targetWallMs: Long = 0L
    @Volatile private var hasActivePresence: Boolean = false

    private val externalAssetCache = object : LinkedHashMap<String, String>(80, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean = size > 80
    }
    private val trackCoverUrlCache = object : LinkedHashMap<String, String>(80, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean = size > 80
    }

    private data class TrackSignature(
        val uri: String,
        val title: String,
        val artist: String,
        val album: String,
        val artworkUri: String?,
        val durationMs: Long
    )

    private data class DiscordSessionConfig(
        val enabled: Boolean,
        val token: String,
        val username: String,
        val superProperties: String,
        val userAgent: String,
        val cookies: String
    )

    suspend fun verifyToken(
        rawToken: String,
        superPropertiesBase64: String = "",
        userAgent: String = DEFAULT_DISCORD_USER_AGENT
    ): Result<String> = withContext(Dispatchers.IO) {
        val token = DiscordRpcPayloadBuilder.normalizeToken(rawToken)
        if (token.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Empty token"))
        }
        val effectiveUa = sanitizeDiscordWebUserAgent(userAgent)
        try {
            withTimeout(12_000L) {
                suspendCancellableCoroutine { cont ->
                    val completed = AtomicBoolean(false)
                    val req = Request.Builder()
                        .url(DISCORD_GATEWAY_URL)
                        .header("Origin", DISCORD_ORIGIN)
                        .header("User-Agent", effectiveUa)
                        .header("Accept-Language", Locale.getDefault().toLanguageTag())
                        .build()
                    val ws = wsClient.newWebSocket(req, object : WebSocketListener() {
                        private fun finish(result: Result<String>, socket: WebSocket) {
                            if (completed.compareAndSet(false, true)) {
                                runCatching { socket.close(1000, "Verified") }
                                if (cont.isActive) cont.resume(result)
                            }
                        }

                        override fun onMessage(webSocket: WebSocket, text: String) {
                            val obj = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return
                            val op = obj["op"]?.jsonPrimitive?.intOrNull ?: return
                            val eventName = obj["t"]?.jsonPrimitive?.contentOrNull
                            when {
                                op == 10 -> {
                                    webSocket.send(
                                        DiscordRpcPayloadBuilder.buildIdentifyJson(
                                            token = token,
                                            superPropertiesBase64 = superPropertiesBase64,
                                            userAgent = effectiveUa
                                        )
                                    )
                                }
                                op == 0 && eventName == "READY" -> {
                                    val userObj = (obj["d"] as? JsonObject)?.get("user")?.toString()
                                    val username = userObj?.let(DiscordRpcPayloadBuilder::parseUserDisplayName) ?: "Discord"
                                    finish(Result.success(username), webSocket)
                                }
                            }
                        }

                        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                            finish(Result.failure(IllegalArgumentException("Gateway $code: $reason")), webSocket)
                        }

                        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                            finish(Result.failure(IllegalArgumentException("Gateway $code: $reason")), webSocket)
                        }

                        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                            finish(Result.failure(t), webSocket)
                        }
                    })
                    cont.invokeOnCancellation {
                        runCatching { ws.close(1000, "Cancelled") }
                    }
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun startObserving(playbackState: StateFlow<PlaybackState>, appVersion: String) {
        if (!started.compareAndSet(false, true)) return
        this.latestPlayback = playbackState
        this.appVersion = appVersion

        scope.launch {
            combine(
                settingsRepository.settings.map { it.discordRpcEnabled }.distinctUntilChanged(),
                settingsRepository.serviceAuth.map { auth ->
                    listOf(
                        auth.discordToken,
                        auth.discordUsername,
                        auth.discordSuperProperties,
                        auth.discordUserAgent,
                        auth.discordCookies
                    )
                }.distinctUntilChanged()
            ) { enabled, fields ->
                DiscordSessionConfig(
                    enabled = enabled,
                    token = DiscordRpcPayloadBuilder.normalizeToken(fields[0]),
                    username = fields[1],
                    superProperties = fields[2],
                    userAgent = sanitizeDiscordWebUserAgent(fields[3]),
                    cookies = fields[4]
                )
            }.collect { cfg ->
                rpcEnabled = cfg.enabled
                activeUsername = cfg.username
                activeSuperProperties = cfg.superProperties
                activeUserAgent = cfg.userAgent
                activeCookies = cfg.cookies
                if (!cfg.enabled) {
                    activeToken = ""
                    disconnect(clearPresence = true)
                    _status.update { DiscordRpcStatus.Disabled }
                } else if (cfg.token.isBlank()) {
                    activeToken = ""
                    disconnect(clearPresence = false)
                    _status.update { DiscordRpcStatus.NotLoggedIn }
                } else {
                    val tokenChanged = activeToken != cfg.token
                    activeToken = cfg.token
                    if (tokenChanged || webSocket == null) {
                        reconnectAttempt = 0
                        connect(cfg.token, cfg.superProperties, cfg.userAgent)
                    }
                }
            }
        }

        scope.launch {
            playbackState.collect { state ->
                if (!rpcEnabled || activeToken.isBlank() || !isReady.get()) return@collect
                if (shouldSyncPresence(state)) {
                    schedulePresenceSync(state, force = false)
                }
            }
        }
    }

    private fun signatureOf(state: PlaybackState): TrackSignature? {
        return state.currentTrack?.let {
            TrackSignature(
                uri = it.uri,
                title = it.title,
                artist = it.artist,
                album = it.album,
                artworkUri = it.artworkUri,
                durationMs = state.durationMs.takeIf { d -> d > 0L } ?: it.durationMs
            )
        }
    }

    private fun resetTargetPresence() {
        targetSignature = null
        targetIsPlaying = false
        targetPosMs = 0L
        targetWallMs = 0L
        hasActivePresence = false
    }

    private fun shouldSyncPresence(state: PlaybackState): Boolean {
        val sig = signatureOf(state)
        if (sig != targetSignature || state.isPlaying != targetIsPlaying) return true
        if (state.isPlaying && targetWallMs > 0L) {
            val predicted = targetPosMs + (System.currentTimeMillis() - targetWallMs).coerceAtLeast(0L)
            if (abs(state.positionMs - predicted) > 3_000L) return true
        }
        return false
    }

    private fun connect(token: String, superProperties: String, userAgent: String) {
        reconnectJob?.cancel()
        reconnectJob = null
        closeSocketOnly(clearPresence = false)
        lastSeq.set(null)
        isReady.set(false)
        _status.update { DiscordRpcStatus.Connecting }
        val effectiveUa = sanitizeDiscordWebUserAgent(userAgent)
        val decodedProps = DiscordRpcPayloadBuilder.decodeSuperProperties(superProperties)
        Log.i(
            "KodaDiscord",
            "Gateway connecting os=${decodedProps?.get("os")} browser=${decodedProps?.get("browser")} build=${decodedProps?.get("client_build_number")} hasXsp=${superProperties.isNotBlank()}"
        )

        val req = Request.Builder()
            .url(DISCORD_GATEWAY_URL)
            .header("Origin", DISCORD_ORIGIN)
            .header("User-Agent", effectiveUa)
            .header("Accept-Language", Locale.getDefault().toLanguageTag())
            .build()

        val ws = wsClient.newWebSocket(req, object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                if (this@DiscordRpcManager.webSocket !== webSocket) return
                handleGatewayMessage(webSocket, token, superProperties, effectiveUa, text)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                if (this@DiscordRpcManager.webSocket !== webSocket) return
                Log.w("KodaDiscord", "Gateway closing: code=$code reason=$reason")
                runCatching { webSocket.close(code, reason) }
                handleDisconnect(token, code, reason.ifBlank { null })
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (this@DiscordRpcManager.webSocket !== webSocket) return
                handleDisconnect(token, code, reason.ifBlank { null })
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (this@DiscordRpcManager.webSocket !== webSocket) return
                handleDisconnect(token, response?.code ?: -1, t.message)
            }
        })
        webSocket = ws
    }

    private fun handleGatewayMessage(
        ws: WebSocket,
        token: String,
        superProperties: String,
        userAgent: String,
        raw: String
    ) {
        val obj = try {
            json.parseToJsonElement(raw).jsonObject
        } catch (_: Exception) {
            return
        }
        obj["s"]?.jsonPrimitive?.longOrNull?.let { lastSeq.set(it) }
        val op = obj["op"]?.jsonPrimitive?.intOrNull ?: return
        val eventName = obj["t"]?.jsonPrimitive?.contentOrNull
        if (op != 0 || eventName == "READY" || eventName == "RESUMED") {
            Log.i("KodaDiscord", "Gateway recv op=$op t=$eventName")
        }

        when (op) {
            10 -> {
                val intervalMs = (obj["d"] as? JsonObject)
                    ?.get("heartbeat_interval")?.jsonPrimitive?.longOrNull
                    ?.coerceAtLeast(10_000L) ?: 41_250L
                ws.send(DiscordRpcPayloadBuilder.buildIdentifyJson(token, superProperties, userAgent))
                startHeartbeat(ws, intervalMs)
            }
            1 -> ws.send(DiscordRpcPayloadBuilder.buildHeartbeatJson(lastSeq.get()))
            7, 9 -> {
                ws.close(4000, "Reconnect requested")
                handleDisconnect(token, 4000, null)
            }
            0 -> if (eventName == "READY") {
                isReady.set(true)
                reconnectAttempt = 0
                hasActivePresence = false
                val userObj = (obj["d"] as? JsonObject)?.get("user")?.toString()
                val username = userObj?.let(DiscordRpcPayloadBuilder::parseUserDisplayName)
                    ?: activeUsername.ifBlank { "Discord" }
                Log.i("KodaDiscord", "Gateway READY user=$username")
                _status.update { DiscordRpcStatus.Connected(username) }
                scope.launch { settingsRepository.updateDiscordUsername(username) }
                refreshSmallAssetIdAsync()
                val st = latestPlayback?.value
                if (st != null && st.currentTrack != null && st.isPlaying) {
                    schedulePresenceSync(st, force = true)
                }
            }
        }
    }

    private fun startHeartbeat(ws: WebSocket, intervalMs: Long) {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            delay((intervalMs * 0.5).toLong().coerceAtLeast(1_000L))
            while (isActive && webSocket === ws) {
                ws.send(DiscordRpcPayloadBuilder.buildHeartbeatJson(lastSeq.get()))
                delay(intervalMs)
            }
        }
    }

    private fun handleDisconnect(token: String, code: Int, message: String?) {
        Log.w("KodaDiscord", "Gateway closed/failed: code=$code msg=$message")
        heartbeatJob?.cancel()
        heartbeatJob = null
        isReady.set(false)
        webSocket = null
        resetTargetPresence()

        if (!rpcEnabled || activeToken != token) return
        if (code == 4004) {
            _status.update { DiscordRpcStatus.Error("Token expired") }
            return
        }
        if (!message.isNullOrBlank() && reconnectAttempt >= 2) {
            _status.update { DiscordRpcStatus.Error(message) }
        } else {
            _status.update { DiscordRpcStatus.Connecting }
        }
        val backoffDelays = longArrayOf(3_000L, 6_000L, 15_000L, 30_000L)
        val waitMs = backoffDelays[reconnectAttempt.coerceAtMost(backoffDelays.lastIndex)]
        reconnectAttempt++
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(waitMs)
            if (rpcEnabled && activeToken == token && webSocket == null) {
                connect(token, activeSuperProperties, activeUserAgent)
            }
        }
    }

    private fun disconnect(clearPresence: Boolean) {
        reconnectJob?.cancel()
        reconnectJob = null
        presenceJob?.cancel()
        presenceJob = null
        closeSocketOnly(clearPresence)
        resetTargetPresence()
    }

    private fun closeSocketOnly(clearPresence: Boolean) {
        heartbeatJob?.cancel()
        heartbeatJob = null
        isReady.set(false)
        val ws = webSocket
        webSocket = null
        if (ws != null) {
            if (clearPresence) {
                runCatching { ws.send(DiscordRpcPayloadBuilder.buildClearPresenceJson()) }
            }
            runCatching { ws.close(1000, "Disabled") }
        }
    }

    private fun schedulePresenceSync(state: PlaybackState, force: Boolean) {
        // Reserve the target state immediately so 250ms playback ticks do not cancel the in-flight send.
        val scheduledSig = signatureOf(state)
        val scheduledIsPlaying = state.isPlaying
        val scheduledPosMs = state.positionMs
        val scheduledWallMs = System.currentTimeMillis()
        targetSignature = scheduledSig
        targetIsPlaying = scheduledIsPlaying
        targetPosMs = scheduledPosMs
        targetWallMs = scheduledWallMs

        presenceJob?.cancel()
        presenceJob = scope.launch {
            if (!force) delay(150L)
            val ws = webSocket ?: run {
                resetTargetPresence()
                return@launch
            }
            val token = activeToken.takeIf { it.isNotBlank() } ?: run {
                resetTargetPresence()
                return@launch
            }
            if (!rpcEnabled || !isReady.get()) {
                resetTargetPresence()
                return@launch
            }

            val track = state.currentTrack
            if (track == null || !scheduledIsPlaying) {
                if (!hasActivePresence) return@launch
                val sent = runCatching { ws.send(DiscordRpcPayloadBuilder.buildClearPresenceJson()) }.getOrDefault(false)
                if (sent) {
                    hasActivePresence = false
                    Log.i("KodaDiscord", "Cleared presence")
                } else {
                    resetTargetPresence()
                }
                return@launch
            }

            val effectiveDuration = state.durationMs.takeIf { it > 0L } ?: track.durationMs
            val largeAsset = resolveLargeImageAsset(track, token)
            val nowMs = System.currentTimeMillis()
            val payload = DiscordRpcPayloadBuilder.buildTrackPresenceJson(
                track = track,
                positionMs = scheduledPosMs + (nowMs - scheduledWallMs).coerceAtLeast(0L),
                durationMs = effectiveDuration,
                appVersion = appVersion,
                largeImageAsset = largeAsset,
                smallImageAsset = smallAssetId,
                nowMs = nowMs
            )
            if (webSocket === ws && isReady.get() && rpcEnabled) {
                val sent = runCatching { ws.send(payload) }.getOrDefault(false)
                if (sent) {
                    hasActivePresence = true
                    Log.i("KodaDiscord", "Sent presence: track=${track.title} largeAsset=${largeAsset != null}")
                } else {
                    Log.w("KodaDiscord", "Failed sending presence for track=${track.title}")
                    resetTargetPresence()
                }
            }
        }
    }

    private fun refreshSmallAssetIdAsync() {
        scope.launch {
            runCatching {
                val req = Request.Builder()
                    .url("$DISCORD_API_BASE/oauth2/applications/$DISCORD_APP_ID/assets")
                    .get()
                    .build()
                restClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val body = resp.body?.string().orEmpty()
                        DiscordRpcPayloadBuilder.parseAssetIdByName(body, DISCORD_SMALL_ASSET_NAME)
                            ?.let { smallAssetId = it }
                    }
                }
            }
        }
    }

    private suspend fun resolveLargeImageAsset(track: Track, token: String): String? {
        val coverUrl = resolvePublicCoverUrl(track) ?: return null
        synchronized(externalAssetCache) {
            externalAssetCache[coverUrl]?.let { return it }
        }
        return withContext(Dispatchers.IO) {
            runCatching {
                val bodyJson = buildJsonObject {
                    put("urls", buildJsonArray { add(coverUrl) })
                }.toString()
                val reqBuilder = Request.Builder()
                    .url("$DISCORD_API_BASE/applications/$DISCORD_APP_ID/external-assets")
                    .header("Authorization", token)
                    .header("Origin", DISCORD_ORIGIN)
                    .header("Referer", DISCORD_REFERER)
                    .header("User-Agent", sanitizeDiscordWebUserAgent(activeUserAgent))
                if (activeSuperProperties.isNotBlank()) {
                    reqBuilder.header("X-Super-Properties", activeSuperProperties)
                }
                if (activeCookies.isNotBlank()) {
                    reqBuilder.header("Cookie", activeCookies)
                }
                val req = reqBuilder
                    .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE.toMediaType()))
                    .build()
                restClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        Log.w("KodaDiscord", "external-assets HTTP ${resp.code} for $coverUrl")
                        return@withContext null
                    }
                    val raw = resp.body?.string().orEmpty()
                    val mpPath = DiscordRpcPayloadBuilder.parseExternalAssetPath(raw) ?: return@withContext null
                    synchronized(externalAssetCache) {
                        externalAssetCache[coverUrl] = mpPath
                    }
                    mpPath
                }
            }.getOrNull()
        }
    }

    private suspend fun resolvePublicCoverUrl(track: Track): String? {
        val direct = track.artworkUri?.trim()
        if (!direct.isNullOrBlank() && (direct.startsWith("http://", ignoreCase = true) || direct.startsWith("https://", ignoreCase = true))) {
            return direct
        }
        val key = "${track.artist.trim().lowercase()}|${track.title.trim().lowercase()}"
        synchronized(trackCoverUrlCache) {
            trackCoverUrlCache[key]?.let { return it }
        }
        val found = coverArtResolver.findArtwork(track.title, track.artist)?.coverUrl
            ?: track.album.takeIf { it.isNotBlank() }?.let { coverArtResolver.findAlbumCover(it, track.artist) }
        if (!found.isNullOrBlank()) {
            synchronized(trackCoverUrlCache) {
                trackCoverUrlCache[key] = found
            }
        }
        return found
    }
}
