package dev.koda.data.importer

import dev.koda.core.model.ImportService
import dev.koda.core.model.ImportedPlaylistDraft
import dev.koda.core.model.ImportedTrackDraft
import dev.koda.core.model.OnlineSearchResult
import dev.koda.core.model.RemoteServicePlaylist
import dev.koda.core.model.YandexDeviceCode
import dev.koda.data.library.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

data class YandexDownloadInfo(
    val codec: String,
    val bitrateInKbps: Int,
    val downloadInfoUrl: String,
    val preview: Boolean = false
)

sealed class YandexResourceRef {
    data class UserPlaylist(val owner: String, val kind: String, val host: String) : YandexResourceRef()
    data class UuidPlaylist(val uuid: String) : YandexResourceRef()
    data class Album(val albumId: String) : YandexResourceRef()
}

object YandexMusicParser {
    private val json = Json { ignoreUnknownKeys = true }
    private val userPlaylistRegex = Regex(
        """music\.yandex\.(ru|com|by|kz)/users/([^/?#]+)/playlists/(\d+)""",
        RegexOption.IGNORE_CASE
    )
    private val uuidPlaylistRegex = Regex(
        """music\.yandex\.(ru|com|by|kz)/playlists/([A-Za-z0-9._-]+)""",
        RegexOption.IGNORE_CASE
    )
    private val albumRegex = Regex(
        """music\.yandex\.(ru|com|by|kz)/album/(\d+)""",
        RegexOption.IGNORE_CASE
    )

    fun parseUrl(input: String): YandexResourceRef? {
        val trimmed = input.trim()
        userPlaylistRegex.find(trimmed)?.let { m ->
            return YandexResourceRef.UserPlaylist(
                host = "music.yandex.${m.groupValues[1].lowercase()}",
                owner = m.groupValues[2],
                kind = m.groupValues[3]
            )
        }
        uuidPlaylistRegex.find(trimmed)?.let { m ->
            return YandexResourceRef.UuidPlaylist(uuid = m.groupValues[2])
        }
        albumRegex.find(trimmed)?.let { m ->
            return YandexResourceRef.Album(albumId = m.groupValues[2])
        }
        return null
    }

    fun parseJson(rawBody: String, sourceUrl: String? = null): Result<ImportedPlaylistDraft> {
        val trimmed = rawBody.trimStart()
        if (trimmed.startsWith("<") || trimmed.contains("showcaptcha", ignoreCase = true)) {
            return Result.failure(
                ImportException.CaptchaOrBlocked(
                    "Yandex Music blocked the request. Export the playlist as JSON, CSV, or M3U and import the file."
                )
            )
        }

        return try {
            val root = json.parseToJsonElement(rawBody).jsonObject
            val payload = when {
                root["playlist"] is JsonObject -> root["playlist"]!!.jsonObject
                root["result"] is JsonObject -> root["result"]!!.jsonObject
                else -> root
            }

            val title = payload["title"]?.jsonPrimitive?.contentOrNull?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: "Yandex Music playlist"
            val coverUrl = extractCoverUrl(payload)

            val trackList = mutableListOf<ImportedTrackDraft>()
            val directTracks = payload["tracks"] as? JsonArray
            if (directTracks != null) {
                directTracks.forEach { el ->
                    parseTrackObject(el.jsonObject)?.let(trackList::add)
                }
            }
            val volumes = payload["volumes"] as? JsonArray
            if (trackList.isEmpty() && volumes != null) {
                volumes.forEach { vol ->
                    (vol as? JsonArray)?.forEach { el ->
                        parseTrackObject(el.jsonObject, fallbackAlbum = title)?.let(trackList::add)
                    }
                }
            }

            if (trackList.isEmpty()) {
                return Result.failure(
                    ImportException.PrivateOrUnavailable("Playlist is empty or private.")
                )
            }

            Result.success(
                ImportedPlaylistDraft(
                    name = title,
                    service = ImportService.YANDEX_MUSIC,
                    sourceUrl = sourceUrl,
                    coverUrl = coverUrl,
                    tracks = trackList
                )
            )
        } catch (_: Exception) {
            Result.failure(
                ImportException.PrivateOrUnavailable("Failed to parse Yandex Music response.")
            )
        }
    }

