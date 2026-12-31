package dev.koda.data.importer

import android.content.Context
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.koda.core.model.CustomTranslationProvider
import dev.koda.core.model.LyricsTranslationDisplayMode
import dev.koda.core.model.LyricsTranslationEngine
import dev.koda.data.library.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

object LyricsTranslationLanguages {
    val selectableTargets = listOf("auto", "ru", "en", "uk", "de", "fr", "es", "ja", "ko")
    val mlKitDownloadable = listOf("ru", "en", "uk", "de", "fr", "es", "it", "pt", "ja", "ko", "zh")
}

sealed interface LyricsTranslationResult {
    data class Success(
        val lines: List<String>,
        val targetLang: String,
        val fromCache: Boolean
    ) : LyricsTranslationResult

    data object AlreadyInTargetLanguage : LyricsTranslationResult
    data class ModelNotDownloaded(val missingLangCodes: List<String>) : LyricsTranslationResult
    data object MissingApiKey : LyricsTranslationResult
    data class Error(val message: String) : LyricsTranslationResult
}

object LyricsTranslationParsers {
    private val json = Json { ignoreUnknownKeys = true }
    private val codeFenceRegex = Regex("""^```(?:json)?\s*|\s*```$""", RegexOption.IGNORE_CASE)
    private val numberedLineRegex = Regex("""^(?:\[\d+\]|\d+[.)])\s*(.+)$""")

    fun isLikelySameLanguage(lines: List<String>, targetLang: String): Boolean {
        val code = targetLang.lowercase()
        var letters = 0
        var cyrillic = 0
        var kanaOrCjk = 0
        var hangul = 0
        for (line in lines) {
            for (ch in line) {
                if (!ch.isLetter()) continue
                letters++
                when (ch) {
                    in '\u0400'..'\u04FF' -> cyrillic++
                    in '\u3040'..'\u30FF', in '\u4E00'..'\u9FFF' -> kanaOrCjk++
                    in '\uAC00'..'\uD7AF', in '\u1100'..'\u11FF' -> hangul++
                }
            }
        }
        if (letters < 4) return false
        return when (code) {
            "ru", "uk" -> cyrillic.toFloat() / letters >= 0.60f
            "ja", "zh" -> kanaOrCjk.toFloat() / letters >= 0.45f
            "ko" -> hangul.toFloat() / letters >= 0.45f
            else -> false
        }
    }

    fun detectScriptFallbackLang(lines: List<String>): String {
        var letters = 0
        var cyrillic = 0
        var kana = 0
        var cjk = 0
        var hangul = 0
        for (line in lines) {
            for (ch in line) {
                if (!ch.isLetter()) continue
                letters++
                when (ch) {
                    in '\u0400'..'\u04FF' -> cyrillic++
                    in '\u3040'..'\u30FF' -> kana++
                    in '\u4E00'..'\u9FFF' -> cjk++
                    in '\uAC00'..'\uD7AF', in '\u1100'..'\u11FF' -> hangul++
                }
            }
        }
        if (letters == 0) return "en"
        return when {
            hangul.toFloat() / letters >= 0.25f -> "ko"
            kana.toFloat() / letters >= 0.15f -> "ja"
            cjk.toFloat() / letters >= 0.35f -> "zh"
            cyrillic.toFloat() / letters >= 0.35f -> "ru"
            else -> "en"
        }
    }

