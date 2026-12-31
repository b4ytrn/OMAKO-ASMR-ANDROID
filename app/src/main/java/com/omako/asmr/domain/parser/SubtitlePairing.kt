package com.omako.asmr.domain.parser

import com.omako.asmr.domain.model.TrackNodeType
import com.omako.asmr.domain.model.WorkTrackNode

object SubtitlePairing {
    private val audioExtensions = setOf("mp3", "flac", "wav", "m4a", "aac", "ogg", "opus", "wma", "alac")
    private val subtitleExtensions = setOf("lrc", "vtt", "srt")
    private val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
    private val textExtensions = setOf("txt", "md", "log", "nfo", "json", "lrc", "vtt", "srt")

    private val noiseSuffixes = listOf(
        ".ja", ".jp", ".en", ".id", ".zh", ".cn", ".zh-cn", ".zh-tw",
        "_ja", "_jp", "_en", "_id", "_sub", "-sub", "(sub)", "[sub]"
    )

    private val langSuffixMap = mapOf(
        ".ja" to "ja", ".jp" to "ja", "_ja" to "ja", "_jp" to "ja",
        ".en" to "en", "_en" to "en",
        ".id" to "id", "_id" to "id",
        ".zh" to "zh", ".cn" to "zh", ".zh-cn" to "zh", ".zh-tw" to "zh"
    )

    fun isAudioFile(name: String): Boolean = name.substringAfterLast('.', "").lowercase() in audioExtensions
    fun isSubtitleFile(name: String): Boolean = name.substringAfterLast('.', "").lowercase() in subtitleExtensions
    fun isImageFile(name: String): Boolean = name.substringAfterLast('.', "").lowercase() in imageExtensions
    fun isTextFile(name: String): Boolean = name.substringAfterLast('.', "").lowercase() in textExtensions

    fun normalizeStem(fileName: String): String {
        var stem = fileName.substringAfterLast('/').substringAfterLast('\\')
        var dotIdx = stem.lastIndexOf('.')
        if (dotIdx > 0) {
            val ext = stem.substring(dotIdx + 1).lowercase()
            if (ext in audioExtensions || ext in subtitleExtensions) {
                stem = stem.substring(0, dotIdx)
            }
        }
        // Strip secondary language/noise extension like track01.id.lrc -> track01
        val lower = stem.lowercase().trim()
        var cleaned = lower
        for (suffix in noiseSuffixes) {
            if (cleaned.endsWith(suffix) && cleaned.length > suffix.length + 1) {
                cleaned = cleaned.removeSuffix(suffix)
                break
            }
        }
        return cleaned
            .replace(Regex("[\\s_\\-·・]+"), "")
            .trim()
    }

