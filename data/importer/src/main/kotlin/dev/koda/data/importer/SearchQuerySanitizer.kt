package dev.koda.data.importer

import java.text.Normalizer

object SearchQuerySanitizer {
    private val artistSplitRegex = Regex("""\s*(?:,|;|&|\s/\s|\b(?:feat\.?|ft\.?|featuring)\b|\s+x\s+)\s*""", RegexOption.IGNORE_CASE)
    private val edgePunctRegex = Regex("""^[\s._\-–—"'`!?*#<>]+|[\s._\-–—"'`!?*#<>]+$""")
    private val prodByRegex = Regex("""(?:\s*[-–—]\s*|\s*[\(\[])\s*prod\.?\s*by\b[^\)\]]*[\)\]]?""", RegexOption.IGNORE_CASE)
    private val featBracketRegex = Regex("""[\(\[]\s*(?:feat\.?|ft\.?|featuring)\b[^\)\]]*[\)\]]""", RegexOption.IGNORE_CASE)
    private val featTailRegex = Regex("""\s+(?:feat\.?|ft\.?|featuring)\s+.*$""", RegexOption.IGNORE_CASE)
    private val allBracketsRegex = Regex("""[\(\[][^\)\]]*[\)\]]""")
    private val trailingEmoticonRegex = Regex("""(?:\s*[!?<>_~^=*:;ᐸ]+|[!?()<>_~^=*:;ᐸ]{2,})+\s*$""")
    private val trailingVariantDashRegex = Regex("""\s+[-–—]\s+(?:instrumental|минус|karaoke|radio edit|airplay edit|original mix|tribute version|funk remix|remix|extended|acoustic).*$""", RegexOption.IGNORE_CASE)
    private val spacesRegex = Regex("""\s+""")
    private val combiningMarksRegex = Regex("""\p{InCombiningDiacriticalMarks}+""")
    private val stuckSuffixRegex = Regex("""([a-z]{3,})(extended|remix|version|acoustic|instrumental|edit|mix)$""", RegexOption.IGNORE_CASE)
    private val nonAlnumRegex = Regex("""[^\p{L}\p{N}]""")

    private const val PLACEHOLDER_SHORT_I_LOWER = "\uE001"
    private const val PLACEHOLDER_SHORT_I_UPPER = "\uE002"

    fun unescapeHtml(raw: String): String {
        if (!raw.contains('&')) return raw
        return raw
            .replace("&lt;", "<", ignoreCase = true)
            .replace("&gt;", ">", ignoreCase = true)
            .replace("&amp;", "&", ignoreCase = true)
            .replace("&quot;", "\"", ignoreCase = true)
            .replace("&#39;", "'")
            .replace("&#x27;", "'", ignoreCase = true)
            .replace("&nbsp;", " ", ignoreCase = true)
    }

    fun foldDiacriticsAndHomoglyphs(raw: String): String {
        val unescaped = unescapeHtml(raw)
        val preFolded = unescaped
            .replace('ø', 'o').replace('Ø', 'O')
            .replace('ł', 'l').replace('Ł', 'L')
            .replace('ß', 's')
            .replace("æ", "ae").replace("Æ", "AE")
            .replace("œ", "oe").replace("Œ", "OE")
            .replace('ё', 'е').replace('Ё', 'Е')
            .replace('_', ' ')
            .replace('й', PLACEHOLDER_SHORT_I_LOWER[0])
            .replace('Й', PLACEHOLDER_SHORT_I_UPPER[0])

        val nfd = Normalizer.normalize(preFolded, Normalizer.Form.NFD)
        val stripped = combiningMarksRegex.replace(nfd, "")
            .replace(PLACEHOLDER_SHORT_I_LOWER[0], 'й')
            .replace(PLACEHOLDER_SHORT_I_UPPER[0], 'Й')

        return fixCyrillicLookalikesInLatinWords(stripped)
    }

    private fun fixCyrillicLookalikesInLatinWords(text: String): String {
        val chars = text.toCharArray()
        for (i in chars.indices) {
            val mapped = when (chars[i]) {
                'а' -> 'a'; 'А' -> 'A'
                'е' -> 'e'; 'Е' -> 'E'
                'о' -> 'o'; 'О' -> 'O'
                'р' -> 'p'; 'Р' -> 'P'
                'с' -> 'c'; 'С' -> 'C'
                'х' -> 'x'; 'Х' -> 'X'
                else -> continue
            }
            val leftLatin = i > 0 && isAsciiLetter(chars[i - 1])
            val rightLatin = i < chars.lastIndex && isAsciiLetter(chars[i + 1])
            if (leftLatin || rightLatin) {
                chars[i] = mapped
            }
        }
        return String(chars)
    }

    private fun isAsciiLetter(c: Char): Boolean = (c in 'a'..'z') || (c in 'A'..'Z')

    fun splitArtists(rawArtist: String): List<String> {
        val cleaned = unescapeHtml(rawArtist).trim()
        if (cleaned.isEmpty()) return emptyList()
        return artistSplitRegex.split(cleaned)
            .map { part ->
                foldDiacriticsAndHomoglyphs(part)
                    .replace(edgePunctRegex, "")
                    .replace(spacesRegex, " ")
                    .trim()
            }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
    }

