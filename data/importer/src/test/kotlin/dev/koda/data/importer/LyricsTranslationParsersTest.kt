package dev.koda.data.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsTranslationParsersTest {
    @Test
    fun parsesGoogleTranslateJsonAndDetectedLanguage() {
        val raw = """
            [
              [
                ["Привет мир\n§§§\n", "Hello world\n§§§\n", null, null, 1],
                ["Как дела", "How are you", null, null, 1]
              ],
              null,
              "en"
            ]
        """.trimIndent()
        val (lang, text) = LyricsTranslationParsers.parseGoogleTranslateResponse(raw)
        assertEquals("en", lang)
        assertEquals("Привет мир\n§§§\nКак дела", text)
    }

    @Test
    fun deduplicatesAndChunksLines() {
        val input = listOf("Hello", "", "World", "hello", "Again")
        val (unique, mapping) = LyricsTranslationParsers.deduplicateLines(input)
        assertEquals(listOf("Hello", "World", "Again"), unique)
        assertEquals(listOf(0, -1, 1, 0, 2), mapping.toList())

        val chunks = LyricsTranslationParsers.chunkUniqueLines(
            listOf("a".repeat(20), "b".repeat(20), "c".repeat(20)),
            maxChars = 55
        )
        assertEquals(2, chunks.size)
        assertEquals(2, chunks[0].size)
        assertEquals(1, chunks[1].size)
    }

    @Test
    fun parsesDeepLAndLlmResponses() {
        val deepl = """{"translations":[{"text":"Привет"},{"text":"Пока"}]}"""
        assertEquals(listOf("Привет", "Пока"), LyricsTranslationParsers.parseDeepLResponse(deepl))

        val fencedJson = """
            ```json
            ["Первая строка", "Вторая строка"]
            ```
        """.trimIndent()
        assertEquals(
            listOf("Первая строка", "Вторая строка"),
            LyricsTranslationParsers.parseLlmLineTranslations(fencedJson, 2)
        )

        val numbered = "1. Первая\n2. Вторая"
        assertEquals(
            listOf("Первая", "Вторая"),
            LyricsTranslationParsers.parseLlmLineTranslations(numbered, 2)
        )
    }

    @Test
    fun detectsSameLanguageByScript() {
        assertTrue(
            LyricsTranslationParsers.isLikelySameLanguage(
                listOf("Ночь за окном горит огнём", "И ветер шепчет тихо"),
                "ru"
            )
        )
        assertFalse(
            LyricsTranslationParsers.isLikelySameLanguage(
                listOf("City lights fade into soft rose glass", "Echoes on paper drift right past"),
                "ru"
            )
        )
        assertFalse(
            LyricsTranslationParsers.isLikelySameLanguage(
                listOf("Guten Morgen Welt", "Wir tanzen in der Nacht"),
                "en"
            )
        )
    }

    @Test
    fun picksBestAvailableGeminiFlashModel() {
        val raw = """
            {
              "models": [
                {"name": "models/text-embedding-004", "supportedGenerationMethods": ["embedContent"]},
                {"name": "models/gemini-2.0-flash", "supportedGenerationMethods": ["generateContent"]},
                {"name": "models/gemini-2.5-flash-image-preview", "supportedGenerationMethods": ["generateContent"]},
                {"name": "models/gemini-2.5-flash-preview-tts", "supportedGenerationMethods": ["generateContent"]},
                {"name": "models/gemini-2.5-flash", "supportedGenerationMethods": ["generateContent"]},
                {"name": "models/gemini-3.5-flash-lite", "supportedGenerationMethods": ["generateContent"]},
                {"name": "models/gemini-3.5-pro", "supportedGenerationMethods": ["generateContent"]}
              ]
            }
        """.trimIndent()
        assertEquals("gemini-3.5-flash-lite", LyricsTranslationParsers.pickBestGeminiModel(raw))
    }
}
