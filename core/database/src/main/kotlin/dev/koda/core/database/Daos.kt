package dev.koda.core.database

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

data class PlaylistWithCountsTuple(
    val id: Long,
    val name: String,
    val sourceService: String?,
    val sourceUrl: String?,
    val coverUri: String?,
    val createdAtMs: Long,
    val trackCount: Int,
    val unmatchedCount: Int
)

data class PlaylistArtworkTuple(
    val playlistId: Long,
    val artworkUri: String
)

data class PlaylistEntryWithTrack(
    @Embedded val entry: PlaylistEntryEntity,
    @Relation(
        parentColumn = "trackId",
        entityColumn = "id"
    )
    val track: TrackEntity?
)

@Dao
interface TrackDao {
    @Query("SELECT * FROM tracks ORDER BY title COLLATE NOCASE ASC")
    fun observeAllTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks ORDER BY title COLLATE NOCASE ASC")
    suspend fun getAllTracks(): List<TrackEntity>

    @Query("SELECT * FROM tracks WHERE id = :id LIMIT 1")
    fun observeById(id: Long): Flow<TrackEntity?>

    @Query("SELECT * FROM tracks WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): TrackEntity?

    @Query("SELECT * FROM tracks WHERE uri = :uri LIMIT 1")
    suspend fun findByUri(uri: String): TrackEntity?

    @Upsert
    suspend fun upsertAll(tracks: List<TrackEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(track: TrackEntity): Long

    @Query("UPDATE tracks SET title = :title, artist = :artist, album = :album, albumId = :albumId, artworkUri = CASE WHEN :artworkUri IS NOT NULL AND :artworkUri != '' THEN :artworkUri ELSE artworkUri END, durationMs = :durationMs, trackNumber = :trackNumber, year = :year, folderName = :folderName, filePath = :filePath, mimeType = :mimeType, bitrateKbps = :bitrateKbps, sampleRateHz = :sampleRateHz, dateAddedSec = :dateAddedSec, source = :source WHERE uri = :uri")
    suspend fun updateByUri(
        uri: String,
        title: String,
        artist: String,
        album: String,
        albumId: Long,
        artworkUri: String?,
        durationMs: Long,
        trackNumber: Int,
        year: Int,
        folderName: String,
        filePath: String?,
        mimeType: String?,
        bitrateKbps: Int?,
        sampleRateHz: Int?,
        dateAddedSec: Long,
        source: String
    )

    @Transaction
    suspend fun upsertPreservingIds(tracks: List<TrackEntity>) {
        for (track in tracks) {
            val insertedId = insertIgnore(track)
            if (insertedId == -1L) {
                updateByUri(
                    uri = track.uri,
                    title = track.title,
                    artist = track.artist,
                    album = track.album,
                    albumId = track.albumId,
                    artworkUri = track.artworkUri,
                    durationMs = track.durationMs,
                    trackNumber = track.trackNumber,
                    year = track.year,
                    folderName = track.folderName,
                    filePath = track.filePath,
                    mimeType = track.mimeType,
                    bitrateKbps = track.bitrateKbps,
                    sampleRateHz = track.sampleRateHz,
                    dateAddedSec = track.dateAddedSec,
                    source = track.source
                )
            }
        }
    }

    @Query("DELETE FROM tracks WHERE source = :source AND uri NOT IN (:keepUris)")
    suspend fun deleteBySourceNotInUris(source: String, keepUris: List<String>)

    @Query("DELETE FROM tracks WHERE source = :source")
    suspend fun deleteAllBySource(source: String)

    @Query("DELETE FROM tracks WHERE uri = :uri")
    suspend fun deleteByUri(uri: String)

    @Query("DELETE FROM tracks WHERE id = :trackId")
    suspend fun deleteById(trackId: Long)

    @Query("DELETE FROM tracks")
    suspend fun deleteAllTracks()

    @Query("UPDATE tracks SET lyrics = :lyrics WHERE id = :trackId")
    suspend fun updateLyrics(trackId: Long, lyrics: String?)

    @Query("UPDATE tracks SET playCount = playCount + 1, lastPlayedAtMs = :playedAtMs WHERE uri = :uri")
    suspend fun recordPlayByUri(uri: String, playedAtMs: Long)

    @Query("UPDATE tracks SET playCount = :playCount, lastPlayedAtMs = :lastPlayedAtMs WHERE id = :trackId")
    suspend fun updatePlayStats(trackId: Long, playCount: Int, lastPlayedAtMs: Long)

    @Query("UPDATE tracks SET artworkUri = :artworkUri WHERE id = :trackId")
    suspend fun updateArtwork(trackId: Long, artworkUri: String?)

    @Query(
        "UPDATE tracks SET title = :title, isFavorite = :isFavorite, lyrics = :lyrics, " +
            "artworkUri = :artworkUri, playCount = :playCount, lastPlayedAtMs = :lastPlayedAtMs " +
            "WHERE id = :trackId"
    )
    suspend fun mergeWinnerMetadata(
        trackId: Long,
        title: String,
        isFavorite: Boolean,
        lyrics: String?,
        artworkUri: String?,
        playCount: Int,
        lastPlayedAtMs: Long
    )

    @Query("UPDATE tracks SET title = :title, artist = :artist, album = :album, albumId = :albumId WHERE id = :trackId")
    suspend fun updateEditableMetadata(
        trackId: Long,
        title: String,
        artist: String,
        album: String,
        albumId: Long
    )

    @Query(
        "UPDATE tracks SET uri = :newUri, durationMs = :durationMs, filePath = :filePath, " +
            "mimeType = :mimeType, bitrateKbps = :bitrateKbps, sampleRateHz = :sampleRateHz, " +
            "folderName = :folderName, source = :source WHERE id = :trackId"
    )
    suspend fun replaceTrackFile(
        trackId: Long,
        newUri: String,
        durationMs: Long,
        filePath: String?,
        mimeType: String?,
        bitrateKbps: Int?,
        sampleRateHz: Int?,
        folderName: String,
        source: String
    )

    @Query("UPDATE tracks SET isFavorite = NOT isFavorite WHERE id = :trackId")
    suspend fun toggleFavorite(trackId: Long)

    @Query(
        "SELECT * FROM tracks WHERE title LIKE '%' || :query || '%' " +
            "OR artist LIKE '%' || :query || '%' " +
            "OR album LIKE '%' || :query || '%' " +
            "ORDER BY title COLLATE NOCASE ASC"
    )
    fun searchTracks(query: String): Flow<List<TrackEntity>>
}

@Dao
interface PlaylistDao {
    @Query(
        """
        SELECT p.id, p.name, p.sourceService, p.sourceUrl,
               p.coverUri AS coverUri,
               p.createdAtMs,
               COUNT(e.id) AS trackCount,
               SUM(CASE WHEN e.id IS NOT NULL AND e.trackId IS NULL THEN 1 ELSE 0 END) AS unmatchedCount
        FROM playlists p
        LEFT JOIN playlist_entries e ON p.id = e.playlistId
        GROUP BY p.id
        ORDER BY p.createdAtMs DESC
        """
    )
    fun observePlaylistsWithCounts(): Flow<List<PlaylistWithCountsTuple>>

    @Query("SELECT * FROM playlists WHERE id = :id LIMIT 1")
    fun observePlaylistById(id: Long): Flow<PlaylistEntity?>

    @Transaction
    @Query("SELECT * FROM playlist_entries WHERE playlistId = :playlistId ORDER BY position ASC, id ASC")
    fun observeEntriesForPlaylist(playlistId: Long): Flow<List<PlaylistEntryWithTrack>>

    @Transaction
    @Query("SELECT * FROM playlist_entries WHERE playlistId = :playlistId ORDER BY position ASC, id ASC")
    suspend fun getEntriesForPlaylist(playlistId: Long): List<PlaylistEntryWithTrack>

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM playlist_entries WHERE playlistId = :playlistId")
    suspend fun nextPosition(playlistId: Long): Int

    @Insert
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :name WHERE id = :id")
    suspend fun updatePlaylistName(id: Long, name: String)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deletePlaylist(id: Long)

    @Query("DELETE FROM playlists")
    suspend fun deleteAllPlaylists()

    @Query(
        """
        SELECT e.playlistId AS playlistId, t.artworkUri AS artworkUri
        FROM playlist_entries e
        INNER JOIN tracks t ON e.trackId = t.id
        WHERE t.artworkUri IS NOT NULL
        ORDER BY e.playlistId ASC, e.position ASC, e.id DESC
        """
    )
    fun observePlaylistArtworks(): Flow<List<PlaylistArtworkTuple>>

    @Query("SELECT COUNT(*) FROM playlist_entries WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun countTrackInPlaylist(playlistId: Long, trackId: Long): Int

    @Insert
    suspend fun insertEntries(entries: List<PlaylistEntryEntity>)

    @Query("UPDATE playlist_entries SET position = position + :delta WHERE playlistId = :playlistId")
    suspend fun shiftEntryPositions(playlistId: Long, delta: Int)

    @Transaction
    suspend fun prependEntries(playlistId: Long, entries: List<PlaylistEntryEntity>) {
        if (entries.isEmpty()) return
        shiftEntryPositions(playlistId, entries.size)
        insertEntries(
            entries.mapIndexed { index, entry ->
                entry.copy(playlistId = playlistId, position = index)
            }
        )
    }

    @Query("UPDATE playlist_entries SET trackId = :trackId WHERE id = :entryId")
    suspend fun linkEntryToTrack(entryId: Long, trackId: Long)

    @Query(
        "DELETE FROM playlist_entries WHERE trackId = :oldTrackId AND playlistId IN " +
            "(SELECT playlistId FROM playlist_entries WHERE trackId = :newTrackId)"
    )
    suspend fun deleteDuplicatePlaylistEntries(oldTrackId: Long, newTrackId: Long)

    @Query("UPDATE playlist_entries SET trackId = :newTrackId WHERE trackId = :oldTrackId")
    suspend fun relinkTrackEntries(oldTrackId: Long, newTrackId: Long)

    @Transaction
    suspend fun mergeTrackReferences(oldTrackId: Long, newTrackId: Long) {
        deleteDuplicatePlaylistEntries(oldTrackId, newTrackId)
        relinkTrackEntries(oldTrackId, newTrackId)
    }

    @Query("DELETE FROM playlist_entries WHERE id = :entryId")
    suspend fun removeEntry(entryId: Long)

    @Query("UPDATE playlist_entries SET position = :position WHERE id = :entryId")
    suspend fun updateEntryPosition(entryId: Long, position: Int)

    @Transaction
    suspend fun reorderEntries(orderedEntryIds: List<Long>) {
        orderedEntryIds.forEachIndexed { index, id ->
            updateEntryPosition(id, index)
        }
    }

    @Transaction
    suspend fun createPlaylistWithEntries(
        playlist: PlaylistEntity,
        entries: List<PlaylistEntryEntity>
    ): Long {
        val playlistId = insertPlaylist(playlist)
        if (entries.isNotEmpty()) {
            insertEntries(
                entries.mapIndexed { index, entry ->
                    entry.copy(playlistId = playlistId, position = index)
                }
            )
        }
        return playlistId
    }
}

@Dao
interface WatchedFolderDao {
    @Query("SELECT * FROM watched_folders ORDER BY addedAtMs DESC")
    fun observeAll(): Flow<List<WatchedFolderEntity>>

    @Query("SELECT * FROM watched_folders")
    suspend fun getAll(): List<WatchedFolderEntity>

    @Upsert
    suspend fun upsert(folder: WatchedFolderEntity)

    @Query("DELETE FROM watched_folders WHERE treeUri = :treeUri")
    suspend fun delete(treeUri: String)

    @Query("DELETE FROM watched_folders")
    suspend fun deleteAll()
}
