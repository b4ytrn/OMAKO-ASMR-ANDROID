package com.omako.asmr.ui.screens.history

import com.omako.asmr.domain.model.PlaybackHistoryItem
import org.junit.Assert.assertEquals
import org.junit.Test

class HistoryFilterTest {

    private fun sampleItem(
        workId: Long,
        rj: String,
        title: String,
        circle: String = "Circle",
        vas: List<String> = emptyList(),
        hasSubtitle: Boolean = false,
        rating: Double = 4.5,
        lastTrackTitle: String = "track01.mp3",
        positionMs: Long = 10_000L,
        durationMs: Long = 100_000L,
        playedAt: Long = 1000L
    ) = PlaybackHistoryItem(
        workId = workId,
        rjCode = rj,
        title = title,
        circleName = circle,
        vas = vas,
        mainCoverUrl = "",
        samCoverUrl = "",
        hasSubtitle = hasSubtitle,
        rating = rating,
        lastTrackTitle = lastTrackTitle,
        lastTrackRelPath = lastTrackTitle,
        positionMs = positionMs,
        durationMs = durationMs,
        playedAt = playedAt
    )

    private val items = listOf(
        sampleItem(
            workId = 1L,
            rj = "RJ000001",
            title = "Whisper Night",
            circle = "Studio A",
            vas = listOf("Akari"),
            hasSubtitle = true,
            rating = 4.9,
            lastTrackTitle = "01_Intro.mp3",
            positionMs = 98_000L,
            durationMs = 100_000L, // finished (>= 95%)
            playedAt = 3000L
        ),
        sampleItem(
            workId = 2L,
            rj = "RJ000002",
            title = "Rainy Shrine",
            circle = "Studio B",
            vas = listOf("Hana"),
            hasSubtitle = false,
            rating = 4.3,
            lastTrackTitle = "02_Rain.wav",
            positionMs = 30_000L,
            durationMs = 100_000L,
            playedAt = 5000L
        ),
        sampleItem(
            workId = 3L,
            rj = "RJ000003",
            title = "Sleep Cafe",
            circle = "Studio A",
            vas = listOf("Akari", "Sora"),
            hasSubtitle = true,
            rating = 4.7,
            lastTrackTitle = "03_Latte.mp3",
            positionMs = 50_000L,
            durationMs = 100_000L,
            playedAt = 1000L
        )
    )

    @Test
    fun filtersByOfflineSubtitledUnfinishedVaAndQuery() {
        val savedIds = setOf(1L, 3L)

        val offlineSub = filterAndSortHistoryItems(
            items = items,
            savedIds = savedIds,
            filter = HistoryFilterState(offlineOnly = true, subtitledOnly = true)
        )
        assertEquals(listOf(1L, 3L), offlineSub.map { it.workId })

        val unfinished = filterAndSortHistoryItems(
            items = items,
            savedIds = savedIds,
            filter = HistoryFilterState(unfinishedOnly = true)
        )
        assertEquals(listOf(2L, 3L), unfinished.map { it.workId })

        val byTrack = filterAndSortHistoryItems(
            items = items,
            savedIds = savedIds,
            filter = HistoryFilterState(query = "02_Rain")
        )
        assertEquals(listOf(2L), byTrack.map { it.workId })

        val byVa = filterAndSortHistoryItems(
            items = items,
            savedIds = savedIds,
            filter = HistoryFilterState(selectedVa = "Sora")
        )
        assertEquals(listOf(3L), byVa.map { it.workId })
    }

    @Test
    fun sortsByRecentTitleRatingAndProgress() {
        val byTitleAsc = filterAndSortHistoryItems(
            items = items,
            savedIds = emptySet(),
            filter = HistoryFilterState(sortOrder = HistorySortOrder.TITLE, sortDesc = false)
        )
        assertEquals(listOf(2L, 3L, 1L), byTitleAsc.map { it.workId })

        val byProgressDesc = filterAndSortHistoryItems(
            items = items,
            savedIds = emptySet(),
            filter = HistoryFilterState(sortOrder = HistorySortOrder.PROGRESS, sortDesc = true)
        )
        assertEquals(listOf(1L, 3L, 2L), byProgressDesc.map { it.workId })
    }
}
