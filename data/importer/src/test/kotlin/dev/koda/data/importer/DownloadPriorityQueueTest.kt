package dev.koda.data.importer

import dev.koda.core.model.DownloadRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class DownloadPriorityQueueTest {
    private fun req(key: String) = DownloadRequest(key = key, title = "Track $key", artist = "Artist")

    @Test
    fun fifoOrderForNormalItems() {
        val scheduler = DownloadPriorityScheduler()
        scheduler.enqueue(PendingDownloadItem(req("a"), shouldPace = false, addedAtMs = 1))
        scheduler.enqueue(PendingDownloadItem(req("b"), shouldPace = false, addedAtMs = 2))
        scheduler.enqueue(PendingDownloadItem(req("c"), shouldPace = false, addedAtMs = 3))

        assertEquals("a", scheduler.dequeueNext()?.request?.key)
        assertEquals("b", scheduler.dequeueNext()?.request?.key)
        assertEquals("c", scheduler.dequeueNext()?.request?.key)
        assertNull(scheduler.dequeueNext())
    }

    @Test
    fun promoteExtractsQueuedItemWithoutDisturbingOthers() {
        val scheduler = DownloadPriorityScheduler()
        scheduler.enqueue(PendingDownloadItem(req("a"), shouldPace = false, addedAtMs = 1))
        scheduler.enqueue(PendingDownloadItem(req("b"), shouldPace = false, addedAtMs = 2))
        scheduler.enqueue(PendingDownloadItem(req("c"), shouldPace = false, addedAtMs = 3))

        val promoted = scheduler.promote("c")
        assertNotNull(promoted)
        assertEquals("c", promoted?.request?.key)
        assertEquals(true, promoted?.prioritized)
        assertEquals("a", scheduler.dequeueNext()?.request?.key)
        assertEquals("b", scheduler.dequeueNext()?.request?.key)
    }

    @Test
    fun prioritizedItemDequeuesAheadOfNormalItems() {
        val scheduler = DownloadPriorityScheduler()
        scheduler.enqueue(PendingDownloadItem(req("normal1"), shouldPace = false, addedAtMs = 1))
        scheduler.enqueue(PendingDownloadItem(req("normal2"), shouldPace = false, addedAtMs = 2))
        scheduler.enqueue(PendingDownloadItem(req("urgent"), shouldPace = false, prioritized = true, addedAtMs = 3))

        assertEquals("urgent", scheduler.dequeueNext()?.request?.key)
        assertEquals("normal1", scheduler.dequeueNext()?.request?.key)
        assertEquals("normal2", scheduler.dequeueNext()?.request?.key)
    }
}
