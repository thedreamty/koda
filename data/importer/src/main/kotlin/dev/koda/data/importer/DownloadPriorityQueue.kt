package dev.koda.data.importer

import dev.koda.core.model.DownloadRequest

data class PendingDownloadItem(
    val request: DownloadRequest,
    val shouldPace: Boolean,
    val prioritized: Boolean = false,
    val addedAtMs: Long = 0L
)

class DownloadPriorityScheduler {
    private val items = ArrayList<PendingDownloadItem>()

    fun enqueue(item: PendingDownloadItem) {
        if (items.any { it.request.key == item.request.key }) return
        if (item.prioritized) {
            val insertIdx = items.indexOfFirst { !it.prioritized }
            if (insertIdx < 0) items.add(item) else items.add(insertIdx, item)
        } else {
            items.add(item)
        }
    }

    fun dequeueNext(): PendingDownloadItem? {
        if (items.isEmpty()) return null
        return items.removeAt(0)
    }

    fun promote(key: String): PendingDownloadItem? {
        val idx = items.indexOfFirst { it.request.key == key }
        if (idx < 0) return null
        return items.removeAt(idx).copy(prioritized = true)
    }

    fun remove(key: String): PendingDownloadItem? {
        val idx = items.indexOfFirst { it.request.key == key }
        if (idx < 0) return null
        return items.removeAt(idx)
    }

    fun contains(key: String): Boolean = items.any { it.request.key == key }

    fun clear(): List<PendingDownloadItem> {
        val copy = items.toList()
        items.clear()
        return copy
    }

    val size: Int
        get() = items.size
}