    fun pairSubtitles(rootNodes: List<WorkTrackNode>): List<WorkTrackNode> {
        val allAudios = mutableListOf<WorkTrackNode>()
        val allSubs = mutableListOf<WorkTrackNode>()

        fun collect(nodes: List<WorkTrackNode>) {
            for (node in nodes) {
                if (node.type == TrackNodeType.AUDIO) {
                    allAudios.add(node)
                } else if (isSubtitleFile(node.title)) {
                    allSubs.add(node)
                }
                if (node.children.isNotEmpty()) collect(node.children)
            }
        }
        collect(rootNodes)

        if (allAudios.isEmpty() || allSubs.isEmpty()) return rootNodes

        val subMeta = allSubs
            .map { sub -> Triple(sub, parentDir(sub.relPath), normalizeStem(sub.title)) }
            .sortedBy { (sub, _, _) -> if (hasNoiseSuffix(sub.title)) 1 else 0 }

        val pairedByAudioId = mutableMapOf<String, WorkTrackNode>()
        val langMapByAudioId = mutableMapOf<String, Map<String, String>>()
        for (audio in allAudios) {
            val audioDir = parentDir(audio.relPath)
            val audioStem = normalizeStem(audio.title)
            if (audioStem.isEmpty()) continue

            val sameFolderExacts = subMeta.filter { (_, dir, stem) ->
                dir == audioDir && stem == audioStem
            }
            val globalExacts = subMeta.filter { (_, _, stem) ->
                stem == audioStem
            }

            // Collect language-specific local subtitle variants (preferring same folder)
            val matchingForLang = sameFolderExacts.ifEmpty { globalExacts }
            if (matchingForLang.isNotEmpty()) {
                val langMap = linkedMapOf<String, String>()
                for ((sub, _, _) in matchingForLang) {
                    val uri = sub.localUri ?: continue
                    val lang = extractLanguageSuffix(sub.title) ?: continue
                    langMap.putIfAbsent(lang, uri)
                }
                if (langMap.isNotEmpty()) {
                    langMapByAudioId[audio.id] = langMap
                }
            }

            // 1. Exact normalized stem match in same folder
            val sameFolderExact = sameFolderExacts.firstOrNull()?.first
            if (sameFolderExact != null) {
                pairedByAudioId[audio.id] = sameFolderExact
                continue
            }

            // 2. Exact normalized stem match anywhere in work
            val globalExact = globalExacts.firstOrNull()?.first
            if (globalExact != null) {
                pairedByAudioId[audio.id] = globalExact
                continue
            }

            // 3. Unambiguous prefix/contains match
            val fuzzyMatches = subMeta.filter { (_, _, stem) ->
                stem.length >= 3 && audioStem.length >= 3 &&
                    (stem.startsWith(audioStem) || audioStem.startsWith(stem) ||
                        stem.contains(audioStem) || audioStem.contains(stem))
            }
            if (fuzzyMatches.size == 1) {
                pairedByAudioId[audio.id] = fuzzyMatches.first().first
            } else if (fuzzyMatches.size > 1) {
                val sameDirFuzzy = fuzzyMatches.filter { (_, dir, _) -> dir == audioDir }
                if (sameDirFuzzy.size == 1) {
                    pairedByAudioId[audio.id] = sameDirFuzzy.first().first
                }
            }
        }

        fun rewrite(nodes: List<WorkTrackNode>): List<WorkTrackNode> {
            return nodes.map { node ->
                val paired = if (node.type == TrackNodeType.AUDIO) pairedByAudioId[node.id] else null
                val langMap = if (node.type == TrackNodeType.AUDIO) langMapByAudioId[node.id] else null
                node.copy(
                    pairedSubtitleNode = paired ?: node.pairedSubtitleNode,
                    pairedLocalSubtitlesByLang = if (!langMap.isNullOrEmpty()) langMap else node.pairedLocalSubtitlesByLang,
                    children = if (node.children.isNotEmpty()) rewrite(node.children) else emptyList()
                )
            }
        }

        return rewrite(rootNodes)
    }

    fun extractLanguageSuffix(fileName: String): String? {
        var stem = fileName.substringAfterLast('/').substringAfterLast('\\')
        val dotIdx = stem.lastIndexOf('.')
        if (dotIdx > 0) {
            val ext = stem.substring(dotIdx + 1).lowercase()
            if (ext in audioExtensions || ext in subtitleExtensions) {
                stem = stem.substring(0, dotIdx)
            }
        }
        val lower = stem.lowercase().trim()
        for ((suffix, lang) in langSuffixMap) {
            if (lower.endsWith(suffix) && lower.length > suffix.length + 1) {
                return lang
            }
        }
        return null
    }

    private fun hasNoiseSuffix(fileName: String): Boolean {
        var stem = fileName.substringAfterLast('/').substringAfterLast('\\')
        val dotIdx = stem.lastIndexOf('.')
        if (dotIdx > 0) {
            val ext = stem.substring(dotIdx + 1).lowercase()
            if (ext in audioExtensions || ext in subtitleExtensions) {
                stem = stem.substring(0, dotIdx)
            }
        }
        val lower = stem.lowercase().trim()
        return noiseSuffixes.any { suffix -> lower.endsWith(suffix) && lower.length > suffix.length + 1 }
    }

    private fun parentDir(relPath: String): String {
        val norm = relPath.replace('\\', '/').trim('/')
        val idx = norm.lastIndexOf('/')
        return if (idx <= 0) "" else norm.substring(0, idx)
    }
}
