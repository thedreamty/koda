package dev.koda.data.library

object AudioMetadataSanitizer {
    private val siteTagRegex = Regex(
        """[\[\(\{]?\s*(?:https?://)?(?:www\.)?[a-z0-9][a-z0-9-]*\.(?:ru|com|net|org|su|cc|me|pro|fm|mp3|club|top|xyz|info)\s*[\]\)\}]?""",
        RegexOption.IGNORE_CASE
    )
    private val dupSuffixRegex = Regex("""\s*\((\d+)\)\s*$""")
    private val audioExtRegex = Regex(
        """\.(?:mp3|m4a|flac|ogg|opus|wav|aac|webm|alac|aiff|wma)$""",
        RegexOption.IGNORE_CASE
    )
    private val spacesRegex = Regex("""\s+""")
    private val unknownArtistValues = setOf(
        "<unknown>", "unknown", "unknown artist", "неизвестный исполнитель", "неизвестен", "various artists"
    )
    private val primaryArtistSplitRegex = Regex("""\s*(?:,|&|\s+feat\.?\s+|\s+ft\.?\s+|\s+x\s+)\s*""", RegexOption.IGNORE_CASE)
    private val multiArtistSplitRegex = Regex(
        """\s*(?:,|;|/|&)\s*|\s+(?:feat\.?|ft\.?|featuring|[x×])\s+""",
        RegexOption.IGNORE_CASE
    )

    private fun isCollisionNumber(digits: String, allowReplaceToken: Boolean): Boolean {
        val n = digits.toIntOrNull() ?: return false
        if (n in 1..99) return true
        // Legacy replaceTrackAudio appended (% 100_000L); avoid matching years 1900..2099.
        if (allowReplaceToken && digits.length >= 4 && n > 2100) return true
        return false
    }

    private fun fileStem(nameOrPath: String?): String =
        nameOrPath?.substringAfterLast('/')?.replace(audioExtRegex, "")?.trim().orEmpty()

    fun hasCopySuffix(nameOrPath: String?): Boolean {
        val stem = fileStem(nameOrPath)
        val digits = dupSuffixRegex.find(stem)?.groupValues?.getOrNull(1) ?: return false
        return isCollisionNumber(digits, allowReplaceToken = false)
    }

    fun stripDuplicateCopySuffix(text: String, filePath: String? = null): String {
        val trimmed = text.trim()
        val match = dupSuffixRegex.find(trimmed) ?: return trimmed
        val digits = match.groupValues.getOrNull(1) ?: return trimmed
        val fileDigits = dupSuffixRegex.find(fileStem(filePath))?.groupValues?.getOrNull(1)
        val shouldStrip = if (fileDigits != null && fileDigits == digits) {
            isCollisionNumber(digits, allowReplaceToken = true)
        } else {
            isCollisionNumber(digits, allowReplaceToken = false)
        }
        return if (shouldStrip) {
            cleanText(trimmed.removeRange(match.range))
        } else {
            trimmed
        }
    }

    fun canonicalFileBaseName(displayName: String): String {
        var stem = fileStem(displayName)
        val match = dupSuffixRegex.find(stem)
        val digits = match?.groupValues?.getOrNull(1)
        if (match != null && digits != null && isCollisionNumber(digits, allowReplaceToken = true)) {
            stem = stem.removeRange(match.range).trim()
        }
        return stem.lowercase().replace(spacesRegex, " ").trim()
    }

    fun cleanText(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return raw
            .replace(siteTagRegex, " ")
            .replace(spacesRegex, " ")
            .trim()
            .trim('-', '–', '|', '_')
            .trim()
    }

    fun sanitizeTrackFields(
        rawTitle: String?,
        rawArtist: String?,
        fileName: String?
    ): Pair<String, String> {
        var title = cleanText(rawTitle)
        var artist = cleanText(rawArtist)
        if (artist.lowercase() in unknownArtistValues) {
            artist = ""
        }

        val rawFileStem = fileStem(fileName)
        val fileDupMatch = dupSuffixRegex.find(rawFileStem)
        val fileDupDigits = fileDupMatch?.groupValues?.getOrNull(1)
        val fileHasCollisionSuffix = fileDupDigits != null &&
            isCollisionNumber(fileDupDigits, allowReplaceToken = true)

        if (fileHasCollisionSuffix) {
            val titleDupMatch = dupSuffixRegex.find(title)
            if (titleDupMatch != null && titleDupMatch.groupValues.getOrNull(1) == fileDupDigits) {
                title = cleanText(title.removeRange(titleDupMatch.range))
            }
        }

        val cleanedFileBase = (if (fileHasCollisionSuffix && fileDupMatch != null) {
            rawFileStem.removeRange(fileDupMatch.range)
        } else {
            rawFileStem
        }).let(::cleanText)

        if (title.isEmpty() || title.lowercase() in unknownArtistValues) {
            title = cleanedFileBase
        }

        if (artist.isEmpty()) {
            val fromTitle = splitArtistTitle(title)
            if (fromTitle != null) {
                artist = fromTitle.first
                title = fromTitle.second
            } else {
                val fromFile = splitArtistTitle(cleanedFileBase)
                if (fromFile != null) {
                    artist = fromFile.first
                    title = fromFile.second
                }
            }
        }

        val finalTitle = title.ifBlank { "Unknown" }
        val finalArtist = artist.ifBlank { "Unknown artist" }
        return finalTitle to finalArtist
    }

    fun primaryArtistName(artist: String): String {
        val cleaned = cleanText(artist)
        if (cleaned.isEmpty() || cleaned.lowercase() in unknownArtistValues) return ""
        return cleaned.split(primaryArtistSplitRegex)
            .firstOrNull { it.isNotBlank() }
            ?.trim()
            .orEmpty()
    }

    fun splitArtists(artist: String): List<String> {
        val cleaned = cleanText(artist)
        if (cleaned.isEmpty() || cleaned.lowercase() in unknownArtistValues) return emptyList()
        val seen = HashSet<String>()
        return cleaned.split(multiArtistSplitRegex)
            .map { it.trim() }
            .filter { it.isNotEmpty() && it.lowercase() !in unknownArtistValues && seen.add(it.lowercase()) }
    }

    private fun splitArtistTitle(text: String): Pair<String, String>? {
        for (sep in listOf(" - ", " – ")) {
            val idx = text.indexOf(sep)
            if (idx > 0 && idx + sep.length < text.length) {
                val left = cleanText(text.substring(0, idx))
                val right = cleanText(text.substring(idx + sep.length))
                if (left.isNotEmpty() && right.isNotEmpty()) {
                    return left to right
                }
            }
        }
        return null
    }
}
