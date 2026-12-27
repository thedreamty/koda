package dev.koda.data.library

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.koda.core.database.TrackEntity
import dev.koda.core.model.TrackSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MediaStoreScanner @Inject constructor(
    @ApplicationContext private val context: Context,
    private val safAudioImporter: SafAudioImporter
) {
    suspend fun scan(minDurationSec: Int): List<TrackEntity> = withContext(Dispatchers.IO) {
        val minDurationMs = minDurationSec.coerceAtLeast(0) * 1_000L
        val results = mutableListOf<TrackEntity>()

        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.TRACK)
            add(MediaStore.Audio.Media.YEAR)
            add(MediaStore.Audio.Media.MIME_TYPE)
            add(MediaStore.Audio.Media.DATE_ADDED)
            add(MediaStore.Audio.Media.DATA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.RELATIVE_PATH)
            }
        }.toTypedArray()

        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= ?"
        val selectionArgs = arrayOf(minDurationMs.toString())
        val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        val albumArtBase = Uri.parse("content://media/external/audio/albumart")
        val albumCoverCache = HashMap<Long, String?>()

        try {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val trackCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
                val yearCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else {
                    -1
                }

                while (cursor.moveToNext()) {
                    val mediaId = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        mediaId
                    )
                    val albumId = cursor.getLong(albumIdCol)
                    val artworkUri = if (albumId > 0L) {
                        if (albumCoverCache.containsKey(albumId)) {
                            albumCoverCache[albumId]
                        } else {
                            val resolved = resolveAlbumCoverUri(contentUri, albumArtBase, albumId)
                            albumCoverCache[albumId] = resolved
                            resolved
                        }
                    } else {
                        null
                    }
                    val filePath = if (dataCol >= 0) cursor.getString(dataCol) else null
                    val relativePath = if (relPathCol >= 0) cursor.getString(relPathCol) else null
                    val folderName = extractFolderName(relativePath, filePath)
                    val rawTitle = cursor.getString(titleCol).orEmpty().trim()
                    val rawArtist = cursor.getString(artistCol).orEmpty().trim()
                    val (title, artist) = AudioMetadataSanitizer.sanitizeTrackFields(
                        rawTitle = rawTitle,
                        rawArtist = rawArtist,
                        fileName = filePath?.let { File(it).name }
                    )
                    val rawAlbum = cursor.getString(albumCol).orEmpty().trim()
                    val album = if (rawAlbum == "<unknown>") "" else AudioMetadataSanitizer.cleanText(rawAlbum)

                    results.add(
                        TrackEntity(
                            uri = contentUri.toString(),
                            title = title,
                            artist = artist,
                            album = album,
                            albumId = albumId,
                            artworkUri = artworkUri,
                            durationMs = cursor.getLong(durationCol),
                            trackNumber = cursor.getInt(trackCol) % 1000,
                            year = cursor.getInt(yearCol),
                            folderName = folderName,
                            filePath = filePath,
                            mimeType = cursor.getString(mimeCol),
                            bitrateKbps = null,
                            sampleRateHz = null,
                            dateAddedSec = cursor.getLong(dateCol),
                            source = TrackSource.MEDIA_STORE.name
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
            return@withContext emptyList()
        }

        results
    }

    private fun resolveAlbumCoverUri(contentUri: Uri, albumArtBase: Uri, albumId: Long): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val thumbBytes = runCatching {
                val bmp = context.contentResolver.loadThumbnail(contentUri, Size(512, 512), null)
                val out = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.JPEG, 88, out)
                bmp.recycle()
                out.toByteArray()
            }.getOrNull()
            if (thumbBytes != null && thumbBytes.isNotEmpty()) {
                return safAudioImporter.saveCoverBytes("ms_album_$albumId", thumbBytes)
            }
        }
        val legacyUri = ContentUris.withAppendedId(albumArtBase, albumId)
        val bytes = runCatching {
            context.contentResolver.openInputStream(legacyUri)?.use { it.readBytes() }
        }.getOrNull()
        return if (bytes != null && bytes.isNotEmpty()) {
            safAudioImporter.saveCoverBytes("ms_album_$albumId", bytes)
        } else {
            null
        }
    }

    private fun extractFolderName(relativePath: String?, filePath: String?): String {
        if (!relativePath.isNullOrBlank()) {
            val cleaned = relativePath.trimEnd('/', '\\')
            val last = cleaned.substringAfterLast('/').substringAfterLast('\\')
            if (last.isNotBlank()) return last
        }
        if (!filePath.isNullOrBlank()) {
            val parent = File(filePath).parentFile?.name
            if (!parent.isNullOrBlank()) return parent
        }
        return "Music"
    }
}
