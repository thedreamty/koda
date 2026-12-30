package dev.koda.data.importer

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import java.io.FileDescriptor
import java.nio.ByteBuffer
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.koda.core.model.DownloadQueueEntry
import dev.koda.core.model.DownloadRequest
import dev.koda.core.model.OnlineSearchResult
import dev.koda.core.model.Track
import dev.koda.core.model.TrackDownloadState
import dev.koda.core.model.TrackSource
import dev.koda.data.library.LibraryRepository
import dev.koda.data.library.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

@Singleton
class TrackDownloadManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val httpClient: OkHttpClient,
    private val settingsRepository: SettingsRepository,
    private val libraryRepository: LibraryRepository,
    private val youTubeAudioEngine: YouTubeAudioEngine,
    private val audiusResolver: AudiusTrackResolver,
    private val dysprixImportProvider: DysprixImportProvider,
    private val yandexMusicImportProvider: YandexMusicImportProvider,
    private val coverArtResolver: CoverArtResolver,
    private val lyricsResolver: LrclibLyricsResolver,
    private val artistInfoResolver: ArtistInfoResolver
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val expressSemaphore = Semaphore(2)
    private val queueLock = Any()
    private val pendingQueue = DownloadPriorityScheduler()
    private var activeNormalWorkers: Int = 0
    private val jobsByKey = ConcurrentHashMap<String, Job>()
    private val requestsByKey = ConcurrentHashMap<String, DownloadRequest>()
    private val callbacksByKey = ConcurrentHashMap<String, suspend (DownloadRequest, Track) -> Unit>()
    private val activeDownloadDedupKeys = ConcurrentHashMap.newKeySet<String>()
    private val coverClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    private val _downloads = MutableStateFlow<Map<String, TrackDownloadState>>(emptyMap())
    val downloads: StateFlow<Map<String, TrackDownloadState>> = _downloads.asStateFlow()

    private val _entries = MutableStateFlow<Map<String, DownloadQueueEntry>>(emptyMap())
    val downloadEntries: StateFlow<List<DownloadQueueEntry>> = _entries
        .map { map ->
            map.values.sortedWith(
                compareBy<DownloadQueueEntry> { stateSortOrder(it.state, it.isPrioritized) }
                    .thenBy { if (it.state is TrackDownloadState.Queued) it.addedAtMs else Long.MIN_VALUE }
                    .thenByDescending { it.addedAtMs }
            )
        }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    private fun stateSortOrder(state: TrackDownloadState, isPrioritized: Boolean): Int = when (state) {
        is TrackDownloadState.Downloading -> 0
        is TrackDownloadState.Searching -> 1
        is TrackDownloadState.Queued -> if (isPrioritized) 2 else 3
        is TrackDownloadState.Failed -> 4
        is TrackDownloadState.NotFound -> 5
        is TrackDownloadState.Done -> 6
        is TrackDownloadState.Idle -> 7
    }

    fun downloadMissingBatch(
        items: List<DownloadRequest>,
        onEachSuccess: (suspend (DownloadRequest, Track) -> Unit)? = null
    ) {
        if (items.isEmpty()) return
        // A single manual track download immediately bypasses any background batch queue.
        if (items.size == 1) {
            downloadPriority(items.first(), onEachSuccess)
            return
        }
        val shouldPace = items.size > 5
        val now = System.currentTimeMillis()
        synchronized(queueLock) {
            items.forEachIndexed { idx, req ->
                val current = _downloads.value[req.key]
                if (current is TrackDownloadState.Queued ||
                    current is TrackDownloadState.Searching ||
                    current is TrackDownloadState.Downloading
                ) return@forEachIndexed
                requestsByKey[req.key] = req
                if (onEachSuccess != null) {
                    callbacksByKey[req.key] = onEachSuccess
                }
                _downloads.update { it + (req.key to TrackDownloadState.Queued) }
                _entries.update { map ->
                    map + (
                        req.key to DownloadQueueEntry(
                            key = req.key,
                            title = req.title,
                            artist = req.artist,
                            album = req.album,
                            coverUrl = req.coverUrl,
                            state = TrackDownloadState.Queued,
                            addedAtMs = now + idx,
                            isPrioritized = false
                        )
                    )
                }
                pendingQueue.enqueue(
                    PendingDownloadItem(
                        request = req,
                        shouldPace = shouldPace,
                        prioritized = false,
                        addedAtMs = now + idx
                    )
                )
            }
            pumpNormalWorkersLocked()
        }
    }

    fun downloadPriority(
        req: DownloadRequest,
        onSuccess: (suspend (DownloadRequest, Track) -> Unit)? = null
    ) {
        val current = _downloads.value[req.key]
        if (current is TrackDownloadState.Searching || current is TrackDownloadState.Downloading) {
            return
        }
        val now = System.currentTimeMillis()
        synchronized(queueLock) {
            pendingQueue.remove(req.key)
            requestsByKey[req.key] = req
            if (onSuccess != null) {
                callbacksByKey[req.key] = onSuccess
            }
            _downloads.update { it + (req.key to TrackDownloadState.Queued) }
            _entries.update { map ->
                map + (
                    req.key to DownloadQueueEntry(
                        key = req.key,
                        title = req.title,
                        artist = req.artist,
                        album = req.album,
                        coverUrl = req.coverUrl,
                        state = TrackDownloadState.Queued,
                        addedAtMs = now,
                        isPrioritized = true
                    )
                )
            }
        }
        launchExpressJob(req)
    }

    fun prioritizeDownload(key: String) {
        val req = synchronized(queueLock) {
            val promoted = pendingQueue.promote(key)?.request
            promoted ?: requestsByKey[key]
        } ?: return
        val current = _downloads.value[key]
        if (current is TrackDownloadState.Searching || current is TrackDownloadState.Downloading) {
            return
        }
        _entries.update { map ->
            val existing = map[key] ?: return@update map
            map + (key to existing.copy(state = TrackDownloadState.Queued, isPrioritized = true))
        }
        _downloads.update { it + (key to TrackDownloadState.Queued) }
        launchExpressJob(req)
    }

    private fun launchExpressJob(req: DownloadRequest) {
        if (jobsByKey.containsKey(req.key)) return
        val job = scope.launch {
            expressSemaphore.withPermit {
                val result = downloadTrack(req)
                val track = result.getOrNull()
                val cb = callbacksByKey[req.key]
                if (track != null && cb != null) {
                    cb(req, track)
                }
            }
        }
        jobsByKey[req.key] = job
        job.invokeOnCompletion { jobsByKey.remove(req.key, job) }
    }

    private fun pumpNormalWorkersLocked() {
        while (activeNormalWorkers < MAX_NORMAL_WORKERS && pendingQueue.size > 0) {
            val next = pendingQueue.dequeueNext() ?: break
            activeNormalWorkers++
            val req = next.request
            val job = scope.launch {
                try {
                    val result = downloadTrack(req)
                    val track = result.getOrNull()
                    val cb = callbacksByKey[req.key]
                    if (track != null && cb != null) {
                        cb(req, track)
                    }
                    if (next.shouldPace) {
                        delay(300L)
                    }
                } finally {
                    jobsByKey.remove(req.key)
                    synchronized(queueLock) {
                        activeNormalWorkers = (activeNormalWorkers - 1).coerceAtLeast(0)
                        pumpNormalWorkersLocked()
                    }
                }
            }
            jobsByKey[req.key] = job
        }
    }

    fun cancelActiveDownloads() {
        synchronized(queueLock) {
            pendingQueue.clear()
        }
        val snapshot = jobsByKey.values.toList()
        jobsByKey.clear()
        snapshot.forEach { it.cancel() }
        val activeKeys = _downloads.value
            .filterValues { state ->
                state is TrackDownloadState.Queued ||
                    state is TrackDownloadState.Searching ||
                    state is TrackDownloadState.Downloading
            }
            .keys
        _downloads.update { map -> map - activeKeys }
        _entries.update { map -> map - activeKeys }
    }

    fun cancelSingle(key: String) {
        synchronized(queueLock) {
            pendingQueue.remove(key)
        }
        jobsByKey.remove(key)?.cancel()
        requestsByKey.remove(key)
        callbacksByKey.remove(key)
        _downloads.update { it - key }
        _entries.update { it - key }
    }

    fun retrySingle(key: String) {
        val req = requestsByKey[key] ?: return
        downloadPriority(req, callbacksByKey[key])
    }

    fun retryAllFailed() {
        val failedKeys = _entries.value.values
            .filter { it.state is TrackDownloadState.Failed || it.state is TrackDownloadState.NotFound }
            .map { it.key }
        val reqs = failedKeys.mapNotNull { requestsByKey[it] }
        if (reqs.isNotEmpty()) {
            downloadMissingBatch(reqs)
        }
    }

    fun clearCompleted() {
        val doneKeys = _entries.value.values
            .filter { it.state is TrackDownloadState.Done }
            .map { it.key }
            .toSet()
        doneKeys.forEach {
            requestsByKey.remove(it)
            callbacksByKey.remove(it)
        }
        _entries.update { it - doneKeys }
        _downloads.update { it - doneKeys }
    }

    fun clearAllHistory() {
        synchronized(queueLock) {
            pendingQueue.clear()
        }
        val snapshot = jobsByKey.values.toList()
        jobsByKey.clear()
        snapshot.forEach { it.cancel() }
        requestsByKey.clear()
        callbacksByKey.clear()
        _downloads.value = emptyMap()
        _entries.value = emptyMap()
    }

    suspend fun resolveOnlineStreamForPlayback(item: OnlineSearchResult): Result<Track> =
        withContext(Dispatchers.IO) {
            if (item.videoUrl.startsWith(DysprixImportProvider.TRACK_SCHEME_PREFIX)) {
                val direct = dysprixImportProvider.buildDirectStreamTrack(item)
                return@withContext if (direct != null) Result.success(direct)
                else Result.failure(Exception("Dysprix API key is missing."))
            }
            val settings = settingsRepository.settings.first()
            if (item.videoUrl.startsWith(YandexMusicImportProvider.TRACK_SCHEME_PREFIX)) {
                val trackId = item.videoUrl.removePrefix(YandexMusicImportProvider.TRACK_SCHEME_PREFIX)
                val direct = yandexMusicImportProvider.resolveDirectTrack(
                    trackId = trackId,
                    title = item.title,
                    artist = item.artist,
                    coverUrl = item.thumbnailUrl,
                    highQuality = settings.highAudioQuality
                ) ?: return@withContext Result.failure(Exception("Could not load Yandex Music stream."))
                val syntheticId = -abs(item.videoUrl.hashCode()).toLong().coerceAtLeast(1L)
                return@withContext Result.success(
                    Track(
                        id = syntheticId,
                        uri = direct.downloadUrl,
                        title = item.title,
                        artist = item.artist,
                        album = "",
                        albumId = 0L,
                        artworkUri = direct.coverUrl ?: item.thumbnailUrl,
                        durationMs = item.durationMs,
                        mimeType = "audio/mpeg",
                        source = TrackSource.DOWNLOADED
                    )
                )
            }
            val candidate = youTubeAudioEngine.resolveAudioStream(
                videoUrl = item.videoUrl,
                title = item.title,
                artist = item.artist,
                coverUrl = item.thumbnailUrl,
                highQuality = settings.highAudioQuality
            ) ?: yandexMusicImportProvider.searchDirectAudioCandidate(
                title = item.title,
                artist = item.artist,
                durationMs = item.durationMs.takeIf { it > 0L },
                highQuality = settings.highAudioQuality
            ) ?: youTubeAudioEngine.searchAndResolveBestMatch(
                title = item.title,
                artist = item.artist,
                durationMs = item.durationMs.takeIf { it > 0L },
                highQuality = settings.highAudioQuality
            ) ?: dysprixImportProvider.searchDirectAudioCandidate(
                title = item.title,
                artist = item.artist
            ) ?: audiusResolver.searchBestMatch(
                title = item.title,
                artist = item.artist,
                durationMs = item.durationMs.takeIf { it > 0L },
                settings = settings
            ) ?: return@withContext Result.failure(Exception("Could not load audio stream."))

            val syntheticId = -abs(item.videoUrl.hashCode()).toLong().coerceAtLeast(1L)
            Result.success(
                Track(
                    id = syntheticId,
                    uri = candidate.downloadUrl,
                    title = item.title,
                    artist = item.artist,
                    album = "",
                    albumId = 0L,
                    artworkUri = candidate.coverUrl ?: item.thumbnailUrl,
                    durationMs = item.durationMs,
                    mimeType = if (candidate.isHls) "application/x-mpegURL" else null,
                    source = TrackSource.DOWNLOADED
                )
            )
        }

    suspend fun downloadTrack(request: DownloadRequest): Result<Track> = withContext(Dispatchers.IO) {
        requestsByKey.putIfAbsent(request.key, request)
        _entries.update { map ->
            if (map.containsKey(request.key)) map else map + (
                request.key to DownloadQueueEntry(
                    key = request.key,
                    title = request.title,
                    artist = request.artist,
                    album = request.album,
                    coverUrl = request.coverUrl,
                    state = TrackDownloadState.Searching,
                    addedAtMs = System.currentTimeMillis()
                )
            )
        }
        updateState(request.key, TrackDownloadState.Searching)

        val dedupKey = libraryRepository.trackDedupKey(request.title, request.artist)
        var acquiredDedupKey = false
        if (dedupKey != "|") {
            if (!activeDownloadDedupKeys.add(dedupKey)) {
                var waitedMs = 0L
                while (dedupKey in activeDownloadDedupKeys && waitedMs < 45_000L) {
                    delay(250L)
                    waitedMs += 250L
                }
                val afterWait = libraryRepository.findDuplicateTrack(
                    title = request.title,
                    artist = request.artist,
                    durationMs = request.durationMs
                )
                if (afterWait != null) {
                    request.linkEntryId?.let { entryId ->
                        libraryRepository.linkEntryToTrack(entryId, afterWait.id)
                    }
                    updateState(request.key, TrackDownloadState.Done("Saved"))
                    return@withContext Result.success(afterWait)
                }
                acquiredDedupKey = activeDownloadDedupKeys.add(dedupKey)
            } else {
                acquiredDedupKey = true
            }
        }

        try {
        // Deduplicate before searching or downloading online.
        val existing = libraryRepository.findDuplicateTrack(
            title = request.title,
            artist = request.artist,
            durationMs = request.durationMs
        )
        if (existing != null) {
            request.linkEntryId?.let { entryId ->
                libraryRepository.linkEntryToTrack(entryId, existing.id)
            }
            updateState(request.key, TrackDownloadState.Done("Saved"))
            return@withContext Result.success(existing)
        }

        val settings = settingsRepository.settings.first()

        coroutineScope {
            // Start cover art and lyrics lookups in parallel with audio search & download.
            val enrichedArtDeferred = async {
                runCatching { coverArtResolver.findArtwork(request.title, request.artist) }.getOrNull()
            }
            val lyricsDeferred = async {
                runCatching { lyricsResolver.findLyrics(request.title, request.artist, request.durationMs) }.getOrNull()
            }

            val directUrl = request.directVideoUrl
            val isDysprixDirect = directUrl?.startsWith(DysprixImportProvider.TRACK_SCHEME_PREFIX) == true
            val isYandexDirect = directUrl?.startsWith(YandexMusicImportProvider.TRACK_SCHEME_PREFIX) == true
            val initialCandidate = when {
                isDysprixDirect -> dysprixImportProvider.resolveDirectTrack(
                    trackId = directUrl!!.removePrefix(DysprixImportProvider.TRACK_SCHEME_PREFIX),
                    title = request.title,
                    artist = request.artist,
                    coverUrl = request.coverUrl
                )
                isYandexDirect -> yandexMusicImportProvider.resolveDirectTrack(
                    trackId = directUrl!!.removePrefix(YandexMusicImportProvider.TRACK_SCHEME_PREFIX),
                    title = request.title,
                    artist = request.artist,
                    coverUrl = request.coverUrl,
                    highQuality = settings.highAudioQuality
                )
                !directUrl.isNullOrBlank() -> youTubeAudioEngine.resolveAudioStream(
                    videoUrl = directUrl,
                    title = request.title,
                    artist = request.artist,
                    coverUrl = request.coverUrl,
                    highQuality = settings.highAudioQuality
                ) ?: dysprixImportProvider.searchDirectAudioCandidate(
                    title = request.title,
                    artist = request.artist,
                    durationMs = request.durationMs
                ) ?: yandexMusicImportProvider.searchDirectAudioCandidate(
                    title = request.title,
                    artist = request.artist,
                    durationMs = request.durationMs,
                    highQuality = settings.highAudioQuality
                ) ?: youTubeAudioEngine.searchAndResolveBestMatch(
                    title = request.title,
                    artist = request.artist,
                    durationMs = request.durationMs,
                    highQuality = settings.highAudioQuality
                ) ?: audiusResolver.searchBestMatch(
                    title = request.title,
                    artist = request.artist,
                    durationMs = request.durationMs,
                    settings = settings
                )
                else -> dysprixImportProvider.searchDirectAudioCandidate(
                    title = request.title,
                    artist = request.artist,
                    durationMs = request.durationMs
                ) ?: yandexMusicImportProvider.searchDirectAudioCandidate(
                    title = request.title,
                    artist = request.artist,
                    durationMs = request.durationMs,
                    highQuality = settings.highAudioQuality
                ) ?: youTubeAudioEngine.searchAndResolveBestMatch(
                    title = request.title,
                    artist = request.artist,
                    durationMs = request.durationMs,
                    highQuality = settings.highAudioQuality
                ) ?: audiusResolver.searchBestMatch(
                    title = request.title,
                    artist = request.artist,
                    durationMs = request.durationMs,
                    settings = settings
                )
            }

            if (initialCandidate == null) {
                enrichedArtDeferred.cancel()
                lyricsDeferred.cancel()
                if (youTubeAudioEngine.isYouTubeTemporarilyBlocked()) {
                    Log.w(TAG, "YouTube blocked IP while searching: ${request.artist} - ${request.title}")
                    updateState(request.key, TrackDownloadState.Failed("YouTube blocked IP"))
                    return@coroutineScope Result.failure(Exception("YouTube blocked IP"))
                }
                Log.w(TAG, "Not found: ${request.artist} - ${request.title}")
                updateState(request.key, TrackDownloadState.NotFound)
                return@coroutineScope Result.failure(Exception("Track not found."))
            }

            var candidate = initialCandidate
            try {
                updateState(request.key, TrackDownloadState.Downloading(0.05f))
                var savedResult = runCatching { streamToDeviceStorage(candidate, request) }.getOrNull()
                // Retry once via alternate source if the first direct link expired or returned 403/404.
                if (savedResult == null && !isDysprixDirect) {
                    val fallbackCandidate = youTubeAudioEngine.searchAndResolveBestMatch(
                        title = request.title,
                        artist = request.artist,
                        durationMs = request.durationMs,
                        highQuality = settings.highAudioQuality
                    )?.takeIf { it.downloadUrl != candidate.downloadUrl }
                        ?: audiusResolver.searchBestMatch(
                            title = request.title,
                            artist = request.artist,
                            durationMs = request.durationMs,
                            settings = settings
                        )
                    if (fallbackCandidate != null) {
                        candidate = fallbackCandidate
                        savedResult = streamToDeviceStorage(candidate, request)
                    }
                }
                val finalSaved = savedResult ?: run {
                    enrichedArtDeferred.cancel()
                    lyricsDeferred.cancel()
                    Log.w(TAG, "Save failed (${candidate.sourceName}): ${request.artist} - ${request.title}")
                    updateState(request.key, TrackDownloadState.Failed("Could not save file"))
                    return@coroutineScope Result.failure(Exception("Could not save file."))
                }
                val (savedUri, exactDurationMs) = finalSaved

                val enrichedArt = withTimeoutOrNull(6_000L) { enrichedArtDeferred.await() }
                val explicitAlbumCover = request.coverUrl?.takeIf { !it.isNullOrBlank() && !request.album.isNullOrBlank() }
                val primaryCoverUrl = explicitAlbumCover ?: enrichedArt?.coverUrl ?: request.coverUrl
                val fallbackCoverUrl = if (explicitAlbumCover != null) {
                    enrichedArt?.coverUrl ?: candidate.coverUrl
                } else {
                    request.coverUrl ?: candidate.coverUrl
                }
                val persistCovers = settings.saveArtworkLocally
                val coverBytes = if (persistCovers) {
                    withTimeoutOrNull(12_000L) {
                        coverArtResolver.downloadBestCoverBytes(
                            primaryUrl = primaryCoverUrl,
                            fallbackUrl = fallbackCoverUrl
                        )
                    }
                } else {
                    null
                }
                val lyrics = candidate.directLyrics?.takeIf { it.isNotBlank() }
                    ?: withTimeoutOrNull(2_500L) { lyricsDeferred.await() }
                val track = libraryRepository.importDownloadedTrack(
                    uri = savedUri,
                    title = request.title,
                    artist = request.artist,
                    album = request.album ?: enrichedArt?.album,
                    fallbackDurationMs = exactDurationMs?.takeIf { it > 0L } ?: request.durationMs,
                    coverBytes = coverBytes,
                    lyrics = lyrics,
                    persistCoverLocally = persistCovers,
                    remoteArtworkUrl = primaryCoverUrl ?: fallbackCoverUrl
                ) ?: run {
                    Log.w(TAG, "Index failed: $savedUri")
                    updateState(request.key, TrackDownloadState.Failed("Indexing failed"))
                    return@coroutineScope Result.failure(Exception("Indexing failed."))
                }

                if (persistCovers && request.artist.isNotBlank()) {
                    scope.launch {
                        runCatching { artistInfoResolver.getArtistProfile(request.artist) }
                    }
                }

                val linkEntryId = request.linkEntryId
                if (linkEntryId != null) {
                    libraryRepository.linkEntryToTrack(linkEntryId, track.id)
                }
                updateState(request.key, TrackDownloadState.Done(candidate.sourceName))
                Result.success(track)
            } catch (e: Exception) {
                enrichedArtDeferred.cancel()
                lyricsDeferred.cancel()
                Log.w(TAG, "Download error (${candidate.sourceName}): ${request.artist} - ${request.title}: ${e.message}")
                updateState(request.key, TrackDownloadState.Failed(e.message))
                Result.failure(e)
            }
        }
        } finally {
            if (acquiredDedupKey) {
                activeDownloadDedupKeys.remove(dedupKey)
            }
        }
    }

    suspend fun searchReplacementCandidates(query: String): Result<List<OnlineSearchResult>> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return@withContext Result.success(emptyList())
            val auth = settingsRepository.serviceAuth.first()
            val combined = LinkedHashMap<String, OnlineSearchResult>()
            var lastError: Throwable? = null
            if (auth.dysprixApiKey.isNotBlank()) {
                runCatching { dysprixImportProvider.searchCatalog(trimmed) }
                    .onSuccess { list -> list.forEach { combined.putIfAbsent(it.videoUrl, it) } }
                    .onFailure { lastError = it }
            }
            if (auth.yandexToken.isNotBlank()) {
                runCatching { yandexMusicImportProvider.searchCatalog(trimmed) }
                    .onSuccess { list -> list.forEach { combined.putIfAbsent(it.videoUrl, it) } }
                    .onFailure { lastError = it }
            }
            youTubeAudioEngine.searchTracks(trimmed, limit = 20).fold(
                onSuccess = { list -> list.forEach { combined.putIfAbsent(it.videoUrl, it) } },
                onFailure = { if (combined.isEmpty()) lastError = it }
            )
            if (combined.isEmpty() && lastError != null) {
                Result.failure(lastError)
            } else {
                Result.success(combined.values.toList())
            }
        }

    suspend fun replaceTrackAudio(
        existingTrack: Track,
        selected: OnlineSearchResult
    ): Result<Track> = withContext(Dispatchers.IO) {
        val settings = settingsRepository.settings.first()
        val isDysprixDirect = selected.videoUrl.startsWith(DysprixImportProvider.TRACK_SCHEME_PREFIX)
        val isYandexDirect = selected.videoUrl.startsWith(YandexMusicImportProvider.TRACK_SCHEME_PREFIX)
        val candidate = when {
            isDysprixDirect -> dysprixImportProvider.resolveDirectTrack(
                trackId = selected.videoUrl.removePrefix(DysprixImportProvider.TRACK_SCHEME_PREFIX),
                title = existingTrack.title,
                artist = existingTrack.artist,
                coverUrl = selected.thumbnailUrl
            )
            isYandexDirect -> yandexMusicImportProvider.resolveDirectTrack(
                trackId = selected.videoUrl.removePrefix(YandexMusicImportProvider.TRACK_SCHEME_PREFIX),
                title = existingTrack.title,
                artist = existingTrack.artist,
                coverUrl = selected.thumbnailUrl,
                highQuality = settings.highAudioQuality
            )
            else -> youTubeAudioEngine.resolveAudioStream(
                videoUrl = selected.videoUrl,
                title = existingTrack.title,
                artist = existingTrack.artist,
                coverUrl = selected.thumbnailUrl,
                highQuality = settings.highAudioQuality
            )
        } ?: return@withContext Result.failure(Exception("Could not extract audio stream."))

        val nowSuffix = "r${System.currentTimeMillis() % 100_000L}"
        val replaceKey = "replace_${existingTrack.id}_${System.currentTimeMillis()}"
        val request = DownloadRequest(
            key = replaceKey,
            title = existingTrack.title,
            artist = existingTrack.artist,
            album = existingTrack.album.ifBlank { null },
            durationMs = selected.durationMs.takeIf { it > 0L },
            directVideoUrl = selected.videoUrl,
            coverUrl = selected.thumbnailUrl
        )
        val saved = runCatching {
            streamToDeviceStorage(candidate, request, fileNameSuffix = nowSuffix)
        }.getOrNull()
            ?: return@withContext Result.failure(Exception("Could not save audio file."))
        val (savedUri, exactDurationMs) = saved
        val replaced = libraryRepository.replaceTrackFile(
            existingTrack = existingTrack,
            newUri = savedUri,
            newSource = TrackSource.DOWNLOADED,
            folderName = "Koda",
            fallbackDurationMs = exactDurationMs ?: selected.durationMs.takeIf { it > 0L }
        )
        if (replaced.isFailure) {
            runCatching { context.contentResolver.delete(savedUri, null, null) }
        }
        replaced
    }

    fun clearStatus(key: String) {
        _downloads.update { it - key }
    }

    private fun updateState(key: String, state: TrackDownloadState) {
        _downloads.update { it + (key to state) }
        _entries.update { map ->
            val existing = map[key] ?: return@update map
            map + (key to existing.copy(state = state))
        }
    }

    private fun fetchCoverBytes(url: String?): ByteArray? {
        if (url.isNullOrBlank() || !url.startsWith("https://", ignoreCase = true)) return null
        val maxBytes = 5 * 1024 * 1024
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", KodaNewPipeDownloader.USER_AGENT)
                .build()
            coverClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body ?: return@use null
                if (body.contentLength() > maxBytes) return@use null
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(8 * 1024)
                var total = 0
                body.byteStream().use { input ->
                    while (true) {
                        val read = input.read(buf)
                        if (read < 0) break
                        total += read
                        if (total > maxBytes) return@use null
                        out.write(buf, 0, read)
                    }
                }
                out.toByteArray()
            }
        }.getOrNull()
    }

    private suspend fun streamToDeviceStorage(
        candidate: ResolvedAudioCandidate,
        request: DownloadRequest,
        fileNameSuffix: String? = null
    ): Pair<Uri, Long?>? {
        val ext = candidate.extension.lowercase().ifBlank { "m4a" }
        val safeFileName = buildSafeTrackFileName(request.artist, request.title, fileNameSuffix) + ".$ext"
        val mime = when (ext) {
            "m4a" -> "audio/mp4"
            "webm" -> "audio/webm"
            "opus" -> "audio/opus"
            "ogg" -> "audio/ogg"
            "flac" -> "audio/flac"
            else -> "audio/mpeg"
        }

        val tempHlsFile = if (candidate.isHls && ext == "m4a") {
            File(context.cacheDir, "koda_hls_${System.nanoTime()}.m4a")
        } else {
            null
        }

        try {
            if (tempHlsFile != null) {
                val downloadedOk = tempHlsFile.outputStream().use { tmpOut ->
                    writeHlsStream(candidate.downloadUrl, tmpOut, request.key, maxProgress = 0.90f)
                }
                if (!downloadedOk) return null
                updateState(request.key, TrackDownloadState.Downloading(0.95f))
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                // Clear stale untracked entry with the exact same name so MediaStore doesn't append (1).
                runCatching {
                    resolver.query(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        arrayOf(MediaStore.Audio.Media._ID),
                        "${MediaStore.Audio.Media.RELATIVE_PATH} LIKE ? AND ${MediaStore.Audio.Media.DISPLAY_NAME} = ?",
                        arrayOf("%Koda%", safeFileName),
                        null
                    )?.use { cursor ->
                        val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                        while (cursor.moveToNext()) {
                            val existingUri = ContentUris.withAppendedId(
                                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                                cursor.getLong(idCol)
                            )
                            if (libraryRepository.findTrackByUri(existingUri.toString()) == null) {
                                runCatching { resolver.delete(existingUri, null, null) }
                            }
                        }
                    }
                }
                val values = ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, safeFileName)
                    put(MediaStore.Audio.Media.TITLE, request.title)
                    if (request.artist.isNotBlank()) put(MediaStore.Audio.Media.ARTIST, request.artist)
                    if (!request.album.isNullOrBlank()) put(MediaStore.Audio.Media.ALBUM, request.album)
                    put(MediaStore.Audio.Media.MIME_TYPE, mime)
                    put(MediaStore.Audio.Media.IS_MUSIC, 1)
                    put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/Koda")
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values) ?: return null
                var exactDurationMs: Long? = null
                try {
                    val ok = if (tempHlsFile != null) {
                        var remuxed = false
                        runCatching {
                            resolver.openFileDescriptor(uri, "rw")?.use { pfd ->
                                exactDurationMs = remuxFmp4ToStandardMp4(tempHlsFile, pfd.fileDescriptor)
                                remuxed = exactDurationMs != null
                            }
                        }.onFailure {
                            Log.w(TAG, "fMP4 remux failed, falling back to raw copy: ${it.message}")
                        }
                        if (remuxed) {
                            true
                        } else {
                            resolver.openOutputStream(uri)?.use { out ->
                                tempHlsFile.inputStream().use { it.copyTo(out) }
                                true
                            } ?: false
                        }
                    } else {
                        resolver.openOutputStream(uri)?.use { out ->
                            if (candidate.isHls) {
                                writeHlsStream(candidate.downloadUrl, out, request.key)
                            } else {
                                writeProgressiveStream(candidate.downloadUrl, out, request.key, candidate.authHeader)
                            }
                        } ?: false
                    }
                    if (!ok) {
                        resolver.delete(uri, null, null)
                        return null
                    }
                    values.clear()
                    values.put(MediaStore.Audio.Media.IS_PENDING, 0)
                    exactDurationMs?.takeIf { it > 0L }?.let {
                        values.put(MediaStore.Audio.Media.DURATION, it)
                    }
                    resolver.update(uri, values, null, null)
                    return uri to exactDurationMs
                } catch (e: Exception) {
                    resolver.delete(uri, null, null)
                    throw e
                }
            } else {
                val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "Koda").apply { mkdirs() }
                val outFile = File(dir, safeFileName)
                var exactDurationMs: Long? = null
                val ok = try {
                    if (tempHlsFile != null) {
                        var remuxed = false
                        runCatching {
                            outFile.outputStream().use { fos ->
                                exactDurationMs = remuxFmp4ToStandardMp4(tempHlsFile, fos.fd)
                                remuxed = exactDurationMs != null
                            }
                        }
                        if (remuxed) {
                            true
                        } else {
                            tempHlsFile.copyTo(outFile, overwrite = true)
                            true
                        }
                    } else {
                        outFile.outputStream().use { out ->
                            if (candidate.isHls) {
                                writeHlsStream(candidate.downloadUrl, out, request.key)
                            } else {
                                writeProgressiveStream(candidate.downloadUrl, out, request.key, candidate.authHeader)
                            }
                        }
                    }
                } catch (e: Exception) {
                    outFile.delete()
                    throw e
                }
                return if (ok) Uri.fromFile(outFile) to exactDurationMs else {
                    outFile.delete()
                    null
                }
            }
        } finally {
            tempHlsFile?.delete()
        }
    }

    private fun remuxFmp4ToStandardMp4(inputFile: File, outputFd: FileDescriptor): Long? {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        return try {
            extractor.setDataSource(inputFile.absolutePath)
            var audioTrackIndex = -1
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(android.media.MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    break
                }
            }
            if (audioTrackIndex < 0) return null

            extractor.selectTrack(audioTrackIndex)
            val inputFormat = extractor.getTrackFormat(audioTrackIndex)
            muxer = MediaMuxer(outputFd, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val outTrackIndex = muxer.addTrack(inputFormat)
            muxer.start()

            val buffer = ByteBuffer.allocate(512 * 1024)
            val info = MediaCodec.BufferInfo()
            var maxPtsUs = 0L

            while (true) {
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                info.offset = 0
                info.size = sampleSize
                info.presentationTimeUs = extractor.sampleTime.coerceAtLeast(0L)
                info.flags = if ((extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                    MediaCodec.BUFFER_FLAG_KEY_FRAME
                } else {
                    0
                }
                if (info.presentationTimeUs > maxPtsUs) {
                    maxPtsUs = info.presentationTimeUs
                }
                muxer.writeSampleData(outTrackIndex, buffer, info)
                extractor.advance()
            }

            muxer.stop()
            val headerDurMs = if (inputFormat.containsKey(android.media.MediaFormat.KEY_DURATION)) {
                inputFormat.getLong(android.media.MediaFormat.KEY_DURATION) / 1_000L
            } else 0L
            val muxDurMs = maxPtsUs / 1_000L
            maxOf(muxDurMs, headerDurMs).takeIf { it > 0L }
        } finally {
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun writeProgressiveStream(
        url: String,
        out: OutputStream,
        key: String,
        authHeader: String? = null
    ): Boolean {
        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", KodaNewPipeDownloader.USER_AGENT)
        if (!authHeader.isNullOrBlank()) {
            reqBuilder.header("Authorization", authHeader)
        }
        httpClient.newCall(reqBuilder.build()).execute().use { response ->
            if (!response.isSuccessful) return false
            val body = response.body ?: return false
            val totalBytes = body.contentLength()
            if (totalBytes <= 0L) {
                updateState(key, TrackDownloadState.Downloading(0.35f))
            }
            copyWithProgress(body.byteStream(), out, totalBytes, key)
            return true
        }
    }

    private fun writeHlsStream(
        playlistUrl: String,
        out: OutputStream,
        key: String,
        maxProgress: Float = 0.99f
    ): Boolean {
        val firstText = fetchText(playlistUrl) ?: return false
        var effectiveUrl = playlistUrl
        var mediaText = firstText
        if (HlsPlaylistParser.isMasterPlaylist(firstText)) {
            val variantUrl = HlsPlaylistParser.extractFirstVariantUrl(firstText, playlistUrl) ?: return false
            effectiveUrl = variantUrl
            mediaText = fetchText(variantUrl) ?: return false
        }

        val segments = HlsPlaylistParser.parseMediaSegments(mediaText, effectiveUrl)
        if (segments.isEmpty()) {
            throw IOException("Empty HLS playlist")
        }

        val buffer = ByteArray(16 * 1024)
        segments.forEachIndexed { idx, segUrl ->
            val segReq = Request.Builder()
                .url(segUrl)
                .header("User-Agent", KodaNewPipeDownloader.USER_AGENT)
                .build()
            httpClient.newCall(segReq).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("HLS segment HTTP ${resp.code}")
                val input = resp.body?.byteStream() ?: throw IOException("Empty HLS segment")
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    out.write(buffer, 0, read)
                }
            }
            val progress = (((idx + 1).toFloat() / segments.size.toFloat()) * maxProgress).coerceIn(0.05f, maxProgress)
            updateState(key, TrackDownloadState.Downloading(progress))
        }
        out.flush()
        return true
    }

    private fun fetchText(url: String): String? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", KodaNewPipeDownloader.USER_AGENT)
            .build()
        return httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) null else resp.body?.string()
        }
    }

    private fun copyWithProgress(
        input: java.io.InputStream,
        output: OutputStream,
        totalBytes: Long,
        key: String
    ) {
        val buffer = ByteArray(16 * 1024)
        var copied = 0L
        var lastPct = -1
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            output.write(buffer, 0, read)
            copied += read
            if (totalBytes > 0L) {
                val pct = ((copied * 100L) / totalBytes).toInt().coerceIn(0, 99)
                if (pct - lastPct >= 3) {
                    lastPct = pct
                    updateState(key, TrackDownloadState.Downloading(pct / 100f))
                }
            }
        }
        output.flush()
    }

    companion object {
        private const val TAG = "KodaAudio"
        private const val MAX_NORMAL_WORKERS = 2
    }
}

internal fun buildSafeTrackFileName(artist: String, title: String, suffix: String? = null): String {
    val cleanPart: (String) -> String = { raw ->
        raw.replace(Regex("""[\\/:*?"<>|]"""), "_")
            .trim()
            .trimStart('.', ' ')
            .trimEnd('.', ' ')
            .replace(Regex("""\s+"""), " ")
    }
    val safeArtist = cleanPart(artist.ifBlank { "Track" }).take(44).trimEnd('.', ' ', ',')
    val safeTitle = cleanPart(title).take(46).trimEnd('.', ' ')
    val base = when {
        safeArtist.isNotEmpty() && safeTitle.isNotEmpty() -> "$safeArtist - $safeTitle"
        safeTitle.isNotEmpty() -> safeTitle
        safeArtist.isNotEmpty() -> safeArtist
        else -> "koda_track"
    }
    val withSuffix = if (!suffix.isNullOrBlank()) "$base ($suffix)" else base
    return withSuffix.trimStart('.', ' ').trimEnd('.', ' ').ifBlank { "koda_track" }
}