    fun parseDeviceCodeResponse(rawBody: String): YandexDeviceCode? {
        return try {
            val root = json.parseToJsonElement(rawBody).jsonObject
            val deviceCode = root["device_code"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: return null
            val userCode = root["user_code"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: return null
            val verificationUrl = root["verification_url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: "https://ya.ru/device"
            val intervalSec = root["interval"]?.jsonPrimitive?.intOrNull?.coerceAtLeast(3) ?: 5
            val expiresInSec = root["expires_in"]?.jsonPrimitive?.intOrNull?.coerceAtLeast(60) ?: 600
            YandexDeviceCode(
                deviceCode = deviceCode,
                userCode = userCode,
                verificationUrl = verificationUrl,
                intervalSec = intervalSec,
                expiresInSec = expiresInSec
            )
        } catch (_: Exception) {
            null
        }
    }

    /** Returns Pair(accessToken, errorCode). */
    fun parseDeviceTokenResponse(rawBody: String): Pair<String?, String?> {
        return try {
            val root = json.parseToJsonElement(rawBody).jsonObject
            val token = root["access_token"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            val error = root["error"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            token to error
        } catch (_: Exception) {
            null to "parse_error"
        }
    }

    fun parseAccountUid(rawBody: String): Pair<String, String?>? {
        return try {
            val root = json.parseToJsonElement(rawBody).jsonObject
            val account = root["result"]?.jsonObject?.get("account")?.jsonObject ?: return null
            val uid = account["uid"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: return null
            val login = account["login"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            uid to login
        } catch (_: Exception) {
            null
        }
    }

    fun parseUserPlaylistsList(rawBody: String, ownerFallback: String): List<RemoteServicePlaylist> {
        val trimmed = rawBody.trimStart()
        if (trimmed.startsWith("<") || trimmed.contains("showcaptcha", ignoreCase = true)) {
            return emptyList()
        }
        return try {
            val root = json.parseToJsonElement(rawBody).jsonObject
            val items = (root["result"] as? JsonArray)
                ?: (root["playlists"] as? JsonArray)
                ?: return emptyList()
            items.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val kind = obj["kind"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                val title = obj["title"]?.jsonPrimitive?.contentOrNull?.trim()
                    ?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                val trackCount = obj["trackCount"]?.jsonPrimitive?.intOrNull ?: 0
                val owner = obj["owner"]?.jsonObject?.get("login")?.jsonPrimitive?.contentOrNull
                    ?.takeIf { it.isNotBlank() }
                    ?: obj["uid"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: ownerFallback
                val cover = extractCoverUrl(obj)
                RemoteServicePlaylist(
                    id = "ym_${owner}_$kind",
                    service = ImportService.YANDEX_MUSIC,
                    title = title,
                    trackCount = trackCount,
                    coverUrl = cover,
                    owner = owner,
                    kind = kind,
                    isLikedCollection = kind == "3"
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun parseLikedTrackIds(rawBody: String): List<String> {
        return try {
            val root = json.parseToJsonElement(rawBody).jsonObject
            val tracks = root["result"]?.jsonObject
                ?.get("library")?.jsonObject
                ?.get("tracks") as? JsonArray
                ?: return emptyList()
            tracks.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val id = obj["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                val albumId = obj["albumId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                if (albumId != null) "$id:$albumId" else id
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun parseTracksBatch(rawBody: String, playlistTitle: String): Result<ImportedPlaylistDraft> {
        return try {
            val root = json.parseToJsonElement(rawBody).jsonObject
            val arr = root["result"] as? JsonArray
                ?: return Result.failure(ImportException.PrivateOrUnavailable("No tracks returned."))
            val tracks = arr.mapNotNull { el ->
                (el as? JsonObject)?.let { parseTrackObject(it) }
            }
            if (tracks.isEmpty()) {
                Result.failure(ImportException.PrivateOrUnavailable("Playlist is empty."))
            } else {
                Result.success(
                    ImportedPlaylistDraft(
                        name = playlistTitle,
                        service = ImportService.YANDEX_MUSIC,
                        tracks = tracks
                    )
                )
            }
        } catch (_: Exception) {
            Result.failure(ImportException.PrivateOrUnavailable("Failed to parse Yandex Music tracks."))
        }
    }

    private fun parseTrackObject(obj: JsonObject, fallbackAlbum: String? = null): ImportedTrackDraft? {
        val inner = (obj["track"] as? JsonObject) ?: obj
        val title = inner["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (title.isEmpty()) return null
        val artists = (inner["artists"] as? JsonArray)
            ?.mapNotNull { it.jsonObject["name"]?.jsonPrimitive?.contentOrNull?.trim() }
            ?.filter { it.isNotEmpty() }
            ?.joinToString(", ")
            .orEmpty()
        val album = (inner["albums"] as? JsonArray)
            ?.firstOrNull()?.jsonObject
            ?.get("title")?.jsonPrimitive?.contentOrNull?.trim()
            ?: fallbackAlbum
        val durationMs = inner["durationMs"]?.jsonPrimitive?.longOrNull
        return ImportedTrackDraft(
            title = title,
            artist = artists,
            album = album,
            durationMs = durationMs
        )
    }

    private fun extractCoverUrl(payload: JsonObject): String? {
        val uri = payload["cover"]?.jsonObject?.get("uri")?.jsonPrimitive?.contentOrNull
            ?: payload["coverUri"]?.jsonPrimitive?.contentOrNull
            ?: payload["ogImage"]?.jsonPrimitive?.contentOrNull
            ?: return null
        val normalized = uri.replace("%%", "400x400")
        return if (normalized.startsWith("http")) normalized else "https://$normalized"
    }

    fun parseSearchTracks(rawBody: String): List<OnlineSearchResult> {
        return try {
            val root = json.parseToJsonElement(rawBody).jsonObject
            val results = root["result"]?.jsonObject
                ?.get("tracks")?.jsonObject
                ?.get("results") as? JsonArray
                ?: return emptyList()
            results.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val available = obj["available"]?.jsonPrimitive?.booleanOrNull ?: true
                if (!available) return@mapNotNull null
                val id = obj["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                val baseTitle = obj["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (baseTitle.isEmpty()) return@mapNotNull null
                val version = obj["version"]?.jsonPrimitive?.contentOrNull?.trim()
                val title = if (!version.isNullOrEmpty() && !baseTitle.contains(version, ignoreCase = true)) {
                    "$baseTitle ($version)"
                } else {
                    baseTitle
                }
                val artist = (obj["artists"] as? JsonArray)
                    ?.mapNotNull { it.jsonObject["name"]?.jsonPrimitive?.contentOrNull?.trim() }
                    ?.filter { it.isNotEmpty() }
                    ?.joinToString(", ")
                    .orEmpty()
                val durationMs = obj["durationMs"]?.jsonPrimitive?.longOrNull ?: 0L
                val cover = extractCoverUrl(obj)
                OnlineSearchResult(
                    id = "ym_$id",
                    videoUrl = "${YandexMusicImportProvider.TRACK_SCHEME_PREFIX}$id",
                    title = title,
                    artist = artist,
                    durationMs = durationMs,
                    thumbnailUrl = cover,
                    sourceLabel = "Yandex Music"
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun parseDownloadInfoList(rawBody: String): List<YandexDownloadInfo> {
        return try {
            val root = json.parseToJsonElement(rawBody).jsonObject
            val arr = root["result"] as? JsonArray ?: return emptyList()
            arr.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val preview = obj["preview"]?.jsonPrimitive?.booleanOrNull ?: false
                if (preview) return@mapNotNull null
                val url = obj["downloadInfoUrl"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                val codec = obj["codec"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { "mp3" }
                val bitrate = obj["bitrateInKbps"]?.jsonPrimitive?.intOrNull ?: 0
                YandexDownloadInfo(
                    codec = codec,
                    bitrateInKbps = bitrate,
                    downloadInfoUrl = url,
                    preview = false
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun parseDownloadXmlAndSign(xmlBody: String): String? {
        fun tag(name: String): String? =
            Regex("""<$name>([^<]+)</$name>""", RegexOption.IGNORE_CASE)
                .find(xmlBody)
                ?.groupValues
                ?.getOrNull(1)
                ?.trim()
                ?.takeIf { it.isNotEmpty() }

        val host = tag("host") ?: return null
        val path = tag("path") ?: return null
        val ts = tag("ts") ?: return null
        val s = tag("s") ?: return null
        val signInput = "XGRlBW9FXlekgbPrRHuSiA${path.removePrefix("/")}$s"
        val sign = MessageDigest.getInstance("MD5")
            .digest(signInput.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return "https://$host/get-mp3/$sign/$ts$path"
    }
}

@Singleton
class YandexMusicImportProvider @Inject constructor(
    private val httpClient: OkHttpClient,
    private val settingsRepository: SettingsRepository
) : ServiceImportProvider {
    override val service: ImportService = ImportService.YANDEX_MUSIC

    override fun canHandleUrl(url: String): Boolean = YandexMusicParser.parseUrl(url) != null

    override suspend fun importFromUrl(url: String): Result<ImportedPlaylistDraft> =
        withContext(Dispatchers.IO) {
            val ref = YandexMusicParser.parseUrl(url)
                ?: return@withContext Result.failure(
                    ImportException.InvalidUrl("Invalid Yandex Music link.")
                )
            val urlsToTry = when (ref) {
                is YandexResourceRef.UserPlaylist -> listOf(
                    "https://${ref.host}/handlers/playlist.jsx?owner=${ref.owner}&kinds=${ref.kind}",
                    "https://api.music.yandex.net/users/${ref.owner}/playlists/${ref.kind}"
                )
                is YandexResourceRef.UuidPlaylist -> listOf(
                    "https://api.music.yandex.net/playlist/${ref.uuid}"
                )
                is YandexResourceRef.Album -> listOf(
                    "https://api.music.yandex.net/albums/${ref.albumId}/with-tracks"
                )
            }

            var lastFailure: Throwable? = null
            for (endpoint in urlsToTry) {
                val request = Request.Builder()
                    .url(endpoint)
                    .header("Accept", "application/json")
                    .header("Referer", "https://music.yandex.ru/")
                    .header("X-Retpath-Y", "https://music.yandex.ru/")
                    .build()
                try {
                    httpClient.newCall(request).execute().use { response ->
                        if (response.code == 403 || response.code == 429) {
                            return@withContext Result.failure(
                                ImportException.CaptchaOrBlocked(
                                    "Yandex Music blocked the request. Try importing a JSON, CSV, or M3U file instead."
                                )
                            )
                        }
                        if (!response.isSuccessful) {
                            lastFailure = ImportException.PrivateOrUnavailable(
                                "Yandex Music returned HTTP ${response.code}."
                            )
                            return@use
                        }
                        val body = response.body?.string().orEmpty()
                        val parsed = YandexMusicParser.parseJson(body, url.trim())
                        if (parsed.isSuccess) return@withContext parsed
                        val err = parsed.exceptionOrNull()
                        if (err is ImportException.CaptchaOrBlocked) {
                            return@withContext parsed
                        }
                        lastFailure = err
                    }
                } catch (e: Exception) {
                    lastFailure = ImportException.NetworkError("Network error while contacting Yandex Music.", e)
                }
            }

            Result.failure(
                lastFailure ?: ImportException.PrivateOrUnavailable("Could not load Yandex Music playlist.")
            )
        }

    suspend fun fetchUserPlaylists(login: String, oauthToken: String?): Result<List<RemoteServicePlaylist>> =
        withContext(Dispatchers.IO) {
            val token = oauthToken?.trim().orEmpty()
            val cleanLogin = login.trim().removePrefix("@")

            if (token.isNotEmpty()) {
                val statusReq = Request.Builder()
                    .url("https://api.music.yandex.net/account/status")
                    .header("Accept", "application/json")
                    .header("Authorization", "OAuth $token")
                    .header("User-Agent", "Yandex-Music-API")
                    .build()
                try {
                    val accountInfo = httpClient.newCall(statusReq).execute().use { resp ->
                        if (resp.code == 401 || resp.code == 403) {
                            return@withContext Result.failure(
                                ImportException.PrivateOrUnavailable("Yandex OAuth token is invalid or expired.")
                            )
                        }
                        if (!resp.isSuccessful) {
                            return@withContext Result.failure(
                                ImportException.PrivateOrUnavailable("Yandex Music returned HTTP ${resp.code}.")
                            )
                        }
                        YandexMusicParser.parseAccountUid(resp.body?.string().orEmpty())
                    } ?: return@withContext Result.failure(
                        ImportException.PrivateOrUnavailable("Could not read Yandex Music account info.")
                    )

                    val (uid, accLogin) = accountInfo
                    val listReq = Request.Builder()
                        .url("https://api.music.yandex.net/users/$uid/playlists/list")
                        .header("Accept", "application/json")
                        .header("Authorization", "OAuth $token")
                        .header("User-Agent", "Yandex-Music-API")
                        .build()
                    val listBody = httpClient.newCall(listReq).execute().use { resp ->
                        if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
                    }
                    val parsed = YandexMusicParser.parseUserPlaylistsList(listBody, accLogin ?: uid)
                    val liked = RemoteServicePlaylist(
                        id = "ym_likes_$uid",
                        service = ImportService.YANDEX_MUSIC,
                        title = "Liked tracks",
                        owner = uid,
                        kind = "likes",
                        isLikedCollection = true
                    )
                    return@withContext Result.success(
                        listOf(liked) + parsed.filterNot { it.isLikedCollection && it.kind == "3" }
                    )
                } catch (e: Exception) {
                    return@withContext Result.failure(
                        ImportException.NetworkError("Network error while contacting Yandex Music.", e)
                    )
                }
            }

            if (cleanLogin.isEmpty()) {
                return@withContext Result.failure(
                    ImportException.InvalidUrl("Enter your Yandex login or OAuth token.")
                )
            }

            val endpoints = listOf(
                "https://api.music.yandex.net/users/$cleanLogin/playlists/list",
                "https://music.yandex.ru/handlers/library.jsx?owner=$cleanLogin&filter=playlists"
            )
            var lastErr: Throwable? = null
            for (url in endpoints) {
                val req = Request.Builder()
                    .url(url)
                    .header("Accept", "application/json")
                    .header("Referer", "https://music.yandex.ru/")
                    .header("X-Retpath-Y", "https://music.yandex.ru/")
                    .build()
                try {
                    httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            lastErr = ImportException.PrivateOrUnavailable("Yandex Music returned HTTP ${resp.code}.")
                            return@use
                        }
                        val body = resp.body?.string().orEmpty()
                        if (body.trimStart().startsWith("<") || body.contains("showcaptcha", ignoreCase = true)) {
                            lastErr = ImportException.CaptchaOrBlocked(
                                "Yandex Music blocked the request. Try adding an OAuth token or importing a file."
                            )
                            return@use
                        }
                        val playlists = YandexMusicParser.parseUserPlaylistsList(body, cleanLogin)
                        val liked = RemoteServicePlaylist(
                            id = "ym_${cleanLogin}_3",
                            service = ImportService.YANDEX_MUSIC,
                            title = "Liked tracks",
                            owner = cleanLogin,
                            kind = "3",
                            isLikedCollection = true
                        )
                        val merged = listOf(liked) + playlists.filterNot { it.kind == "3" }
                        return@withContext Result.success(merged)
                    }
                } catch (e: Exception) {
                    lastErr = ImportException.NetworkError("Network error while contacting Yandex Music.", e)
                }
            }
            Result.failure(lastErr ?: ImportException.PrivateOrUnavailable("Could not load Yandex Music playlists."))
        }

    suspend fun importUserPlaylist(
        playlist: RemoteServicePlaylist,
        oauthToken: String?
    ): Result<ImportedPlaylistDraft> = withContext(Dispatchers.IO) {
        val token = oauthToken?.trim().orEmpty()
        val owner = playlist.owner.orEmpty()
        val kind = playlist.kind.orEmpty()

        if (playlist.isLikedCollection && token.isNotEmpty() && owner.isNotEmpty()) {
            try {
                val likesReq = Request.Builder()
                    .url("https://api.music.yandex.net/users/$owner/likes/tracks")
                    .header("Accept", "application/json")
                    .header("Authorization", "OAuth $token")
                    .header("User-Agent", "Yandex-Music-API")
                    .build()
                val ids = httpClient.newCall(likesReq).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(
                            ImportException.PrivateOrUnavailable("Yandex Music returned HTTP ${resp.code}.")
                        )
                    }
                    YandexMusicParser.parseLikedTrackIds(resp.body?.string().orEmpty())
                }
                if (ids.isEmpty()) {
                    return@withContext Result.failure(
                        ImportException.PrivateOrUnavailable("No liked tracks found.")
                    )
                }
                val collected = mutableListOf<ImportedTrackDraft>()
                for (chunk in ids.take(400).chunked(80)) {
                    val form = FormBody.Builder()
                        .add("track-ids", chunk.joinToString(","))
                        .build()
                    val tracksReq = Request.Builder()
                        .url("https://api.music.yandex.net/tracks")
                        .post(form)
                        .header("Accept", "application/json")
                        .header("Authorization", "OAuth $token")
                        .header("User-Agent", "Yandex-Music-API")
                        .build()
                    httpClient.newCall(tracksReq).execute().use { resp ->
                        if (resp.isSuccessful) {
                            YandexMusicParser.parseTracksBatch(resp.body?.string().orEmpty(), playlist.title)
                                .getOrNull()?.let { collected.addAll(it.tracks) }
                        }
                    }
                }
                return@withContext if (collected.isEmpty()) {
                    Result.failure(ImportException.PrivateOrUnavailable("Could not load liked tracks."))
                } else {
                    Result.success(
                        ImportedPlaylistDraft(
                            name = playlist.title,
                            service = ImportService.YANDEX_MUSIC,
                            sourceUrl = "koda://quick/yandex/$owner/likes",
                            tracks = collected
                        )
                    )
                }
            } catch (e: Exception) {
                return@withContext Result.failure(
                    ImportException.NetworkError("Network error while loading liked tracks.", e)
                )
            }
        }

        if (token.isNotEmpty() && owner.isNotEmpty() && kind.isNotEmpty()) {
            try {
                val req = Request.Builder()
                    .url("https://api.music.yandex.net/users/$owner/playlists/$kind")
                    .header("Accept", "application/json")
                    .header("Authorization", "OAuth $token")
                    .header("User-Agent", "Yandex-Music-API")
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(
                            ImportException.PrivateOrUnavailable("Yandex Music returned HTTP ${resp.code}.")
                        )
                    }
                    return@withContext YandexMusicParser.parseJson(
                        resp.body?.string().orEmpty(),
                        "https://music.yandex.ru/users/$owner/playlists/$kind"
                    )
                }
            } catch (e: Exception) {
                return@withContext Result.failure(
                    ImportException.NetworkError("Network error while loading playlist.", e)
                )
            }
        }

        importFromUrl("https://music.yandex.ru/users/$owner/playlists/$kind")
    }

    suspend fun requestDeviceCode(clientId: String): Result<YandexDeviceCode> =
        withContext(Dispatchers.IO) {
            val cid = clientId.trim()
            if (cid.isEmpty()) {
                return@withContext Result.failure(ImportException.InvalidUrl("Enter your Yandex OAuth Client ID."))
            }
            val form = FormBody.Builder()
                .add("client_id", cid)
                .add("device_name", "Koda Player")
                .build()
            val req = Request.Builder()
                .url("https://oauth.yandex.ru/device/code")
                .post(form)
                .header("Accept", "application/json")
                .build()
            try {
                httpClient.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(
                            ImportException.PrivateOrUnavailable("Yandex OAuth returned HTTP ${resp.code}.")
                        )
                    }
                    val parsed = YandexMusicParser.parseDeviceCodeResponse(body)
                        ?: return@withContext Result.failure(
                            ImportException.PrivateOrUnavailable("Could not read Yandex device code response.")
                        )
                    Result.success(parsed)
                }
            } catch (e: Exception) {
                Result.failure(
                    ImportException.NetworkError(
                        "Yandex OAuth error: ${e.javaClass.simpleName}: ${e.message.orEmpty()}",
                        e
                    )
                )
            }
        }

    /** Returns Result.success(token) when approved, Result.success(null) while pending, or Result.failure on fatal error. */
    suspend fun pollDeviceTokenOnce(
        clientId: String,
        clientSecret: String,
        deviceCode: String
    ): Result<String?> = withContext(Dispatchers.IO) {
        val formBuilder = FormBody.Builder()
            .add("grant_type", "device_code")
            .add("code", deviceCode)
            .add("client_id", clientId.trim())
        if (clientSecret.isNotBlank()) {
            formBuilder.add("client_secret", clientSecret.trim())
        }
        val req = Request.Builder()
            .url("https://oauth.yandex.ru/token")
            .post(formBuilder.build())
            .header("Accept", "application/json")
            .build()
        try {
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val (token, err) = YandexMusicParser.parseDeviceTokenResponse(body)
                when {
                    !token.isNullOrBlank() -> Result.success(token)
                    err == "authorization_pending" || err == "slow_down" -> Result.success(null)
                    !err.isNullOrBlank() -> Result.failure(
                        ImportException.PrivateOrUnavailable("Yandex OAuth: $err")
                    )
                    !resp.isSuccessful -> Result.failure(
                        ImportException.PrivateOrUnavailable("Yandex OAuth returned HTTP ${resp.code}.")
                    )
                    else -> Result.success(null)
                }
            }
        } catch (e: Exception) {
            Result.success(null)
        }
    }

    suspend fun searchCatalog(query: String, limit: Int = 15): List<OnlineSearchResult> =
        withContext(Dispatchers.IO) {
            val token = settingsRepository.serviceAuth.first().yandexToken.trim()
            val trimmed = query.trim()
            if (token.isEmpty() || trimmed.isEmpty()) return@withContext emptyList()
            val encoded = URLEncoder.encode(trimmed, "UTF-8")
            val req = Request.Builder()
                .url("https://api.music.yandex.net/search?type=track&page=0&text=$encoded")
                .header("Accept", "application/json")
                .header("Authorization", "OAuth $token")
                .header("User-Agent", "Yandex-Music-API")
                .build()
            runCatching {
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) emptyList()
                    else YandexMusicParser.parseSearchTracks(resp.body?.string().orEmpty()).take(limit)
                }
            }.getOrDefault(emptyList())
        }

    suspend fun resolveDirectTrack(
        trackId: String,
        title: String,
        artist: String,
        coverUrl: String?,
        highQuality: Boolean
    ): ResolvedAudioCandidate? = withContext(Dispatchers.IO) {
        val token = settingsRepository.serviceAuth.first().yandexToken.trim()
        if (token.isEmpty() || trackId.isBlank()) return@withContext null
        val infoList = runCatching {
            val req = Request.Builder()
                .url("https://api.music.yandex.net/tracks/$trackId/download-info")
                .header("Accept", "application/json")
                .header("Authorization", "OAuth $token")
                .header("User-Agent", "Yandex-Music-API")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) emptyList()
                else YandexMusicParser.parseDownloadInfoList(resp.body?.string().orEmpty())
            }
        }.getOrDefault(emptyList())
        if (infoList.isEmpty()) return@withContext null

        val mp3Pool = infoList.filter { it.codec.equals("mp3", ignoreCase = true) }
        val pool = mp3Pool.ifEmpty { infoList }
        val chosen = if (highQuality) {
            pool.maxByOrNull { it.bitrateInKbps }
        } else {
            val standard = pool.filter { it.bitrateInKbps in 1..192 }
            standard.maxByOrNull { it.bitrateInKbps } ?: pool.minByOrNull { it.bitrateInKbps }
        } ?: return@withContext null

        val xmlBody = runCatching {
            val xmlReq = Request.Builder()
                .url(chosen.downloadInfoUrl)
                .header("Authorization", "OAuth $token")
                .header("User-Agent", "Yandex-Music-API")
                .build()
            httpClient.newCall(xmlReq).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.string()
            }
        }.getOrNull() ?: return@withContext null

        val signedUrl = YandexMusicParser.parseDownloadXmlAndSign(xmlBody) ?: return@withContext null
        ResolvedAudioCandidate(
            title = title,
            artist = artist,
            downloadUrl = signedUrl,
            coverUrl = coverUrl,
            extension = chosen.codec.lowercase().ifBlank { "mp3" },
            sourceName = "Yandex Music",
            confidence = 1.0f,
            isHls = false
        )
    }

    suspend fun searchDirectAudioCandidate(
        title: String,
        artist: String,
        durationMs: Long?,
        highQuality: Boolean
    ): ResolvedAudioCandidate? = withContext(Dispatchers.IO) {
        val token = settingsRepository.serviceAuth.first().yandexToken.trim()
        if (token.isEmpty()) return@withContext null
        val queries = SearchQuerySanitizer.buildQueryCascade(title, artist).take(2)
        for (q in queries) {
            val results = searchCatalog(q, limit = 15)
            val best = YouTubeMatchScorer.pickBestMatch(results, title, artist, durationMs)
            if (best != null) {
                val trackId = best.videoUrl.removePrefix(TRACK_SCHEME_PREFIX)
                val resolved = resolveDirectTrack(
                    trackId = trackId,
                    title = title.ifBlank { best.title },
                    artist = artist.ifBlank { best.artist },
                    coverUrl = best.thumbnailUrl,
                    highQuality = highQuality
                )
                if (resolved != null) return@withContext resolved
            }
        }
        null
    }

    companion object {
        const val TRACK_SCHEME_PREFIX = "yandex://track/"
    }
}
