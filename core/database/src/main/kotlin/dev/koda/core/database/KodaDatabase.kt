package dev.koda.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.koda.core.model.ImportService
import dev.koda.core.model.Playlist
import dev.koda.core.model.PlaylistEntry
import dev.koda.core.model.Track
import dev.koda.core.model.TrackSource
import dev.koda.core.model.WatchedFolder
import javax.inject.Singleton

@Database(
    entities = [
        TrackEntity::class,
        PlaylistEntity::class,
        PlaylistEntryEntity::class,
        WatchedFolderEntity::class
    ],
    version = 4,
    exportSchema = true
)
abstract class KodaDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun watchedFolderDao(): WatchedFolderDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracks ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0")
            }
        }
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracks ADD COLUMN lyrics TEXT")
            }
        }
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracks ADD COLUMN playCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE tracks ADD COLUMN lastPlayedAtMs INTEGER NOT NULL DEFAULT 0")
            }
        }
    }
}

fun TrackEntity.toDomain(): Track = Track(
    id = id,
    uri = uri,
    title = title,
    artist = artist,
    album = album,
    albumId = albumId,
    artworkUri = artworkUri,
    durationMs = durationMs,
    trackNumber = trackNumber,
    year = year,
    folderName = folderName,
    filePath = filePath,
    mimeType = mimeType,
    bitrateKbps = bitrateKbps,
    sampleRateHz = sampleRateHz,
    dateAddedSec = dateAddedSec,
    source = runCatching { TrackSource.valueOf(source) }.getOrDefault(TrackSource.MEDIA_STORE),
    isFavorite = isFavorite,
    lyrics = lyrics,
    playCount = playCount,
    lastPlayedAtMs = lastPlayedAtMs
)

fun Track.toEntity(): TrackEntity = TrackEntity(
    id = id,
    uri = uri,
    title = title,
    artist = artist,
    album = album,
    albumId = albumId,
    artworkUri = artworkUri,
    durationMs = durationMs,
    trackNumber = trackNumber,
    year = year,
    folderName = folderName,
    filePath = filePath,
    mimeType = mimeType,
    bitrateKbps = bitrateKbps,
    sampleRateHz = sampleRateHz,
    dateAddedSec = dateAddedSec,
    source = source.name,
    isFavorite = isFavorite,
    lyrics = lyrics,
    playCount = playCount,
    lastPlayedAtMs = lastPlayedAtMs
)

fun PlaylistWithCountsTuple.toDomain(): Playlist = Playlist(
    id = id,
    name = name,
    sourceService = sourceService?.let { raw ->
        runCatching { ImportService.valueOf(raw) }.getOrNull()
    },
    sourceUrl = sourceUrl,
    coverUri = coverUri,
    trackCount = trackCount,
    unmatchedCount = unmatchedCount,
    createdAtMs = createdAtMs
)

fun PlaylistEntryWithTrack.toDomain(): PlaylistEntry = PlaylistEntry(
    id = entry.id,
    playlistId = entry.playlistId,
    position = entry.position,
    track = track?.toDomain(),
    externalTitle = entry.externalTitle,
    externalArtist = entry.externalArtist,
    externalAlbum = entry.externalAlbum,
    externalDurationMs = entry.externalDurationMs
)

fun WatchedFolderEntity.toDomain(): WatchedFolder = WatchedFolder(
    treeUri = treeUri,
    displayName = displayName,
    addedAtMs = addedAtMs
)

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): KodaDatabase =
        Room.databaseBuilder(context, KodaDatabase::class.java, "koda.db")
            .addMigrations(
                KodaDatabase.MIGRATION_1_2,
                KodaDatabase.MIGRATION_2_3,
                KodaDatabase.MIGRATION_3_4
            )
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()

    @Provides
    fun provideTrackDao(db: KodaDatabase): TrackDao = db.trackDao()

    @Provides
    fun providePlaylistDao(db: KodaDatabase): PlaylistDao = db.playlistDao()

    @Provides
    fun provideWatchedFolderDao(db: KodaDatabase): WatchedFolderDao = db.watchedFolderDao()
}