    fun cleanTitle(rawTitle: String): String {
        val folded = foldDiacriticsAndHomoglyphs(rawTitle)
            .replace(prodByRegex, " ")
            .replace(featBracketRegex, " ")
            .replace(featTailRegex, " ")
            .replace(trailingEmoticonRegex, " ")
            .replace(spacesRegex, " ")
            .trim()
        return folded.ifEmpty { foldDiacriticsAndHomoglyphs(rawTitle).replace(spacesRegex, " ").trim() }
    }

    fun coreTitle(rawTitle: String): String {
        val cleaned = cleanTitle(rawTitle)
        val noBrackets = cleaned
            .replace(allBracketsRegex, " ")
            .replace(trailingVariantDashRegex, " ")
            .replace(trailingEmoticonRegex, " ")
            .replace(spacesRegex, " ")
            .trim()
        return noBrackets.ifEmpty { cleaned }
    }

    fun compactAlnum(raw: String): String {
        val folded = foldDiacriticsAndHomoglyphs(raw).lowercase()
        return nonAlnumRegex.replace(folded, "")
    }

    fun hasLatin(text: String): Boolean = text.any { isAsciiLetter(it) }

    fun hasCyrillic(text: String): Boolean = text.any { it in '\u0400'..'\u04FF' }

    fun transliterateLatToRu(text: String): String {
        var s = foldDiacriticsAndHomoglyphs(text).lowercase()
        val digraphs = listOf(
            "shch" to "щ", "sch" to "щ", "yo" to "е", "zh" to "ж",
            "kh" to "х", "ts" to "ц", "ch" to "ч", "sh" to "ш",
            "yu" to "ю", "ya" to "я", "ye" to "е", "ey" to "ей",
            "iy" to "ий", "yy" to "ый", "ay" to "ай", "oy" to "ой"
        )
        for ((lat, ru) in digraphs) s = s.replace(lat, ru)
        val sb = StringBuilder(s.length)
        for (c in s) {
            sb.append(
                when (c) {
                    'a' -> "а"; 'b' -> "б"; 'c' -> "к"; 'd' -> "д"
                    'e' -> "е"; 'f' -> "ф"; 'g' -> "г"; 'h' -> "х"
                    'i' -> "и"; 'j' -> "дж"; 'k' -> "к"; 'l' -> "л"
                    'm' -> "м"; 'n' -> "н"; 'o' -> "о"; 'p' -> "п"
                    'q' -> "к"; 'r' -> "р"; 's' -> "с"; 't' -> "т"
                    'u' -> "у"; 'v' -> "в"; 'w' -> "в"; 'x' -> "кс"
                    'y' -> "и"; 'z' -> "з"
                    else -> c.toString()
                }
            )
        }
        return sb.toString()
    }

    fun transliterateRuToLat(text: String): String {
        val s = foldDiacriticsAndHomoglyphs(text).lowercase()
        val sb = StringBuilder(s.length * 2)
        for (c in s) {
            sb.append(
                when (c) {
                    'а' -> "a"; 'б' -> "b"; 'в' -> "v"; 'г' -> "g"; 'д' -> "d"
                    'е' -> "e"; 'ж' -> "zh"; 'з' -> "z"; 'и' -> "i"; 'й' -> "y"
                    'к' -> "k"; 'л' -> "l"; 'м' -> "m"; 'н' -> "n"; 'о' -> "o"
                    'п' -> "p"; 'р' -> "r"; 'с' -> "s"; 'т' -> "t"; 'у' -> "u"
                    'ф' -> "f"; 'х' -> "kh"; 'ц' -> "ts"; 'ч' -> "ch"; 'ш' -> "sh"
                    'щ' -> "shch"; 'ъ' -> ""; 'ы' -> "y"; 'ь' -> ""; 'э' -> "e"
                    'ю' -> "yu"; 'я' -> "ya"
                    else -> c.toString()
                }
            )
        }
        return sb.toString()
    }

    fun buildQueryCascade(title: String, artist: String): List<String> {
        val artists = splitArtists(artist)
        val primary = artists.firstOrNull().orEmpty()
        val cleanT = cleanTitle(title)
        val coreT = coreTitle(title)
        val strippedCleanT = cleanT.replace(Regex("""[!?()\[\]{}"'«»ᐸ]+"""), " ").replace(spacesRegex, " ").trim()
        val queries = LinkedHashSet<String>()

        fun addIfValid(q: String) {
            val normalized = q.replace(spacesRegex, " ").trim()
            if (normalized.isNotEmpty()) queries.add(normalized)
        }

        addIfValid("$primary ${coreT.ifEmpty { cleanT }}")
        if (!strippedCleanT.equals(coreT, ignoreCase = true)) {
            addIfValid("$primary $strippedCleanT")
        }
        if (artists.size >= 2) {
            addIfValid("${artists[1]} $coreT")
        }
        val canTranslitPrimaryToRu = primary.length >= 4 &&
            hasLatin(primary) &&
            hasCyrillic(coreT) &&
            primary.any { it.lowercaseChar() in "aeiouy" } &&
            primary.none { it == '.' || it.isDigit() }
        if (canTranslitPrimaryToRu) {
            addIfValid("${transliterateLatToRu(primary)} $coreT")
        }
        if (primary.length >= 3 && hasCyrillic(primary) && hasLatin(coreT)) {
            addIfValid("${transliterateRuToLat(primary)} $coreT")
        }
        val splitSuffix = stuckSuffixRegex.replace(coreT) { m -> "${m.groupValues[1]} ${m.groupValues[2]}" }
        if (!splitSuffix.equals(coreT, ignoreCase = true)) {
            addIfValid("$primary $splitSuffix")
        }
        return queries.take(4)
    }
}
