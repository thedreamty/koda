package dev.koda.data.importer

import dev.koda.core.model.ImportService
import dev.koda.core.model.ImportedPlaylistDraft

sealed class ImportException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class InvalidUrl(message: String) : ImportException(message)
    class PrivateOrUnavailable(message: String) : ImportException(message)
    class CaptchaOrBlocked(message: String) : ImportException(message)
    class UnsupportedFormat(message: String, cause: Throwable? = null) : ImportException(message, cause)
    class NetworkError(message: String, cause: Throwable? = null) : ImportException(message, cause)
}

interface ServiceImportProvider {
    val service: ImportService
    fun canHandleUrl(url: String): Boolean
    suspend fun importFromUrl(url: String): Result<ImportedPlaylistDraft>
}
