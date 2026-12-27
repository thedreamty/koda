package dev.koda.data.importer

import dev.koda.core.model.ImportService
import dev.koda.core.model.ImportedPlaylistDraft
import dev.koda.core.model.ImportedTrackDraft
import dev.koda.core.model.PlaylistEntry
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

object LocalPlaylistFileParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(
        fileName: String,
        content: String
    ): Result<ImportedPlaylistDraft> {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val defaultTitle = fileName.substringBeforeLast('.').ifBlank { "Imported playlist" }
        return when (ext) {
            "m3u", "m3u8" -> parseM3u(content, defaultTitle)
            "txt", "text" -> parsePlainTextList(content, defaultTitle)
            "csv" -> {
                val csvResult = parseCsv(content, defaultTitle)
                if (csvResult.isSuccess) {
                    csvResult
                } else {
                    val hasTrackSeparators = content.lineSequence().any {
                        it.contains(" - ") || it.contains(" – ")
                    }
                    if (hasTrackSeparators) {
                        parsePlainTextList(content, defaultTitle).recoverCatching {
                            throw csvResult.exceptionOrNull()!!
                        }
                    } else {
                        csvResult
                    }
                }
            }
            "json" -> parseJson(content, defaultTitle)
            else -> {
                when {
                    content.trimStart().startsWith("#EXTM3U") -> parseM3u(content, defaultTitle)
                    content.trimStart().startsWith("{") || content.trimStart().startsWith("[") ->
                        parseJson(content, defaultTitle)
                    else -> {
                        val csvResult = parseCsv(content, defaultTitle)
                        if (csvResult.isSuccess) csvResult
                        else parsePlainTextList(content, defaultTitle)
                    }
                }
            }
        }
    }

    fun parsePlainTextList(content: String, defaultTitle: String = "Imported list"): Result<ImportedPlaylistDraft> {
        val numberPrefix = Regex("""^\s*\d+[\.\)\-]\s*""")
        val tracks = content.removePrefix("\uFEFF").lineSequence()
            .map { it.trim().replace(numberPrefix, "") }
            .filter { it.isNotEmpty() }
            .mapNotNull { line ->
                val separators = listOf(" - ", " – ", " — ", "\t", ": ")
                var artist = ""
                var title = line
                for (sep in separators) {
                    val idx = line.indexOf(sep)
                    if (idx > 0 && idx + sep.length < line.length) {
                        artist = line.substring(0, idx).trim()
                        title = line.substring(idx + sep.length).trim()
                        break
                    }
                }
                if (title.isEmpty()) null
                else ImportedTrackDraft(title = title, artist = artist)
            }
            .toList()

        return if (tracks.isEmpty()) {
            Result.failure(ImportException.UnsupportedFormat("No tracks found in text list."))
        } else {
            Result.success(
                ImportedPlaylistDraft(
                    name = defaultTitle,
                    service = ImportService.CSV_FILE,
                    tracks = tracks
                )
            )
        }
    }

    fun parseM3u(content: String, defaultTitle: String): Result<ImportedPlaylistDraft> {
        val lines = content.removePrefix("\uFEFF").lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()

        val tracks = mutableListOf<ImportedTrackDraft>()
        var playlistName = defaultTitle
        var pendingTitle: String? = null
        var pendingArtist: String? = null
        var pendingDurationMs: Long? = null

        for (line in lines) {
            when {
                line.startsWith("#PLAYLIST:", ignoreCase = true) -> {
                    val name = line.substringAfter(':').trim()
                    if (name.isNotEmpty()) playlistName = name
                }
                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    val payload = line.substringAfter(':')
                    val commaIdx = payload.indexOf(',')
                    val durationSec = if (commaIdx >= 0) {
                        payload.substring(0, commaIdx).trim().toLongOrNull()
                    } else null
                    pendingDurationMs = durationSec?.takeIf { it > 0L }?.let { it * 1_000L }
                    val label = if (commaIdx >= 0) payload.substring(commaIdx + 1).trim() else ""
                    val sepIdx = label.indexOf(" - ")
                    if (sepIdx > 0) {
                        pendingArtist = label.substring(0, sepIdx).trim()
                        pendingTitle = label.substring(sepIdx + 3).trim()
                    } else {
                        pendingArtist = ""
                        pendingTitle = label
                    }
                }
                line.startsWith("#") -> Unit
                else -> {
                    val fallbackName = line.substringAfterLast('/')
                        .substringAfterLast('\\')
                        .substringBeforeLast('.')
                        .trim()
                    val title = pendingTitle?.takeIf { it.isNotEmpty() } ?: fallbackName
                    if (title.isNotEmpty()) {
                        tracks.add(
                            ImportedTrackDraft(
                                title = title,
                                artist = pendingArtist.orEmpty(),
                                durationMs = pendingDurationMs
                            )
                        )
                    }
                    pendingTitle = null
                    pendingArtist = null
                    pendingDurationMs = null
                }
            }
        }

        return if (tracks.isEmpty()) {
            Result.failure(ImportException.UnsupportedFormat("No tracks found in M3U file."))
        } else {
            Result.success(
                ImportedPlaylistDraft(
                    name = playlistName,
                    service = ImportService.M3U_FILE,
                    tracks = tracks
                )
            )
        }
    }

    fun parseCsv(content: String, defaultTitle: String): Result<ImportedPlaylistDraft> {
        val cleaned = content.removePrefix("\uFEFF")
        val delimiter = detectCsvDelimiter(cleaned)
        val rows = parseCsvRows(cleaned, delimiter)
        if (rows.size < 2) {
            return Result.failure(ImportException.UnsupportedFormat("CSV file has no track rows."))
        }
        val headers = rows.first().map { it.trim().lowercase() }
        val titleCol = headers.indexOfFirst {
            it == "track name" || it == "title" || it == "track" || it == "name" ||
                it == "song" || it == "song name" || it == "название" || it == "трек" || it == "песня"
        }
        val artistCol = headers.indexOfFirst {
            it == "artist name(s)" || it == "artist names" || it == "artist" || it == "artists" ||
                it == "artist name" || it == "исполнитель" || it == "артист"
        }
        val albumCol = headers.indexOfFirst { it == "album name" || it == "album" || it == "альбом" }
        val playlistCol = headers.indexOfFirst { it == "playlist name" || it == "playlist" || it == "плейлист" }
        val durationCol = headers.indexOfFirst {
            it == "track duration (ms)" || it == "duration (ms)" || it == "duration_ms" ||
                it == "duration" || it == "длительность"
        }

        if (titleCol < 0) {
            return Result.failure(ImportException.UnsupportedFormat("CSV header is missing a title column."))
        }

        val dataRows = rows.drop(1)
        val playlistName = if (playlistCol >= 0) {
            dataRows.firstNotNullOfOrNull { row ->
                row.getOrNull(playlistCol)?.trim()?.takeIf { it.isNotEmpty() }
            } ?: defaultTitle
        } else {
            defaultTitle
        }

        val tracks = dataRows.mapNotNull { row ->
            var title = row.getOrNull(titleCol)?.trim().orEmpty()
            if (title.isEmpty()) return@mapNotNull null
            var artist = if (artistCol >= 0) {
                row.getOrNull(artistCol)?.trim().orEmpty().replace(';', ',')
            } else {
                ""
            }
            if (artist.isEmpty()) {
                for (sep in listOf(" - ", " – ")) {
                    val idx = title.indexOf(sep)
                    if (idx > 0 && idx + sep.length < title.length) {
                        val left = title.substring(0, idx).trim()
                        val right = title.substring(idx + sep.length).trim()
                        if (left.isNotEmpty() && right.isNotEmpty()) {
                            artist = left
                            title = right
                            break
                        }
                    }
                }
            }
            val album = if (albumCol >= 0) row.getOrNull(albumCol)?.trim()?.takeIf { it.isNotEmpty() } else null
            val rawDuration = if (durationCol >= 0) row.getOrNull(durationCol)?.trim()?.toLongOrNull() else null
            val durationMs = rawDuration?.let { if (it < 10_000L) it * 1_000L else it }
            ImportedTrackDraft(
                title = title,
                artist = artist,
                album = album,
                durationMs = durationMs
            )
        }

        return if (tracks.isEmpty()) {
            Result.failure(ImportException.UnsupportedFormat("No tracks found in CSV file."))
        } else {
            Result.success(
                ImportedPlaylistDraft(
                    name = playlistName,
                    service = ImportService.CSV_FILE,
                    tracks = tracks
                )
            )
        }
    }

    fun parseJson(content: String, defaultTitle: String): Result<ImportedPlaylistDraft> {
        return try {
            val element = json.parseToJsonElement(content.removePrefix("\uFEFF"))
            val (name, array) = when (element) {
                is JsonArray -> defaultTitle to element
                is JsonObject -> {
                    val title = element["title"]?.jsonPrimitive?.contentOrNull
                        ?: element["name"]?.jsonPrimitive?.contentOrNull
                        ?: defaultTitle
                    val tracks = element["tracks"] as? JsonArray
                        ?: element["items"] as? JsonArray
                        ?: return Result.failure(ImportException.UnsupportedFormat("JSON has no tracks array."))
                    title to tracks
                }
                else -> return Result.failure(ImportException.UnsupportedFormat("Unsupported JSON structure."))
            }

            val tracks = array.mapNotNull { item ->
                val obj = item as? JsonObject ?: return@mapNotNull null
                val inner = (obj["track"] as? JsonObject) ?: obj
                val title = inner["title"]?.jsonPrimitive?.contentOrNull?.trim()
                    ?: inner["name"]?.jsonPrimitive?.contentOrNull?.trim()
                    ?: return@mapNotNull null
                if (title.isEmpty()) return@mapNotNull null
                val artist = when (val a = inner["artist"] ?: inner["artists"]) {
                    is JsonArray -> a.mapNotNull { el ->
                        when (el) {
                            is JsonObject -> el["name"]?.jsonPrimitive?.contentOrNull
                            else -> el.jsonPrimitive.contentOrNull
                        }
                    }.joinToString(", ")
                    else -> a?.jsonPrimitive?.contentOrNull.orEmpty()
                }
                val album = inner["album"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
                val durationMs = inner["durationMs"]?.jsonPrimitive?.longOrNull
                    ?: inner["duration_ms"]?.jsonPrimitive?.longOrNull
                    ?: inner["duration"]?.jsonPrimitive?.longOrNull?.let { if (it < 10_000L) it * 1_000L else it }
                ImportedTrackDraft(
                    title = title,
                    artist = artist,
                    album = album,
                    durationMs = durationMs
                )
            }

            if (tracks.isEmpty()) {
                Result.failure(ImportException.UnsupportedFormat("No tracks found in JSON file."))
            } else {
                Result.success(
                    ImportedPlaylistDraft(
                        name = name,
                        service = ImportService.JSON_FILE,
                        tracks = tracks
                    )
                )
            }
        } catch (_: Exception) {
            Result.failure(ImportException.UnsupportedFormat("Invalid JSON file."))
        }
    }

    private fun detectCsvDelimiter(input: String): Char {
        val headerLine = input.lineSequence().firstOrNull { it.isNotBlank() } ?: return ','
        var inQuotes = false
        var commas = 0
        var semicolons = 0
        var i = 0
        while (i < headerLine.length) {
            val c = headerLine[i]
            when {
                inQuotes && c == '"' && i + 1 < headerLine.length && headerLine[i + 1] == '"' -> i++
                c == '"' -> inQuotes = !inQuotes
                !inQuotes && c == ',' -> commas++
                !inQuotes && c == ';' -> semicolons++
            }
            i++
        }
        return if (semicolons > commas) ';' else ','
    }

    private fun parseCsvRows(input: String, delimiter: Char = ','): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < input.length) {
            val c = input[i]
            when {
                inQuotes && c == '"' && i + 1 < input.length && input[i + 1] == '"' -> {
                    field.append('"')
                    i++
                }
                c == '"' -> inQuotes = !inQuotes
                !inQuotes && c == delimiter -> {
                    currentRow.add(field.toString())
                    field.setLength(0)
                }
                !inQuotes && (c == '\n' || c == '\r') -> {
                    if (c == '\r' && i + 1 < input.length && input[i + 1] == '\n') i++
                    currentRow.add(field.toString())
                    field.setLength(0)
                    if (currentRow.any { it.isNotBlank() }) rows.add(currentRow.toList())
                    currentRow.clear()
                }
                else -> field.append(c)
            }
            i++
        }
        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString())
            if (currentRow.any { it.isNotBlank() }) rows.add(currentRow.toList())
        }
        return rows
    }
}

object M3uExporter {
    fun export(playlistName: String, entries: List<PlaylistEntry>): String {
        val sb = StringBuilder()
        sb.appendLine("#EXTM3U")
        sb.appendLine("#PLAYLIST:$playlistName")
        for (entry in entries) {
            val seconds = (entry.displayDurationMs / 1_000L).coerceAtLeast(0L)
            val label = if (entry.displayArtist.isNotBlank()) {
                "${entry.displayArtist} - ${entry.displayTitle}"
            } else {
                entry.displayTitle
            }
            sb.appendLine("#EXTINF:$seconds,$label")
            sb.appendLine(entry.track?.uri ?: "${entry.displayTitle}.mp3")
        }
        return sb.toString()
    }
}