    fun deduplicateLines(lines: List<String>): Pair<List<String>, IntArray> {
        val unique = ArrayList<String>()
        val indexByNormalized = HashMap<String, Int>()
        val mapping = IntArray(lines.size) { -1 }
        lines.forEachIndexed { idx, raw ->
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) {
                mapping[idx] = -1
            } else {
                val key = trimmed.lowercase()
                val existingIdx = indexByNormalized[key]
                if (existingIdx != null) {
                    mapping[idx] = existingIdx
                } else {
                    val newIdx = unique.size
                    unique.add(trimmed)
                    indexByNormalized[key] = newIdx
                    mapping[idx] = newIdx
                }
            }
        }
        return unique to mapping
    }

    fun chunkUniqueLines(uniqueLines: List<String>, maxChars: Int = 2400): List<List<String>> {
        if (uniqueLines.isEmpty()) return emptyList()
        val chunks = ArrayList<List<String>>()
        var current = ArrayList<String>()
        var currentLen = 0
        for (line in uniqueLines) {
            val addLen = line.length + 6
            if (current.isNotEmpty() && currentLen + addLen > maxChars) {
                chunks.add(current)
                current = ArrayList()
                currentLen = 0
            }
            current.add(line)
            currentLen += addLen
        }
        if (current.isNotEmpty()) chunks.add(current)
        return chunks
    }

    fun parseGoogleTranslateResponse(rawJson: String): Pair<String?, String> {
        val root = json.parseToJsonElement(rawJson).jsonArray
        val sentences = root.getOrNull(0) as? JsonArray ?: return null to ""
        val sb = StringBuilder()
        for (item in sentences) {
            val pair = item as? JsonArray ?: continue
            val translated = pair.getOrNull(0)?.jsonPrimitive?.contentOrNull ?: continue
            sb.append(translated)
        }
        val detectedLang = root.getOrNull(2)?.jsonPrimitive?.contentOrNull
            ?.substringBefore('-')
            ?.lowercase()
            ?.takeIf { it.isNotBlank() }
        return detectedLang to sb.toString()
    }

    fun parseDeepLResponse(rawJson: String): List<String> {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val arr = root["translations"] as? JsonArray ?: return emptyList()
        return arr.mapNotNull { el ->
            (el as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull
        }
    }

    fun parseLlmLineTranslations(rawText: String, expectedCount: Int): List<String>? {
        if (rawText.isBlank() || expectedCount <= 0) return null
        val cleaned = rawText.trim().replace(codeFenceRegex, "").trim()

        val jsonParsed = runCatching {
            val start = cleaned.indexOf('[')
            val end = cleaned.lastIndexOf(']')
            if (start >= 0 && end > start) {
                val slice = cleaned.substring(start, end + 1)
                json.parseToJsonElement(slice).jsonArray.map { el ->
                    el.jsonPrimitive.contentOrNull.orEmpty().trim()
                }
            } else {
                null
            }
        }.getOrNull()
        if (jsonParsed != null && jsonParsed.size == expectedCount) {
            return jsonParsed
        }

        val lines = cleaned.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { line ->
                numberedLineRegex.matchEntire(line)?.groupValues?.getOrNull(1)?.trim() ?: line
            }
            .toList()
        return if (lines.size == expectedCount) lines else null
    }

    private val geminiExcludedKeywords = listOf(
        "embedding", "tts", "image", "audio", "veo", "imagen", "lyria",
        "robotics", "computer-use", "aqa", "learnlm", "transcribe"
    )
    private val geminiVersionRegex = Regex("""gemini-(\d+)(?:\.(\d+))?""", RegexOption.IGNORE_CASE)

    fun pickBestGeminiModel(rawModelsJson: String): String? {
        val root = runCatching { json.parseToJsonElement(rawModelsJson).jsonObject }.getOrNull() ?: return null
        val models = root["models"] as? JsonArray ?: return null
        var bestId: String? = null
        var bestScore = Int.MIN_VALUE

        for (el in models) {
            val obj = el as? JsonObject ?: continue
            val methods = (obj["supportedGenerationMethods"] as? JsonArray)
                ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                .orEmpty()
            if ("generateContent" !in methods) continue

            val rawName = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val id = rawName.removePrefix("models/").trim()
            val lower = id.lowercase()
            if (!lower.startsWith("gemini-")) continue
            if (geminiExcludedKeywords.any { it in lower }) continue

            var score = 0
            if ("flash-lite" in lower) score += 110
            else if ("flash" in lower) score += 100
            if ("preview" in lower || "-exp" in lower) score -= 12
            if ("latest" in lower) score += 5

            val vm = geminiVersionRegex.find(lower)
            if (vm != null) {
                val major = vm.groupValues[1].toIntOrNull() ?: 0
                val minor = vm.groupValues.getOrNull(2)?.toIntOrNull() ?: 0
                if (major == 2 && minor == 0) score -= 50
                score += major * 20 + minor * 2
            }

            if (score > bestScore) {
                bestScore = score
                bestId = id
            }
        }
        return bestId
    }
}

