package dev.koda.data.importer

import android.os.Build
import dev.koda.core.model.AppUpdateInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URI
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

object GitHubReleaseParser {
    private val json = Json { ignoreUnknownKeys = true }
    private val unsafeTagChars = Regex("[^A-Za-z0-9._-]")

    fun isTrustedGitHubUrl(url: String): Boolean {
        val parsed = runCatching { URI(url.trim()) }.getOrNull() ?: return false
        if (!parsed.scheme.equals("https", ignoreCase = true)) return false
        val host = parsed.host?.lowercase() ?: return false
        return host == "github.com" || host.endsWith(".githubusercontent.com")
    }

    fun sanitizeVersionTag(tag: String): String {
        val cleaned = tag.trim()
            .replace(unsafeTagChars, "_")
            .replace(Regex("\\.{2,}"), "_")
            .trim('.', '_', '-')
            .take(48)
        return cleaned.ifEmpty { "latest" }
    }

    fun parseVersionParts(version: String): List<Int> {
        val cleaned = version.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
        return cleaned.split('.').mapNotNull { it.toIntOrNull() }
    }

    fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
        val remote = parseVersionParts(remoteTag)
        val current = parseVersionParts(currentVersion)
        if (remote.isEmpty() || current.isEmpty()) return false
        val maxLen = maxOf(remote.size, current.size)
        for (i in 0 until maxLen) {
            val r = remote.getOrElse(i) { 0 }
            val c = current.getOrElse(i) { 0 }
            if (r != c) return r > c
        }
        return false
    }

    private val knownAbiTokens = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")

    fun selectBestApkAsset(
        assets: List<JsonObject>,
        supportedAbis: List<String>
    ): JsonObject? {
        val apkAssets = assets.filter { obj ->
            val name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            name.endsWith(".apk", ignoreCase = true)
        }
        if (apkAssets.isEmpty()) return null

        for (abi in supportedAbis) {
            val token = abi.trim().lowercase()
            if (token.isEmpty()) continue
            val match = apkAssets.firstOrNull { obj ->
                val name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase()
                name.contains(token)
            }
            if (match != null) return match
        }

        return apkAssets.firstOrNull { obj ->
            val name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase()
            name.contains("universal") || knownAbiTokens.none { name.contains(it) }
        } ?: apkAssets.firstOrNull()
    }

    fun parseLatestRelease(
        rawJson: String,
        supportedAbis: List<String> = emptyList()
    ): AppUpdateInfo? {
        return try {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val tag = root["tag_name"]?.jsonPrimitive?.contentOrNull?.trim()
                ?.takeIf { it.isNotEmpty() } ?: return null
            val rawReleaseUrl = root["html_url"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val releaseUrl = if (isTrustedGitHubUrl(rawReleaseUrl)) {
                rawReleaseUrl
            } else {
                AppUpdateRepository.RELEASES_URL
            }
            val title = root["name"]?.jsonPrimitive?.contentOrNull?.trim()
                ?.takeIf { it.isNotEmpty() } ?: tag
            val body = root["body"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val assets = (root["assets"] as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
            val apkAsset = selectBestApkAsset(assets, supportedAbis)
            val rawApkUrl = apkAsset?.get("browser_download_url")?.jsonPrimitive?.contentOrNull?.trim()
            val apkUrl = rawApkUrl?.takeIf { isTrustedGitHubUrl(it) }
            val apkSize = apkAsset?.get("size")?.jsonPrimitive?.longOrNull ?: 0L

            AppUpdateInfo(
                versionTag = tag,
                title = title,
                changelog = body,
                releaseUrl = releaseUrl,
                apkDownloadUrl = apkUrl,
                apkSizeBytes = apkSize
            )
        } catch (_: Exception) {
            null
        }
    }
}

@Singleton
class AppUpdateRepository @Inject constructor(
    httpClient: OkHttpClient
) {
    private val client: OkHttpClient = httpClient.newBuilder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followSslRedirects(false)
        .build()

    suspend fun checkForUpdate(currentVersion: String): Result<AppUpdateInfo?> =
        withContext(Dispatchers.IO) {
            try {
                val req = Request.Builder()
                    .url(LATEST_RELEASE_API)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "KodaPlayer/$currentVersion")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.code == 404) {
                        return@withContext Result.success(null)
                    }
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(
                            IllegalStateException("GitHub returned HTTP ${resp.code}")
                        )
                    }
                    val info = GitHubReleaseParser.parseLatestRelease(
                        resp.body?.string().orEmpty(),
                        Build.SUPPORTED_ABIS.toList()
                    )
                    if (info != null && GitHubReleaseParser.isNewerVersion(info.versionTag, currentVersion)) {
                        Result.success(info)
                    } else {
                        Result.success(null)
                    }
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun downloadApk(
        url: String,
        destFile: File,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            if (!GitHubReleaseParser.isTrustedGitHubUrl(url)) {
                return@withContext Result.failure(IllegalArgumentException("Untrusted update URL"))
            }
            val canonicalDest = destFile.canonicalFile
            if (canonicalDest.parentFile?.name != "updates") {
                return@withContext Result.failure(SecurityException("Invalid update destination"))
            }
            canonicalDest.parentFile?.mkdirs()
            if (canonicalDest.exists()) canonicalDest.delete()

            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "KodaPlayer")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Download failed (HTTP ${resp.code})")
                    )
                }
                val finalUrl = resp.request.url.toString()
                if (!GitHubReleaseParser.isTrustedGitHubUrl(finalUrl)) {
                    return@withContext Result.failure(SecurityException("Untrusted redirect target"))
                }
                val body = resp.body ?: return@withContext Result.failure(IllegalStateException("Empty body"))
                val total = body.contentLength()
                if (total > MAX_APK_BYTES) {
                    return@withContext Result.failure(SecurityException("APK exceeds maximum allowed size"))
                }
                var copied = 0L
                body.byteStream().use { input ->
                    canonicalDest.outputStream().use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            copied += read
                            if (copied > MAX_APK_BYTES) {
                                output.close()
                                canonicalDest.delete()
                                return@withContext Result.failure(SecurityException("APK exceeds maximum allowed size"))
                            }
                            output.write(buffer, 0, read)
                            if (total > 0L) {
                                onProgress((copied.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
            }
            Result.success(canonicalDest)
        } catch (e: Exception) {
            runCatching { destFile.delete() }
            Result.failure(e)
        }
    }

    companion object {
        const val REPO_URL = "https://github.com/thedreamty/koda"
        const val RELEASES_URL = "https://github.com/thedreamty/koda/releases"
        const val LATEST_RELEASE_API = "https://api.github.com/repos/thedreamty/koda/releases/latest"
        private const val MAX_APK_BYTES = 150L * 1024 * 1024
    }
}
