package com.omako.asmr.ui.screens.downloads

import com.omako.asmr.data.repository.OfflineWorkBundle
import com.omako.asmr.domain.model.TrackNodeType
import com.omako.asmr.domain.model.VoiceActor
import com.omako.asmr.domain.model.WorkItem
import com.omako.asmr.domain.model.WorkTag
import com.omako.asmr.domain.model.WorkTrackNode
import org.junit.Assert.assertEquals
import org.junit.Test

class OfflineFilterTest {

    private fun sampleBundle(
        id: Long,
        rj: String,
        title: String,
        circle: String = "Circle",
        rating: Double = 4.5,
        releaseDate: String = "2024-01-01",
        hasSubtitle: Boolean = false,
        vas: List<String> = emptyList(),
        tags: List<String> = emptyList(),
        trackCount: Int = 2
    ): OfflineWorkBundle {
        val tracks = (1..trackCount).map { i ->
            WorkTrackNode(
                id = "offline:$id:track$i.mp3",
                title = "track$i.mp3",
                type = TrackNodeType.AUDIO,
                relPath = "track$i.mp3"
            )
        }
        return OfflineWorkBundle(
            work = WorkItem(
                id = id,
                rjCode = rj,
                title = title,
                circleName = circle,
                releaseDate = releaseDate,
                rating = rating,
                hasSubtitle = hasSubtitle,
                vas = vas.map { VoiceActor(name = it) },
                tags = tags.mapIndexed { idx, name -> WorkTag(id = (idx + 1).toLong(), name = name) },
                isOffline = true
            ),
            tree = tracks,
            audioTracks = tracks,
            folderPathOrUri = "/downloads/$rj",
            savedRelPaths = tracks.map { it.relPath }.toSet()
        )
    }

    private val corpus = listOf(
        sampleBundle(
            id = 100L,
            rj = "RJ000100",
            title = "Alpha Whisper",
            circle = "Studio A",
            rating = 4.9,
            releaseDate = "2025-02-01",
            hasSubtitle = true,
            vas = listOf("Akari"),
            tags = listOf("Whisper"),
            trackCount = 5
        ),
        sampleBundle(
            id = 200L,
            rj = "RJ000200",
            title = "Beta Rain",
            circle = "Studio B",
            rating = 4.2,
            releaseDate = "2023-05-10",
            hasSubtitle = false,
            vas = listOf("Hana"),
            tags = listOf("Rain", "Sleep"),
            trackCount = 2
        ),
        sampleBundle(
            id = 300L,
            rj = "RJ000300",
            title = "Gamma Shrine",
            circle = "Studio A",
            rating = 4.7,
            releaseDate = "2026-01-15",
            hasSubtitle = true,
            vas = listOf("Akari", "Sora"),
            tags = listOf("Ear Cleaning"),
            trackCount = 8
        )
    )

    @Test
    fun filtersBySubtitleVaTagAndQuery() {
        val subOnly = filterAndSortOfflineWorks(
            corpus,
            OfflineFilterState(subtitledOnly = true)
        )
        assertEquals(listOf(300L, 100L), subOnly.map { it.work.id })

        val byVa = filterAndSortOfflineWorks(
            corpus,
            OfflineFilterState(selectedVa = "Hana")
        )
        assertEquals(listOf(200L), byVa.map { it.work.id })

        val byTag = filterAndSortOfflineWorks(
            corpus,
            OfflineFilterState(selectedTag = "Ear Cleaning")
        )
        assertEquals(listOf(300L), byTag.map { it.work.id })

        val byTranslatedTitle = filterAndSortOfflineWorks(
            corpus,
            OfflineFilterState(query = "Kuil Terjemahan"),
            translatedMap = mapOf("Gamma Shrine" to "Kuil Terjemahan Malam")
        )
        assertEquals(listOf(300L), byTranslatedTitle.map { it.work.id })
    }

    @Test
    fun sortsByRatingTitleTracksAndReleaseDate() {
        val byRatingDesc = filterAndSortOfflineWorks(
            corpus,
            OfflineFilterState(sortOrder = OfflineSortOrder.RATING, sortDesc = true)
        )
        assertEquals(listOf(100L, 300L, 200L), byRatingDesc.map { it.work.id })

        val byTitleAsc = filterAndSortOfflineWorks(
            corpus,
            OfflineFilterState(sortOrder = OfflineSortOrder.TITLE, sortDesc = false)
        )
        assertEquals(listOf(100L, 200L, 300L), byTitleAsc.map { it.work.id })

        val byTracksDesc = filterAndSortOfflineWorks(
            corpus,
            OfflineFilterState(sortOrder = OfflineSortOrder.TRACKS, sortDesc = true)
        )
        assertEquals(listOf(300L, 100L, 200L), byTracksDesc.map { it.work.id })

        val byReleaseAsc = filterAndSortOfflineWorks(
            corpus,
            OfflineFilterState(sortOrder = OfflineSortOrder.RELEASE, sortDesc = false)
        )
        assertEquals(listOf(200L, 100L, 300L), byReleaseAsc.map { it.work.id })
    }
}