@Singleton
class LyricsTranslator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val httpClient: OkHttpClient,
    private val settingsRepository: SettingsRepository
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    @Volatile
    private var cachedGeminiModel: String? = null
    private val cacheDir: File by lazy {
        File(context.filesDir, "lyrics_translations").apply { mkdirs() }
    }

    fun resolveTargetLanguage(configured: String): String {
        val raw = if (configured.isBlank() || configured.equals("auto", ignoreCase = true)) {
            Locale.getDefault().language.lowercase()
        } else {
            configured.lowercase()
        }
        return when (raw.substringBefore('-')) {
            "ru", "en", "uk", "de", "fr", "es", "it", "pt", "ja", "ko", "zh" -> raw.substringBefore('-')
            else -> "en"
        }
    }

    suspend fun translateLyrics(
        trackUri: String,
        lines: List<String>,
        forceRefresh: Boolean = false
    ): LyricsTranslationResult = withContext(Dispatchers.IO) {
        if (lines.isEmpty()) return@withContext LyricsTranslationResult.Error("Empty lyrics")
        val settings = settingsRepository.settings.first()
        val targetLang = resolveTargetLanguage(settings.lyricsTranslationTargetLang)
        val engine = settings.lyricsTranslationEngine
        val provider = settings.customTranslationProvider

        if (LyricsTranslationParsers.isLikelySameLanguage(lines, targetLang)) {
            return@withContext LyricsTranslationResult.AlreadyInTargetLanguage
        }

        val (uniqueLines, mapping) = LyricsTranslationParsers.deduplicateLines(lines)
        if (uniqueLines.isEmpty()) {
            return@withContext LyricsTranslationResult.Error("Empty lyrics")
        }

        val cacheKey = sha1Hex(
            "$trackUri|$targetLang|${engine.name}|${provider.name}|${uniqueLines.joinToString("\n").hashCode()}"
        )
        val cacheFile = File(cacheDir, "$cacheKey.json")
        if (!forceRefresh && cacheFile.isFile) {
            val cached = runCatching {
                json.decodeFromString<List<String>>(cacheFile.readText(Charsets.UTF_8))
            }.getOrNull()
            if (cached != null && cached.size == lines.size) {
                return@withContext LyricsTranslationResult.Success(
                    lines = cached,
                    targetLang = targetLang,
                    fromCache = true
                )
            }
        }

        val result = when (engine) {
            LyricsTranslationEngine.ONLINE -> translateOnline(uniqueLines, targetLang)
            LyricsTranslationEngine.MLKIT -> translateMlKit(uniqueLines, targetLang)
            LyricsTranslationEngine.CUSTOM_API -> translateCustomApi(uniqueLines, targetLang, provider)
        }

        when (result) {
            is UniqueTranslationResult.Ok -> {
                val restored = List(lines.size) { idx ->
                    val uIdx = mapping[idx]
                    if (uIdx >= 0 && uIdx < result.translatedUnique.size) {
                        result.translatedUnique[uIdx]
                    } else {
                        ""
                    }
                }
                runCatching {
                    cacheFile.writeText(json.encodeToString(restored), Charsets.UTF_8)
                }
                LyricsTranslationResult.Success(
                    lines = restored,
                    targetLang = targetLang,
                    fromCache = false
                )
            }
            UniqueTranslationResult.AlreadySame -> LyricsTranslationResult.AlreadyInTargetLanguage
            is UniqueTranslationResult.MissingModels -> LyricsTranslationResult.ModelNotDownloaded(result.codes)
            UniqueTranslationResult.MissingKey -> LyricsTranslationResult.MissingApiKey
            is UniqueTranslationResult.Failed -> LyricsTranslationResult.Error(result.message)
        }
    }

    suspend fun getDownloadedMlKitModels(): Set<String> = withContext(Dispatchers.IO) {
        runCatching {
            val models = RemoteModelManager.getInstance()
                .getDownloadedModels(TranslateRemoteModel::class.java)
                .await()
            models.map { it.language.lowercase() }.toSet()
        }.getOrDefault(emptySet())
    }

    suspend fun downloadMlKitModel(langCode: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val mlLang = TranslateLanguage.fromLanguageTag(langCode.lowercase())
                ?: error("Unsupported language: $langCode")
            val model = TranslateRemoteModel.Builder(mlLang).build()
            val conditions = DownloadConditions.Builder().build()
            RemoteModelManager.getInstance().download(model, conditions).await()
            Unit
        }
    }

    suspend fun deleteMlKitModel(langCode: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val mlLang = TranslateLanguage.fromLanguageTag(langCode.lowercase())
                ?: error("Unsupported language: $langCode")
            val model = TranslateRemoteModel.Builder(mlLang).build()
            RemoteModelManager.getInstance().deleteDownloadedModel(model).await()
            Unit
        }
    }

    fun clearTranslationCache() {
        runCatching {
            cacheDir.listFiles()?.forEach { it.delete() }
        }
    }

    private sealed interface UniqueTranslationResult {
        data class Ok(val translatedUnique: List<String>) : UniqueTranslationResult
        data object AlreadySame : UniqueTranslationResult
        data class MissingModels(val codes: List<String>) : UniqueTranslationResult
        data object MissingKey : UniqueTranslationResult
        data class Failed(val message: String) : UniqueTranslationResult
    }

    private fun translateOnline(uniqueLines: List<String>, targetLang: String): UniqueTranslationResult {
        val separator = "\n§§§\n"
        val splitRegex = Regex("""\s*§§§\s*""")
        val chunks = LyricsTranslationParsers.chunkUniqueLines(uniqueLines, maxChars = 2200)
        val out = ArrayList<String>(uniqueLines.size)

        return try {
            var detectedFirst: String? = null
            for (chunk in chunks) {
                val payload = chunk.joinToString(separator)
                val body = FormBody.Builder()
                    .add("q", payload)
                    .build()
                val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=$targetLang&dt=t"
                val req = Request.Builder()
                    .url(url)
                    .post(body)
                    .header("User-Agent", KodaNewPipeDownloader.USER_AGENT)
                    .build()
                val respPair = httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        error("HTTP ${resp.code}")
                    }
                    val raw = resp.body?.string().orEmpty()
                    LyricsTranslationParsers.parseGoogleTranslateResponse(raw)
                }
                val (detected, translatedText) = respPair
                if (detectedFirst == null && detected != null) {
                    detectedFirst = detected
                    if (detectedFirst == targetLang) {
                        return UniqueTranslationResult.AlreadySame
                    }
                }
                val split = translatedText.split(splitRegex).map { it.trim() }
                if (split.size == chunk.size) {
                    out.addAll(split)
                } else {
                    // Fallback to line-by-line split if separator was altered.
                    val byLine = translatedText.lines().map { it.trim() }.filter { it.isNotEmpty() }
                    if (byLine.size == chunk.size) {
                        out.addAll(byLine)
                    } else {
                        for (single in chunk) {
                            out.add(translateSingleGoogleLine(single, targetLang))
                        }
                    }
                }
            }
            UniqueTranslationResult.Ok(out)
        } catch (primaryErr: Exception) {
            // Fallback to Lingva HTTPS endpoint for short/medium lyrics.
            try {
                val fallbackOut = ArrayList<String>(uniqueLines.size)
                for (chunk in LyricsTranslationParsers.chunkUniqueLines(uniqueLines, maxChars = 700)) {
                    val joined = chunk.joinToString(separator)
                    val encoded = URLEncoder.encode(joined, Charsets.UTF_8.name())
                    val req = Request.Builder()
                        .url("https://lingva.ml/api/v1/auto/$targetLang/$encoded")
                        .header("User-Agent", KodaNewPipeDownloader.USER_AGENT)
                        .build()
                    val translated = httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) error("HTTP ${resp.code}")
                        val root = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                        root["translation"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    }
                    val split = translated.split(splitRegex).map { it.trim() }
                    if (split.size == chunk.size) {
                        fallbackOut.addAll(split)
                    } else {
                        error("Unexpected translation format")
                    }
                }
                UniqueTranslationResult.Ok(fallbackOut)
            } catch (_: Exception) {
                UniqueTranslationResult.Failed(primaryErr.message ?: "Translation failed")
            }
        }
    }

    private fun translateSingleGoogleLine(line: String, targetLang: String): String {
        val body = FormBody.Builder().add("q", line).build()
        val req = Request.Builder()
            .url("https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=$targetLang&dt=t")
            .post(body)
            .header("User-Agent", KodaNewPipeDownloader.USER_AGENT)
            .build()
        return httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            LyricsTranslationParsers.parseGoogleTranslateResponse(resp.body?.string().orEmpty()).second.trim()
        }
    }

    private suspend fun translateMlKit(uniqueLines: List<String>, targetLang: String): UniqueTranslationResult {
        val tgtMl = TranslateLanguage.fromLanguageTag(targetLang)
            ?: return UniqueTranslationResult.Failed("Unsupported target language: $targetLang")

        val sample = uniqueLines.take(8).joinToString("\n").take(500)
        val identifiedRaw = runCatching {
            LanguageIdentification.getClient().identifyLanguage(sample).await()
        }.getOrNull()
        val srcCode = if (!identifiedRaw.isNullOrBlank() && identifiedRaw != "und") {
            identifiedRaw.substringBefore('-').lowercase()
        } else {
            LyricsTranslationParsers.detectScriptFallbackLang(uniqueLines)
        }
        val srcMl = TranslateLanguage.fromLanguageTag(srcCode) ?: TranslateLanguage.ENGLISH
        if (srcMl == tgtMl) {
            return UniqueTranslationResult.AlreadySame
        }

        val downloaded = getDownloadedMlKitModels()
        val missing = listOf(srcMl, tgtMl).distinct().filter { it !in downloaded }
        if (missing.isNotEmpty()) {
            return UniqueTranslationResult.MissingModels(missing)
        }

        val options = TranslatorOptions.Builder()
            .setSourceLanguage(srcMl)
            .setTargetLanguage(tgtMl)
            .build()
        val translator = Translation.getClient(options)
        return try {
            val out = ArrayList<String>(uniqueLines.size)
            for (line in uniqueLines) {
                out.add(translator.translate(line).await().trim())
            }
            UniqueTranslationResult.Ok(out)
        } catch (e: Exception) {
            UniqueTranslationResult.Failed(e.message ?: "ML Kit translation failed")
        } finally {
            runCatching { translator.close() }
        }
    }

    private suspend fun translateCustomApi(
        uniqueLines: List<String>,
        targetLang: String,
        provider: CustomTranslationProvider
    ): UniqueTranslationResult {
        val apiKey = settingsRepository.serviceAuth.first().translationApiKey.trim()
        if (apiKey.isEmpty()) return UniqueTranslationResult.MissingKey

        return try {
            when (provider) {
                CustomTranslationProvider.DEEPL -> translateDeepL(uniqueLines, targetLang, apiKey)
                CustomTranslationProvider.GEMINI -> translateGemini(uniqueLines, targetLang, apiKey)
                CustomTranslationProvider.OPENAI -> translateOpenAi(uniqueLines, targetLang, apiKey)
            }
        } catch (e: Exception) {
            UniqueTranslationResult.Failed(e.message ?: "API translation failed")
        }
    }

    private fun translateDeepL(
        uniqueLines: List<String>,
        targetLang: String,
        apiKey: String
    ): UniqueTranslationResult {
        val endpoint = if (apiKey.endsWith(":fx")) {
            "https://api-free.deepl.com/v2/translate"
        } else {
            "https://api.deepl.com/v2/translate"
        }
        val deeplLang = when (targetLang.lowercase()) {
            "en" -> "EN"
            "pt" -> "PT-BR"
            else -> targetLang.uppercase()
        }
        val out = ArrayList<String>(uniqueLines.size)
        for (chunk in LyricsTranslationParsers.chunkUniqueLines(uniqueLines, maxChars = 4000)) {
            val payload = buildJsonObject {
                put("text", buildJsonArray { chunk.forEach { add(JsonPrimitive(it)) } })
                put("target_lang", deeplLang)
            }.toString()
            val req = Request.Builder()
                .url(endpoint)
                .header("Authorization", "DeepL-Auth-Key $apiKey")
                .post(payload.toRequestBody(jsonMediaType))
                .build()
            val parsed = httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("DeepL HTTP ${resp.code}")
                LyricsTranslationParsers.parseDeepLResponse(resp.body?.string().orEmpty())
            }
            if (parsed.size != chunk.size) error("DeepL returned ${parsed.size} lines, expected ${chunk.size}")
            out.addAll(parsed)
        }
        return UniqueTranslationResult.Ok(out)
    }

    private fun buildLlmPrompt(lines: List<String>, targetLang: String): String {
        val langName = Locale.forLanguageTag(targetLang).getDisplayLanguage(Locale.ENGLISH)
            .ifBlank { targetLang }
        val encoded = json.encodeToString(lines)
        return "Translate each song lyric line into natural $langName. " +
            "Return ONLY a valid JSON array of exactly ${lines.size} strings, preserving line order. " +
            "Do not add explanations.\n$encoded"
    }

    private fun discoverGeminiModel(encodedKey: String): String? {
        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models?key=$encodedKey")
            .get()
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                LyricsTranslationParsers.pickBestGeminiModel(resp.body?.string().orEmpty())
            }
        }.getOrNull()
    }

    private fun extractGeminiErrorMessage(rawBody: String, code: Int): String {
        val msg = runCatching {
            json.parseToJsonElement(rawBody).jsonObject["error"]?.jsonObject
                ?.get("message")?.jsonPrimitive?.contentOrNull?.trim()
        }.getOrNull()
        return if (!msg.isNullOrBlank()) "Gemini ($code): $msg" else "Gemini HTTP $code"
    }

    private fun callGeminiGenerateContent(
        modelId: String,
        encodedKey: String,
        payload: String
    ): Pair<Int, String> {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent?key=$encodedKey"
        val req = Request.Builder()
            .url(url)
            .post(payload.toRequestBody(jsonMediaType))
            .build()
        return httpClient.newCall(req).execute().use { resp ->
            resp.code to resp.body?.string().orEmpty()
        }
    }

    private fun translateGemini(
        uniqueLines: List<String>,
        targetLang: String,
        apiKey: String
    ): UniqueTranslationResult {
        val out = ArrayList<String>(uniqueLines.size)
        val encodedKey = URLEncoder.encode(apiKey, Charsets.UTF_8.name())
        val baseCandidates = buildList {
            cachedGeminiModel?.let { add(it) }
            add("gemini-2.5-flash-lite")
            add("gemini-2.5-flash")
            add("gemini-flash-latest")
        }.distinct()

        for (chunk in LyricsTranslationParsers.chunkUniqueLines(uniqueLines, maxChars = 3200)) {
            val prompt = buildLlmPrompt(chunk, targetLang)
            val payload = buildJsonObject {
                put(
                    "contents",
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                put(
                                    "parts",
                                    buildJsonArray {
                                        add(buildJsonObject { put("text", prompt) })
                                    }
                                )
                            }
                        )
                    }
                )
            }.toString()

            val tried = HashSet<String>()
            var lastCode = 0
            var lastBody = ""
            var responseBody: String? = null

            for (modelId in baseCandidates) {
                tried.add(modelId)
                val (code, body) = callGeminiGenerateContent(modelId, encodedKey, payload)
                if (code in 200..299) {
                    cachedGeminiModel = modelId
                    responseBody = body
                    break
                }
                lastCode = code
                lastBody = body
                if (code != 404) {
                    error(extractGeminiErrorMessage(body, code))
                }
            }

            if (responseBody == null) {
                val discovered = discoverGeminiModel(encodedKey)?.takeIf { it !in tried }
                if (discovered != null) {
                    val (code, body) = callGeminiGenerateContent(discovered, encodedKey, payload)
                    if (code in 200..299) {
                        cachedGeminiModel = discovered
                        responseBody = body
                    } else {
                        lastCode = code
                        lastBody = body
                    }
                }
            }

            if (responseBody == null) {
                error(extractGeminiErrorMessage(lastBody, lastCode))
            }

            val root = json.parseToJsonElement(responseBody).jsonObject
            val text = root["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("content")?.jsonObject
                ?.get("parts")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("text")?.jsonPrimitive?.contentOrNull.orEmpty()
            val parsed = LyricsTranslationParsers.parseLlmLineTranslations(text, chunk.size)
                ?: error("Could not parse Gemini response")
            out.addAll(parsed)
        }
        return UniqueTranslationResult.Ok(out)
    }

    private fun translateOpenAi(
        uniqueLines: List<String>,
        targetLang: String,
        apiKey: String
    ): UniqueTranslationResult {
        val out = ArrayList<String>(uniqueLines.size)
        for (chunk in LyricsTranslationParsers.chunkUniqueLines(uniqueLines, maxChars = 3200)) {
            val prompt = buildLlmPrompt(chunk, targetLang)
            val payload = buildJsonObject {
                put("model", "gpt-4o-mini")
                put("temperature", 0.2)
                put(
                    "messages",
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                put("role", "user")
                                put("content", prompt)
                            }
                        )
                    }
                )
            }.toString()
            val req = Request.Builder()
                .url("https://api.openai.com/v1/chat/completions")
                .header("Authorization", "Bearer $apiKey")
                .post(payload.toRequestBody(jsonMediaType))
                .build()
            val text = httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("OpenAI HTTP ${resp.code}")
                val root = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                root["choices"]?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("message")?.jsonObject
                    ?.get("content")?.jsonPrimitive?.contentOrNull.orEmpty()
            }
            val parsed = LyricsTranslationParsers.parseLlmLineTranslations(text, chunk.size)
                ?: error("Could not parse OpenAI response")
            out.addAll(parsed)
        }
        return UniqueTranslationResult.Ok(out)
    }

    private fun sha1Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
