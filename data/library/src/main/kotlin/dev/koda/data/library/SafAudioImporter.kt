package dev.koda.data.library

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.koda.core.database.TrackEntity
import dev.koda.core.database.WatchedFolderEntity
import dev.koda.core.model.TrackSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

data class AudioFileTechInfo(
    val durationMs: Long,
    val fileName: String?,
    val mimeType: String?,
    val bitrateKbps: Int?,
    val sampleRateHz: Int?
)

@Singleton
class SafAudioImporter @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val audioExtensions = setOf(
        "mp3", "flac", "m4a", "aac", "ogg", "opus", "wav", "wma", "alac", "aiff", "ape", "wv"
    )

    private val coversDir: File by lazy {
        File(context.filesDir, "covers").apply { mkdirs() }
    }

    suspend fun importFiles(uris: List<Uri>): List<TrackEntity> = withContext(Dispatchers.IO) {
        val entities = mutableListOf<TrackEntity>()
        for (uri in uris) {
            persistReadPermission(uri)
            extractTrackEntity(
                uri = uri,
                folderName = "Imported",
                source = TrackSource.LOCAL_FILE
            )?.let(entities::add)
        }
        entities
    }

    suspend fun extractDownloadedTrack(
        uri: Uri,
        title: String,
        artist: String,
        album: String?,
        fallbackDurationMs: Long?,
        coverBytes: ByteArray?,
        lyrics: String? = null,
        folderName: String = "Koda",
        persistCoverLocally: Boolean = true,
        remoteArtworkUrl: String? = null
    ): TrackEntity? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            val fileName = runCatching { DocumentFile.fromSingleUri(context, uri)?.name }.getOrNull()
            var retrievedDuration = 0L
            var mimeType: String? = null
            var bitrateKbps: Int? = null
            var sampleRateHz: Int? = null
            var embeddedPic: ByteArray? = null

            runCatching {
                retriever.setDataSource(context, uri)
                retrievedDuration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
                mimeType = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
                bitrateKbps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                    ?.toIntOrNull()
                    ?.let { it / 1000 }
                sampleRateHz = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull()
                } else {
                    null
                }
                if (coverBytes == null || coverBytes.isEmpty()) {
                    embeddedPic = retriever.embeddedPicture
                }
            }
            if (mimeType.isNullOrBlank()) {
                mimeType = runCatching { context.contentResolver.getType(uri) }.getOrNull()
            }

            val artworkUri = if (persistCoverLocally) {
                val artBytes = coverBytes?.takeIf { it.isNotEmpty() } ?: embeddedPic
                saveEmbeddedArt(uri.toString(), artBytes, persistent = true)
                    ?: remoteArtworkUrl?.takeIf { it.isNotBlank() }
            } else {
                remoteArtworkUrl?.takeIf { it.isNotBlank() }
                    ?: saveEmbeddedArt(uri.toString(), coverBytes?.takeIf { it.isNotEmpty() } ?: embeddedPic, persistent = false)
            }
            val (cleanTitle, cleanArtist) = AudioMetadataSanitizer.sanitizeTrackFields(
                rawTitle = title,
                rawArtist = artist,
                fileName = fileName
            )
            val cleanAlbum = AudioMetadataSanitizer.cleanText(album)
            val albumId = ((cleanAlbum.ifEmpty { cleanTitle }) + "|" + cleanArtist).hashCode().toLong()

            TrackEntity(
                uri = uri.toString(),
                title = cleanTitle,
                artist = cleanArtist,
                album = cleanAlbum,
                albumId = albumId,
                artworkUri = artworkUri,
                durationMs = retrievedDuration.takeIf { it > 0L } ?: fallbackDurationMs ?: 0L,
                trackNumber = 0,
                year = 0,
                folderName = folderName,
                filePath = fileName,
                mimeType = mimeType,
                bitrateKbps = bitrateKbps,
                sampleRateHz = sampleRateHz,
                dateAddedSec = System.currentTimeMillis() / 1000L,
                source = TrackSource.DOWNLOADED.name,
                lyrics = lyrics
            )
        } catch (_: Exception) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
                // Ignore release failure on broken files.
            }
        }
    }

    suspend fun importFolder(treeUri: Uri): Pair<WatchedFolderEntity, List<TrackEntity>> =
        withContext(Dispatchers.IO) {
            persistReadPermission(treeUri)
            val rootDoc = DocumentFile.fromTreeUri(context, treeUri)
            val displayName = rootDoc?.name ?: treeUri.lastPathSegment ?: "Folder"
            val folderEntity = WatchedFolderEntity(
                treeUri = treeUri.toString(),
                displayName = displayName,
                addedAtMs = System.currentTimeMillis()
            )
            val tracks = if (rootDoc != null) {
                scanDocumentTree(rootDoc, displayName)
            } else {
                emptyList()
            }
            folderEntity to tracks
        }

    suspend fun scanSavedFolders(folders: List<WatchedFolderEntity>): List<TrackEntity> =
        withContext(Dispatchers.IO) {
            val all = mutableListOf<TrackEntity>()
            for (folder in folders) {
                val uri = Uri.parse(folder.treeUri)
                val rootDoc = DocumentFile.fromTreeUri(context, uri) ?: continue
                if (!rootDoc.canRead()) continue
                all.addAll(scanDocumentTree(rootDoc, folder.displayName))
            }
            all
        }

    fun releaseFolderPermission(treeUri: String) {
        try {
            val uri = Uri.parse(treeUri)
            context.contentResolver.releasePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: SecurityException) {
            // Permission may already be revoked by the user.
        }
    }

    private fun scanDocumentTree(dir: DocumentFile, folderName: String): List<TrackEntity> {
        val out = mutableListOf<TrackEntity>()
        val children = try {
            dir.listFiles()
        } catch (_: SecurityException) {
            return out
        }
        for (doc in children) {
            if (doc.isDirectory) {
                out.addAll(scanDocumentTree(doc, doc.name ?: folderName))
            } else if (doc.isFile && isAudioDocument(doc)) {
                extractTrackEntity(
                    uri = doc.uri,
                    folderName = folderName,
                    source = TrackSource.LOCAL_FOLDER,
                    fallbackName = doc.name
                )?.let(out::add)
            }
        }
        return out
    }

    private fun isAudioDocument(doc: DocumentFile): Boolean {
        val mime = doc.type
        if (mime != null && mime.startsWith("audio/")) return true
        val ext = doc.name?.substringAfterLast('.', "")?.lowercase().orEmpty()
        return ext in audioExtensions
    }

    private fun extractTrackEntity(
        uri: Uri,
        folderName: String,
        source: TrackSource,
        fallbackName: String? = null
    ): TrackEntity? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val fileName = fallbackName ?: DocumentFile.fromSingleUri(context, uri)?.name
            val rawTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            val rawArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
            val (title, artist) = AudioMetadataSanitizer.sanitizeTrackFields(
                rawTitle = rawTitle,
                rawArtist = rawArtist,
                fileName = fileName
            )
            val album = AudioMetadataSanitizer.cleanText(
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
            )
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val trackNumber = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)
                ?.substringBefore('/')
                ?.toIntOrNull() ?: 0
            val year = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR)
                ?.take(4)
                ?.toIntOrNull() ?: 0
            val mimeType = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
                ?: context.contentResolver.getType(uri)
            val bitrateKbps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                ?.toIntOrNull()
                ?.let { it / 1000 }
            val sampleRateHz = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull()
            } else {
                null
            }
            val artworkUri = saveEmbeddedArt(uri.toString(), retriever.embeddedPicture)
            val albumId = ((album.ifEmpty { title }) + "|" + artist).hashCode().toLong()

            TrackEntity(
                uri = uri.toString(),
                title = title,
                artist = artist,
                album = album,
                albumId = albumId,
                artworkUri = artworkUri,
                durationMs = durationMs,
                trackNumber = trackNumber,
                year = year,
                folderName = folderName,
                filePath = fileName,
                mimeType = mimeType,
                bitrateKbps = bitrateKbps,
                sampleRateHz = sampleRateHz,
                dateAddedSec = System.currentTimeMillis() / 1000L,
                source = source.name
            )
        } catch (_: Exception) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
                // Ignore release failure on broken files.
            }
        }
    }

    suspend fun extractAudioFileTechInfo(uri: Uri): AudioFileTechInfo? = withContext(Dispatchers.IO) {
        persistReadPermission(uri)
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val fileName = DocumentFile.fromSingleUri(context, uri)?.name
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val mimeType = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
                ?: context.contentResolver.getType(uri)
            val bitrateKbps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                ?.toIntOrNull()
                ?.let { it / 1000 }
            val sampleRateHz = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull()
            } else {
                null
            }
            AudioFileTechInfo(
                durationMs = durationMs,
                fileName = fileName,
                mimeType = mimeType,
                bitrateKbps = bitrateKbps,
                sampleRateHz = sampleRateHz
            )
        } catch (_: Exception) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
                // Ignore release failure on broken files.
            }
        }
    }

    fun saveCoverBytes(uriKey: String, bytes: ByteArray, persistent: Boolean = true): String? =
        saveEmbeddedArt(uriKey, bytes, persistent)

    fun calculateSavedArtworkBytes(): Long {
        fun dirSize(dir: File): Long {
            if (!dir.exists()) return 0L
            return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }
        return dirSize(coversDir) + dirSize(File(context.filesDir, "avatars"))
    }

    fun clearSavedArtworkOnly() {
        runCatching {
            coversDir.listFiles()?.forEach { it.delete() }
            File(context.filesDir, "avatars").listFiles()?.forEach { it.delete() }
            File(context.cacheDir, "covers").listFiles()?.forEach { it.delete() }
        }
    }

    fun clearCoverCache() {
        clearSavedArtworkOnly()
    }

    private fun saveEmbeddedArt(uriKey: String, bytes: ByteArray?, persistent: Boolean = true): String? {
        if (bytes == null || bytes.isEmpty()) return null
        val targetDir = if (persistent) {
            coversDir
        } else {
            File(context.cacheDir, "covers").apply { mkdirs() }
        }
        val hash = sha1Hex(uriKey)
        val suffix = bytes.contentHashCode().toUInt().toString(16)
        runCatching {
            targetDir.listFiles { f ->
                f.name == "$hash.jpg" || (f.name.startsWith("${hash}_") && f.name != "${hash}_$suffix.jpg")
            }?.forEach { it.delete() }
        }
        val outFile = File(targetDir, "${hash}_$suffix.jpg")
        runCatching { outFile.writeBytes(bytes) }.onFailure { return null }
        return Uri.fromFile(outFile).toString()
    }

    private fun persistReadPermission(uri: Uri) {
        if (!DocumentsContract.isDocumentUri(context, uri) && !DocumentsContract.isTreeUri(uri)) return
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: SecurityException) {
            // Some document providers issue temporary grants only.
        }
    }

    private fun sha1Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(input.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }
}
