package com.omako.asmr

import com.omako.asmr.domain.model.DownloadStatus
import com.omako.asmr.domain.model.DownloadTask
import com.omako.asmr.domain.model.TrackNodeType
import com.omako.asmr.download.BatchProgressTracker
import org.junit.Assert.assertEquals
import org.junit.Test

class BatchProgressTrackerTest {

    private fun task(id: String, status: DownloadStatus, done: Long, total: Long) = DownloadTask(
        id = id,
        workId = 1L,
        rjCode = "RJ000001",
        workTitle = "Test",
        trackTitle = id,
        relPath = id,
        fileType = TrackNodeType.AUDIO,
        downloadUrl = "https://example.com/$id",
        status = status,
        bytesDone = done,
        bytesTotal = total
    )

    @Test
    fun totalBatchBytesNeverShrinksWhenFileCompletes() {
        val tracker = BatchProgressTracker()
        val t1 = task("1.mp3", DownloadStatus.DOWNLOADING, 50L, 100L)
        val t2 = task("2.mp3", DownloadStatus.QUEUED, 0L, 200L)

        val p1 = tracker.getTotalProgress(listOf(t1, t2))
        assertEquals(2, p1.activeCount)
        assertEquals(50L, p1.doneBytes)
        assertEquals(300L, p1.totalBytes)

        // t1 completes (100/100)
        tracker.onTaskCompleted(100L, 100L)
        val t1Done = t1.copy(status = DownloadStatus.COMPLETED, bytesDone = 100L, bytesTotal = 100L)
        val t2Mid = t2.copy(status = DownloadStatus.DOWNLOADING, bytesDone = 50L, bytesTotal = 200L)

        val p2 = tracker.getTotalProgress(listOf(t1Done, t2Mid))
        assertEquals(1, p2.activeCount)
        assertEquals(150L, p2.doneBytes)
        // Total stays 300L (does NOT shrink to 200L!)
        assertEquals(300L, p2.totalBytes)
        assertEquals(50, p2.percent)

        // Add another work mid-batch
        val t3 = task("3.mp3", DownloadStatus.QUEUED, 0L, 100L)
        val p3 = tracker.getTotalProgress(listOf(t1Done, t2Mid, t3))
        assertEquals(2, p3.activeCount)
        assertEquals(150L, p3.doneBytes)
        assertEquals(400L, p3.totalBytes)

        // All finish -> activeCount == 0 and batch resets
        tracker.onTaskCompleted(200L, 200L)
        tracker.onTaskCompleted(100L, 100L)
        val p4 = tracker.getTotalProgress(
            listOf(
                t1Done,
                t2Mid.copy(status = DownloadStatus.COMPLETED, bytesDone = 200L),
                t3.copy(status = DownloadStatus.COMPLETED, bytesDone = 100L)
            )
        )
        assertEquals(0, p4.activeCount)
        assertEquals(0L, p4.doneBytes)
        assertEquals(0L, p4.totalBytes)
    }
}
