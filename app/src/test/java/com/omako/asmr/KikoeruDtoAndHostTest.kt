package com.omako.asmr

import com.omako.asmr.core.config.HostNormalizer
import com.omako.asmr.data.remote.dto.PlaylistDto
import com.omako.asmr.data.remote.dto.TokenExtractor
import com.omako.asmr.data.remote.dto.WorksResponseDto
import com.omako.asmr.data.remote.dto.formatSystemPlaylistName
import com.omako.asmr.data.remote.dto.toDomain
import com.omako.asmr.data.repository.CatalogOrder
import com.omako.asmr.data.repository.CatalogRepository
import com.omako.asmr.domain.model.TrackNodeType
import com.omako.asmr.domain.model.WorkTrackNode
import com.omako.asmr.domain.parser.SubtitlePairing
import com.omako.asmr.domain.parser.TagLocalizer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KikoeruDtoAndHostTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    @Test
    fun hostNormalizationAndOfficialDetection() {
        assertEquals("https://api.asmr-200.com", HostNormalizer.normalize("api.asmr.one/"))
        assertEquals("https://api.asmr-200.com", HostNormalizer.normalize("https://api.asmr.one"))
        assertEquals("https://my.kikoeru.local:8888", HostNormalizer.normalize("my.kikoeru.local:8888/"))
        assertTrue(HostNormalizer.isOfficial("https://api.asmr-200.com"))
        assertTrue(HostNormalizer.isOfficial("https://api.asmr-300.com"))
        assertFalse(HostNormalizer.isOfficial("https://my.kikoeru.local"))
    }

    @Test
    fun queryParamMappingOfficialVsSelfHosted() {
        val official = CatalogRepository.buildCatalogQueryParams(
            isOfficial = true,
            order = CatalogOrder.CREATE_DATE,
            sortDesc = true,
            page = 2,
            subtitledOnly = true
        )
        assertEquals("create_date", official["order"])
        assertEquals("40", official["pageSize"])
        assertEquals("1", official["subtitle"])
        assertEquals("21", official["seed"])

        val selfHosted = CatalogRepository.buildCatalogQueryParams(
            isOfficial = false,
            order = CatalogOrder.CREATE_DATE,
            sortDesc = false,
            page = 1,
            subtitledOnly = true
        )
        assertEquals("release", selfHosted["order"])
        assertEquals("24", selfHosted["pageSize"])
        assertEquals("local", selfHosted["lyric"])
        assertFalse(selfHosted.containsKey("subtitle"))
    }

    @Test
    fun parseWorksDtoAndTokenRecursively() {
        val raw = """
            {
              "works": [
                {
                  "id": 123456,
                  "title": "Test ASMR Work",
                  "name": "TestCircle",
                  "vas": [{ "id": "2072e5eb-e1e1-5fbc-8af5-d118ef8c1d20", "name": "TestVA" }],
                  "rate_average_2dp": "4.85",
                  "dl_count": 500,
                  "has_subtitle": true
                }
              ],
              "pagination": { "currentPage": 1, "pageSize": 40, "totalCount": 1 }
            }
        """.trimIndent()
        val parsed = json.decodeFromString<WorksResponseDto>(raw)
        assertEquals(1, parsed.works.size)
        val item = parsed.works.first().toDomain("https://api.asmr-200.com")
        assertEquals("RJ123456", item.rjCode)
        assertEquals("TestCircle", item.circleName)
        assertEquals("TestVA", item.vas.first().name)
        assertEquals("2072e5eb-e1e1-5fbc-8af5-d118ef8c1d20", item.vas.first().id)
        assertEquals(4.85, item.rating, 0.001)
        assertTrue(item.hasSubtitle)

        val tokenPayload = json.parseToJsonElement("""{"data":{"nested":{"jwt":"abc.def.ghi"}}}""")
        assertEquals("abc.def.ghi", TokenExtractor.extractTokenRecursively(tokenPayload))
    }

    @Test
    fun systemPlaylistFormatting() {
        assertEquals("♥ Liked Works" to true, formatSystemPlaylistName("__sys_playlist_liked__"))
        assertEquals("♥ Liked Works" to true, formatSystemPlaylistName("__SYS_PLAYLIST_LIKED"))
        assertEquals("★ Marked Works" to true, formatSystemPlaylistName("__sys_playlist_marked__"))
        assertEquals("★ Marked Works" to true, formatSystemPlaylistName("__SYS_PLAYLIST_MARKED"))
        assertEquals("★ Sleep Favorites" to true, formatSystemPlaylistName("__sys_playlist_sleep_favorites__"))
        val dto = PlaylistDto(name = "__SYS_PLAYLIST_LIKED").toDomain("https://api.asmr-200.com")
        assertTrue(dto.isSystem)
        assertEquals("♥ Liked Works", dto.displayName)
    }

    @Test
    fun smartSubtitlePairingPrioritizesSameFolder() {
        val audioFolderA = WorkTrackNode(
            id = "a1", title = "01_Whisper.mp3", type = TrackNodeType.AUDIO,
            relPath = "MP3/01_Whisper.mp3", streamUrl = "https://x/a1"
        )
        val subFolderA = WorkTrackNode(
            id = "s1", title = "01_Whisper.lrc", type = TrackNodeType.TEXT,
            relPath = "MP3/01_Whisper.lrc", streamUrl = "https://x/s1"
        )
        val subFolderB = WorkTrackNode(
            id = "s2", title = "01_Whisper.vtt", type = TrackNodeType.TEXT,
            relPath = "Alt/01_Whisper.vtt", streamUrl = "https://x/s2"
        )
        val paired = SubtitlePairing.pairSubtitles(listOf(audioFolderA, subFolderA, subFolderB))
        assertEquals("s1", paired.first().pairedSubtitleNode?.id)
    }

    @Test
    fun subtitlePairingCollectsLocalTranslatedVariantsByLang() {
        val audio = WorkTrackNode(
            id = "a1",
            title = "01_Whisper.mp3",
            type = TrackNodeType.AUDIO,
            relPath = "MP3/01_Whisper.mp3",
            localUri = "file:///MP3/01_Whisper.mp3"
        )
        val origSub = WorkTrackNode(
            id = "s_orig",
            title = "01_Whisper.lrc",
            type = TrackNodeType.TEXT,
            relPath = "MP3/01_Whisper.lrc",
            localUri = "file:///MP3/01_Whisper.lrc"
        )
        val idSub = WorkTrackNode(
            id = "s_id",
            title = "01_Whisper.id.lrc",
            type = TrackNodeType.TEXT,
            relPath = "MP3/01_Whisper.id.lrc",
            localUri = "file:///MP3/01_Whisper.id.lrc"
        )

        val paired = SubtitlePairing.pairSubtitles(listOf(audio, idSub, origSub))
        val pairedAudio = paired.first()
        assertEquals("s_orig", pairedAudio.pairedSubtitleNode?.id)
        assertEquals("file:///MP3/01_Whisper.id.lrc", pairedAudio.pairedLocalSubtitlesByLang["id"])
        assertEquals("id", SubtitlePairing.extractLanguageSuffix("01_Whisper.id.lrc"))
        assertEquals(null, SubtitlePairing.extractLanguageSuffix("01_Whisper.lrc"))
    }

    @Test
    fun tagLocalizerMapsIdsAndNames() {
        assertEquals("Ear Cleaning", TagLocalizer.localize(442, ""))
        assertEquals("Ear Licking", TagLocalizer.localize(0, "耳舐め"))
        assertEquals("Binaural", TagLocalizer.localize(0, "バイノーラル/ダミヘ"))
        assertEquals("School / Academy", TagLocalizer.localize(0, "SCHOOL / ACADEMY"))
        assertEquals(497, TagLocalizer.findTagIdByName("asmr"))
        assertEquals(442, TagLocalizer.findTagIdByName("Ear Cleaning"))
        assertTrue(TagLocalizer.getAllTags().isNotEmpty())
    }
}
