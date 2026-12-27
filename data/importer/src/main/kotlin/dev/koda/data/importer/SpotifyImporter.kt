package dev.koda.data.importer

import dev.koda.core.model.ImportService
import dev.koda.core.model.ImportedPlaylistDraft
import dev.koda.core.model.ImportedTrackDraft
import dev.koda.core.model.RemoteServicePlaylist
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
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
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class SpotifyResourceRef(
    val type: String,
    val id: String
) {
    val embedUrl: String
        get() = "https://open.spotify.com/embed/$type/$id"

    val canonicalUrl: String
        get() = "https://open.spotify.com/$type/$id"
}

object SpotifyPlaylistParser {
    private val json = Json { ignoreUnknownKeys = true }
    private val webUrlRegex = Regex(
        """open\.spotify\.com/(?:intl-[a-z-]+/)?(playlist|album)/([A-Za-z0-9]+)""",
        RegexOption.IGNORE_CASE
    )
    private val uriRegex = Regex(
        """^spotify:(playlist|album):([A-Za-z0-9]+)$""",
        RegexOption.IGNORE_CASE
    )
    private val nextDataRegex = Regex(
        """<script[^>]*id=["']__NEXT_DATA__["'][^>]*>(.*?)</script>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )

    fun parseUrl(input: String): SpotifyResourceRef? {
        val trimmed = input.trim()
        webUrlRegex.find(trimmed)?.let { match ->
            return SpotifyResourceRef(
                type = match.groupValues[1].lowercase(),
                id = match.groupValues[2]
            )
        }
        uriRegex.find(trimmed)?.let { match ->
            return SpotifyResourceRef(
                type = match.groupValues[1].lowercase(),
                id = match.groupValues[2]
            )
        }
        return null
    }

    fun parseEmbedHtml(html: String, sourceUrl: String? = null): Result<ImportedPlaylistDraft> {
        val match = nextDataRegex.find(html)
            ?: return Result.failure(
                ImportException.PrivateOrUnavailable("Could not read Spotify playlist data.")
            )
        val rawJson = match.groupValues[1].trim()
        return parseNextDataJson(rawJson, sourceUrl)
    }

    fun parseNextDataJson(rawJson: String, sourceUrl: String? = null): Result<ImportedPlaylistDraft> {
        return try {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val entity = root["props"]?.jsonObject
                ?.get("pageProps")?.jsonObject
                ?.get("state")?.jsonObject
                ?.get("data")?.jsonObject
                ?.get("entity")?.jsonObject
                ?: return Result.failure(
                    ImportException.PrivateOrUnavailable("Playlist is private or unavailable.")
                )

            val title = entity["name"]?.jsonPrimitive?.contentOrNull
                ?: entity["title"]?.jsonPrimitive?.contentOrNull
                ?: "Spotify playlist"

            val coverUrl = extractCoverUrl(entity)
            val fallbackArtist = entity["subtitle"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val trackList = entity["trackList"]?.jsonArray
                ?: return Result.failure(
                    ImportException.PrivateOrUnavailable("No tracks found in Spotify response.")
                )

            val tracks = trackList.mapNotNull { element ->
                val obj = element.jsonObject
                val trackTitle = obj["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (trackTitle.isEmpty()) return@mapNotNull null
                val rawArtist = obj["subtitle"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    .replace('\u00A0', ' ')
                val artist = rawArtist.ifEmpty { fallbackArtist }
                val durationMs = obj["duration"]?.jsonPrimitive?.longOrNull
                ImportedTrackDraft(
                    title = trackTitle,
                    artist = artist,
                    album = if (entity["type"]?.jsonPrimitive?.contentOrNull == "album") title else null,
                    durationMs = durationMs
                )
            }

            if (tracks.isEmpty()) {
                return Result.failure(
                    ImportException.PrivateOrUnavailable("Playlist is empty or private.")
                )
            }

            Result.success(
                ImportedPlaylistDraft(
                    name = title,
                    service = ImportService.SPOTIFY,
                    sourceUrl = sourceUrl,
                    coverUrl = coverUrl,
                    tracks = tracks
                )
            )
        } catch (e: Exception) {
            Result.failure(ImportException.PrivateOrUnavailable("Failed to parse Spotify playlist."))
        }
    }

    private fun extractCoverUrl(entity: JsonObject): String? {
        val sources = entity["visualIdentity"]?.jsonObject
            ?.get("image")?.jsonArray
            ?: entity["coverArt"]?.jsonObject?.get("sources")?.jsonArray
            ?: return null
        return sources.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
    }
}

data class SpotifyAuthTokens(
    val accessToken: String,
    val refreshToken: String? = null
)

object SpotifyPkceHelper {
    const val REDIRECT_URI = "koda://auth/spotify"
    private const val SCOPES = "playlist-read-private playlist-read-collaborative user-library-read user-read-private"

    fun generateCodeVerifier(): String {
        val bytes = ByteArray(48)
        SecureRandom().nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    fun generateState(): String {
        val bytes = ByteArray(24)
        SecureRandom().nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    fun codeChallenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    }

    fun buildAuthorizeUrl(clientId: String, challenge: String, state: String = ""): String {
        val encClient = URLEncoder.encode(clientId.trim(), "UTF-8")
        val encRedirect = URLEncoder.encode(REDIRECT_URI, "UTF-8")
        val encScopes = URLEncoder.encode(SCOPES, "UTF-8")
        val stateParam = if (state.isNotBlank()) {
            "&state=${URLEncoder.encode(state, "UTF-8")}"
        } else {
            ""
        }
        return "https://accounts.spotify.com/authorize" +
            "?response_type=code" +
            "&client_id=$encClient" +
            "&redirect_uri=$encRedirect" +
            "&scope=$encScopes" +
            "&code_challenge_method=S256" +
            "&code_challenge=$challenge" +
            stateParam
    }
}

object SpotifyApiParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parseTokenResponse(rawJson: String): String? = parseTokenPair(rawJson)?.accessToken

    fun parseTokenPair(rawJson: String): SpotifyAuthTokens? {
        return try {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val access = root["access_token"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: return null
            val refresh = root["refresh_token"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            SpotifyAuthTokens(accessToken = access, refreshToken = refresh)
        } catch (_: Exception) {
            null
        }
    }

    fun parseUserPlaylists(rawJson: String): List<RemoteServicePlaylist> {
        return try {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val items = root["items"] as? JsonArray ?: return emptyList()
            items.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val id = obj["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim()
                    ?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                // Spotify 2026 API uses items.total; legacy responses used tracks.total.
                val total = obj["items"]?.jsonObject?.get("total")?.jsonPrimitive?.intOrNull
                    ?: obj["tracks"]?.jsonObject?.get("total")?.jsonPrimitive?.intOrNull
                    ?: 0
                val cover = (obj["images"] as? JsonArray)
                    ?.firstOrNull()?.jsonObject
                    ?.get("url")?.jsonPrimitive?.contentOrNull
                val owner = obj["owner"]?.jsonObject?.get("display_name")?.jsonPrimitive?.contentOrNull
                RemoteServicePlaylist(
                    id = id,
                    service = ImportService.SPOTIFY,
                    title = name,
                    trackCount = total,
                    coverUrl = cover,
                    owner = owner
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun parseApiTracksPage(rawJson: String): Pair<List<ImportedTrackDraft>, String?> {
        return try {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val items = root["items"] as? JsonArray ?: return emptyList<ImportedTrackDraft>() to null
            val nextUrl = root["next"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            val tracks = items.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                // Spotify 2026 /playlists/{id}/items returns "item"; legacy & /me/tracks return "track".
                val trackObj = (obj["item"] as? JsonObject) ?: (obj["track"] as? JsonObject) ?: return@mapNotNull null
                val title = trackObj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (title.isEmpty()) return@mapNotNull null
                val artists = (trackObj["artists"] as? JsonArray)
                    ?.mapNotNull { it.jsonObject["name"]?.jsonPrimitive?.contentOrNull?.trim() }
                    ?.filter { it.isNotEmpty() }
                    ?.joinToString(", ")
                    .orEmpty()
                val album = trackObj["album"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull?.trim()
                val durationMs = trackObj["duration_ms"]?.jsonPrimitive?.longOrNull
                ImportedTrackDraft(
                    title = title,
                    artist = artists,
                    album = album,
                    durationMs = durationMs
                )
            }
            tracks to nextUrl
        } catch (_: Exception) {
            emptyList<ImportedTrackDraft>() to null
        }
    }
}

@Singleton
class SpotifyImportProvider @Inject constructor(
    httpClient: OkHttpClient
) : ServiceImportProvider {
    private val httpClient: OkHttpClient = httpClient.newBuilder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    override val service: ImportService = ImportService.SPOTIFY

    override fun canHandleUrl(url: String): Boolean = SpotifyPlaylistParser.parseUrl(url) != null

    override suspend fun importFromUrl(url: String): Result<ImportedPlaylistDraft> =
        withContext(Dispatchers.IO) {
            val ref = SpotifyPlaylistParser.parseUrl(url)
                ?: return@withContext Result.failure(
                    ImportException.InvalidUrl("Invalid Spotify playlist or album link.")
                )
            val request = Request.Builder()
                .url(ref.embedUrl)
                .header("Accept", "text/html,application/xhtml+xml")
                .header("Accept-Language", "en-US,en;q=0.9,ru;q=0.8")
                .header("User-Agent", KodaNewPipeDownloader.USER_AGENT)
                .build()
            try {
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(
                            ImportException.PrivateOrUnavailable(
                                "Spotify returned HTTP ${response.code}. Make sure the playlist is public."
                            )
                        )
                    }
                    val body = response.body?.string().orEmpty()
                    SpotifyPlaylistParser.parseEmbedHtml(body, ref.canonicalUrl)
                }
            } catch (e: Exception) {
                Result.failure(
                    ImportException.NetworkError(
                        "Cannot reach Spotify (${e.javaClass.simpleName}: ${e.message.orEmpty()}). Check connection/VPN or import a CSV/TXT file.",
                        e
                    )
                )
            }
        }

    suspend fun exchangePkceCode(
        clientId: String,
        code: String,
        codeVerifier: String
    ): Result<SpotifyAuthTokens> = withContext(Dispatchers.IO) {
        val form = FormBody.Builder()
            .add("client_id", clientId.trim())
            .add("grant_type", "authorization_code")
            .add("code", code.trim())
            .add("redirect_uri", SpotifyPkceHelper.REDIRECT_URI)
            .add("code_verifier", codeVerifier)
            .build()
        val req = Request.Builder()
            .url("https://accounts.spotify.com/api/token")
            .post(form)
            .header("Accept", "application/json")
            .build()
        try {
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        ImportException.PrivateOrUnavailable("Spotify auth failed (HTTP ${resp.code}).")
                    )
                }
                val tokens = SpotifyApiParser.parseTokenPair(body)
                    ?: return@withContext Result.failure(
                        ImportException.PrivateOrUnavailable("Spotify did not return an access token.")
                    )
                Result.success(tokens)
            }
        } catch (e: Exception) {
            Result.failure(ImportException.NetworkError("Network error during Spotify sign-in.", e))
        }
    }

    suspend fun refreshAccessToken(
        clientId: String,
        refreshToken: String
    ): Result<SpotifyAuthTokens> = withContext(Dispatchers.IO) {
        val form = FormBody.Builder()
            .add("client_id", clientId.trim())
            .add("grant_type", "refresh_token")
            .add("refresh_token", refreshToken.trim())
            .build()
        val req = Request.Builder()
            .url("https://accounts.spotify.com/api/token")
            .post(form)
            .header("Accept", "application/json")
            .build()
        try {
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        ImportException.PrivateOrUnavailable("Spotify refresh failed (HTTP ${resp.code}).")
                    )
                }
                val tokens = SpotifyApiParser.parseTokenPair(body)
                    ?: return@withContext Result.failure(
                        ImportException.PrivateOrUnavailable("Spotify refresh did not return a token.")
                    )
                Result.success(tokens)
            }
        } catch (e: Exception) {
            Result.failure(ImportException.NetworkError("Network error refreshing Spotify token.", e))
        }
    }

    suspend fun fetchUserPlaylists(accessToken: String): Result<List<RemoteServicePlaylist>> =
        withContext(Dispatchers.IO) {
            val token = accessToken.trim()
            if (token.isEmpty()) {
                return@withContext Result.failure(ImportException.InvalidUrl("Enter a Spotify access token."))
            }
            val req = Request.Builder()
                .url("https://api.spotify.com/v1/me/playlists?limit=50")
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/json")
                .build()
            try {
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.code == 401) {
                        return@withContext Result.failure(
                            ImportException.PrivateOrUnavailable("Spotify token expired (HTTP 401). Sign in again.")
                        )
                    }
                    if (resp.code == 403) {
                        return@withContext Result.failure(
                            ImportException.PrivateOrUnavailable("Spotify denied access (HTTP 403). Check scopes and allowlist.")
                        )
                    }
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(
                            ImportException.PrivateOrUnavailable("Spotify returned HTTP ${resp.code}.")
                        )
                    }
                    val playlists = SpotifyApiParser.parseUserPlaylists(resp.body?.string().orEmpty())
                    val liked = RemoteServicePlaylist(
                        id = "spotify_liked",
                        service = ImportService.SPOTIFY,
                        title = "Liked Songs",
                        isLikedCollection = true
                    )
                    Result.success(listOf(liked) + playlists)
                }
            } catch (e: Exception) {
                Result.failure(
                    ImportException.NetworkError(
                        "Cannot reach Spotify (${e.javaClass.simpleName}: ${e.message.orEmpty()}). Check connection/VPN or import a CSV/TXT file.",
                        e
                    )
                )
            }
        }

    suspend fun importUserPlaylist(
        playlist: RemoteServicePlaylist,
        accessToken: String
    ): Result<ImportedPlaylistDraft> = withContext(Dispatchers.IO) {
        val token = accessToken.trim()
        // Spotify 2026 Web API replaced /playlists/{id}/tracks with /playlists/{id}/items.
        val initialUrls = if (playlist.isLikedCollection) {
            listOf("https://api.spotify.com/v1/me/tracks?limit=50")
        } else {
            listOf(
                "https://api.spotify.com/v1/playlists/${playlist.id}/items?limit=100&additional_types=track",
                "https://api.spotify.com/v1/playlists/${playlist.id}/tracks?limit=100"
            )
        }

        val collected = mutableListOf<ImportedTrackDraft>()
        var lastError: Throwable? = null
        var hitForbidden = false

        for (startUrl in initialUrls) {
            var nextUrl: String? = startUrl
            var pages = 0
            collected.clear()
            var endpointOk = true
            try {
                while (nextUrl != null && pages < 6) {
                    val req = Request.Builder()
                        .url(nextUrl)
                        .header("Authorization", "Bearer $token")
                        .header("Accept", "application/json")
                        .build()
                    val outcome = httpClient.newCall(req).execute().use { resp ->
                        when (resp.code) {
                            401 -> return@withContext Result.failure(
                                ImportException.PrivateOrUnavailable("Spotify token expired (HTTP 401). Sign in again.")
                            )
                            403 -> {
                                hitForbidden = true
                                lastError = ImportException.PrivateOrUnavailable(
                                    "Spotify denied access (HTTP 403). Make sure you own this playlist or it is public."
                                )
                                null
                            }
                            404 -> {
                                lastError = ImportException.PrivateOrUnavailable("Spotify endpoint returned 404.")
                                null
                            }
                            else -> if (!resp.isSuccessful) {
                                lastError = ImportException.PrivateOrUnavailable("Spotify returned HTTP ${resp.code}.")
                                null
                            } else {
                                SpotifyApiParser.parseApiTracksPage(resp.body?.string().orEmpty())
                            }
                        }
                    }
                    if (outcome == null) {
                        endpointOk = false
                        break
                    }
                    collected.addAll(outcome.first)
                    nextUrl = outcome.second
                    pages++
                }
            } catch (e: Exception) {
                return@withContext Result.failure(
                    ImportException.NetworkError("Network error while loading Spotify tracks.", e)
                )
            }
            if (endpointOk && collected.isNotEmpty()) {
                return@withContext Result.success(
                    ImportedPlaylistDraft(
                        name = playlist.title,
                        service = ImportService.SPOTIFY,
                        sourceUrl = if (!playlist.isLikedCollection) {
                            "https://open.spotify.com/playlist/${playlist.id}"
                        } else {
                            "koda://quick/spotify/liked"
                        },
                        coverUrl = playlist.coverUrl,
                        tracks = collected
                    )
                )
            }
        }

        // Fallback to public embed HTML for non-owned/editorial playlists blocked by Dev Mode 403.
        if (hitForbidden && !playlist.isLikedCollection) {
            val embedRes = importFromUrl("https://open.spotify.com/playlist/${playlist.id}")
            if (embedRes.isSuccess) return@withContext embedRes
        }

        Result.failure(
            lastError ?: ImportException.PrivateOrUnavailable("No tracks found in Spotify playlist.")
        )
    }
}
