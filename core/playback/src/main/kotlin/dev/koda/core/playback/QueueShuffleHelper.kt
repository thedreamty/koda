package dev.koda.core.playback

import dev.koda.core.model.Track
import kotlin.random.Random

object QueueShuffleHelper {
    fun shuffleAroundCurrent(
        queue: List<Track>,
        currentIndex: Int,
        random: Random = Random.Default
    ): List<Track> {
        if (queue.size <= 1) return queue
        val safeIdx = currentIndex.coerceIn(0, queue.lastIndex)
        val current = queue[safeIdx]
        val others = queue.filterIndexed { i, _ -> i != safeIdx }.shuffled(random)
        return listOf(current) + others
    }

    fun shuffleUpcoming(
        queue: List<Track>,
        currentIndex: Int,
        random: Random = Random.Default
    ): List<Track> {
        if (queue.size <= 1) return queue
        val safeIdx = currentIndex.coerceIn(0, queue.lastIndex)
        if (safeIdx >= queue.lastIndex) return queue
        val playedAndCurrent = queue.subList(0, safeIdx + 1)
        val upcomingShuffled = queue.subList(safeIdx + 1, queue.size).shuffled(random)
        return playedAndCurrent + upcomingShuffled
    }

    fun unshuffleAroundCurrent(
        originalQueue: List<Track>,
        currentQueue: List<Track>,
        currentTrackUri: String?
    ): Pair<List<Track>, Int> {
        if (currentQueue.isEmpty()) return emptyList<Track>() to 0
        if (originalQueue.isEmpty()) {
            val idx = currentQueue.indexOfFirst { it.uri == currentTrackUri }.coerceAtLeast(0)
            return currentQueue to idx
        }

        val remainingByUri = LinkedHashMap<String, ArrayDeque<Track>>()
        for (track in currentQueue) {
            remainingByUri.getOrPut(track.uri) { ArrayDeque() }.addLast(track)
        }

        val restored = ArrayList<Track>(currentQueue.size)
        for (orig in originalQueue) {
            val bucket = remainingByUri[orig.uri]
            if (bucket != null && bucket.isNotEmpty()) {
                restored.add(bucket.removeFirst())
            }
        }
        // Preserve tracks inserted while shuffle was active.
        for (track in currentQueue) {
            val bucket = remainingByUri[track.uri]
            if (bucket != null && bucket.isNotEmpty()) {
                restored.add(bucket.removeFirst())
            }
        }

        val newCurrentIndex = restored.indexOfFirst { it.uri == currentTrackUri }.coerceAtLeast(0)
        return restored to newCurrentIndex
    }
}
