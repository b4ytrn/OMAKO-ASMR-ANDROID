package com.omako.asmr.data.remote

import com.omako.asmr.core.storage.StoragePathResolver
import com.omako.asmr.domain.parser.LrcDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URLEncoder
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

@Serializable
private data class CachedTranslationPayload(
    val sourceHash: String,
    val targetLang: String,
    val lines: List<String>
)

@Singleton
class GoogleTranslatorClient @Inject constructor(
    @Named("plainOkHttp") private val plainClient: OkHttpClient,
    private val storagePathResolver: StoragePathResolver
) {
    private val json = Json { ignoreUnknownKeys = true }

    // Concurrency of 2 for background downloaded subtitle translation jobs to avoid HTTP 429
    private val downloadTranslateSemaphore = Semaphore(2)
    // Concurrency of 3 for interactive/live translation batches
    private val liveBatchSemaphore = Semaphore(3)

    private val memoryTextCache = object : LinkedHashMap<String, String>(512, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean = size > 500
    }
    private val memoryLinesCache = object : LinkedHashMap<String, List<String>>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<String>>?): Boolean = size > 24
    }

    companion object {
        const val MAX_BATCH_LINES = 25
        const val MAX_BATCH_CHARS = 1400
        const val BATCH_DELAY_MS = 120L
    }

    suspend fun translateDocument(
        doc: LrcDocument,
        targetLang: String,
        sourceKey: String,
        fromDownloadQueue: Boolean = false
    ): LrcDocument {
        if (targetLang == "off" || doc.lines.isEmpty()) return doc
        val lines = doc.lines.map { it.text }
        val block: suspend () -> List<String> = {
            translateLinesWithCache(lines = lines, targetLang = targetLang, cacheSalt = "lrc:$sourceKey")
        }
        val translated = if (fromDownloadQueue) {
            downloadTranslateSemaphore.withPermit { block() }
        } else {
            block()
        }
        return doc.withTranslations(translated)
    }

    suspend fun translateTexts(
        texts: List<String>,
        targetLang: String
    ): Map<String, String> = withContext(Dispatchers.IO) {
        if (targetLang == "off" || texts.isEmpty()) return@withContext emptyMap()
        val distinct = texts.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (distinct.isEmpty()) return@withContext emptyMap()

        val result = mutableMapOf<String, String>()
        val uncached = mutableListOf<String>()

        for (item in distinct) {
            val cached = readSingleTextCache(item, targetLang)
            if (cached != null) {
                result[item] = cached
            } else {
                uncached.add(item)
            }
        }

        if (uncached.isNotEmpty()) {
            val translated = translateBatchedWithStatus(uncached, sourceLang = "auto", targetLang = targetLang)
            uncached.forEachIndexed { idx, original ->
                val pair = translated.getOrNull(idx)
                val trans = pair?.first ?: original
                result[original] = trans
                if (pair?.second == true) {
                    writeSingleTextCache(original, targetLang, trans)
                }
            }
        }
        result
    }

    private suspend fun translateLinesWithCache(
        lines: List<String>,
        targetLang: String,
        cacheSalt: String
    ): List<String> = withContext(Dispatchers.IO) {
        val contentHash = sha256("$cacheSalt|${lines.joinToString("\n")}")
        readLinesCache(contentHash, targetLang)?.let { cached ->
            if (cached.size == lines.size) return@withContext cached
        }

        // Pivot optimization: if target is "id" and cached "en" exists, translate en -> id
        val (sourceLines, sourceLang) = if (targetLang == "id") {
            val enCached = readLinesCache(contentHash, "en")
            if (enCached != null && enCached.size == lines.size) {
                enCached to "en"
            } else {
                lines to "auto"
            }
        } else {
            lines to "auto"
        }

        val translatedPairs = translateBatchedWithStatus(sourceLines, sourceLang = sourceLang, targetLang = targetLang)
        val translated = translatedPairs.map { it.first }
        if (translated.size == lines.size && translatedPairs.any { it.second }) {
            writeLinesCache(contentHash, targetLang, translated)
        }
        return@withContext translated
    }

    private suspend fun translateBatchedWithStatus(
        lines: List<String>,
        sourceLang: String,
        targetLang: String
    ): List<Pair<String, Boolean>> = coroutineScope {
        if (lines.isEmpty()) return@coroutineScope emptyList()
        val batches = chunkLines(lines, MAX_BATCH_LINES, MAX_BATCH_CHARS)
        batches.mapIndexed { index, batch ->
            async(Dispatchers.IO) {
                liveBatchSemaphore.withPermit {
                    if (index > 0) delay(BATCH_DELAY_MS)
                    translateAlignedRecursive(batch, sourceLang, targetLang)
                }
            }
        }.awaitAll().flatten()
    }

    internal fun chunkLines(
        lines: List<String>,
        maxLines: Int = MAX_BATCH_LINES,
        maxChars: Int = MAX_BATCH_CHARS
    ): List<List<String>> {
        if (lines.isEmpty()) return emptyList()
        val batches = mutableListOf<List<String>>()
        var current = mutableListOf<String>()
        var charCount = 0

        for (line in lines) {
            val nextChars = charCount + line.length + if (current.isEmpty()) 0 else 1
            if (current.isNotEmpty() && (current.size >= maxLines || nextChars > maxChars)) {
                batches.add(current)
                current = mutableListOf()
                charCount = 0
            }
            current.add(line)
            charCount += line.length + 1
        }
        if (current.isNotEmpty()) {
            batches.add(current)
        }
        return batches
    }

    private suspend fun translateAlignedRecursive(
        lines: List<String>,
        sourceLang: String,
        targetLang: String
    ): List<Pair<String, Boolean>> {
        if (lines.isEmpty()) return emptyList()
        val joined = lines.joinToString("\n")
        val rawTranslated = requestTranslate(joined, sourceLang, targetLang)
        if (rawTranslated != null) {
            val split = rawTranslated.split('\n')
            if (split.size == lines.size) {
                return split.map { it to true }
            }
        }

        if (lines.size == 1) {
            return if (rawTranslated != null) {
                listOf(rawTranslated.replace("\n", " ") to true)
            } else {
                listOf(lines.first() to false)
            }
        }

        val mid = lines.size / 2
        val left = translateAlignedRecursive(lines.subList(0, mid), sourceLang, targetLang)
        delay(80L)
        val right = translateAlignedRecursive(lines.subList(mid, lines.size), sourceLang, targetLang)
        return left + right
    }

    private fun requestTranslate(text: String, sl: String, tl: String): String? {
        if (text.isBlank()) return text
        val encoded = URLEncoder.encode(text, "UTF-8")

        // Primary endpoint: clients5.google.com
        val primaryUrl =
            "https://clients5.google.com/translate_a/t?client=dict-chrome-ex&sl=$sl&tl=$tl&q=$encoded"
        executeTranslateGet(primaryUrl)?.let { body ->
            parseClients5Response(body)?.let { return it }
        }

        // Fallback endpoint: translate.googleapis.com
        val fallbackUrl =
            "https://translate.googleapis.com/translate_a/single?client=gtx&sl=$sl&tl=$tl&dt=t&q=$encoded"
        executeTranslateGet(fallbackUrl)?.let { body ->
            parseGtxResponse(body)?.let { return it }
        }
        return null
    }

    private fun executeTranslateGet(url: String): String? {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", AuthAndHostInterceptor.DESKTOP_USER_AGENT)
                .get()
                .build()
            plainClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string()
            }
        } catch (_: Throwable) {
            null
        }
    }

    internal fun parseClients5Response(raw: String): String? {
        return runCatching {
            val elem = json.parseToJsonElement(raw)
            extractClients5Text(elem)
        }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    private fun extractClients5Text(elem: JsonElement): String? {
        return when (elem) {
            is JsonPrimitive -> elem.contentOrNull
            is JsonArray -> {
                if (elem.isEmpty()) return null
                val first = elem[0]
                if (first is JsonPrimitive) {
                    first.contentOrNull
                } else {
                    elem.mapNotNull { item ->
                        when (item) {
                            is JsonArray -> (item.firstOrNull() as? JsonPrimitive)?.contentOrNull
                            is JsonPrimitive -> item.contentOrNull
                            else -> null
                        }
                    }.joinToString("").takeIf { it.isNotEmpty() }
                }
            }
            else -> null
        }
    }

    internal fun parseGtxResponse(raw: String): String? {
        return runCatching {
            val root = json.parseToJsonElement(raw) as? JsonArray ?: return null
            val sentences = root.firstOrNull() as? JsonArray ?: return null
            val sb = StringBuilder()
            for (seg in sentences) {
                val arr = seg as? JsonArray ?: continue
                val piece = (arr.firstOrNull() as? JsonPrimitive)?.contentOrNull ?: continue
                sb.append(piece)
            }
            sb.toString().takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    private fun readLinesCache(contentHash: String, targetLang: String): List<String>? {
        val memKey = "${contentHash}_$targetLang"
        synchronized(memoryLinesCache) {
            memoryLinesCache[memKey]?.let { return it }
        }
        val file = File(storagePathResolver.getLrcCacheDir(), "$memKey.json")
        if (!file.exists()) return null
        val loaded = runCatching {
            val payload = json.decodeFromString<CachedTranslationPayload>(file.readText())
            payload.lines
        }.getOrNull() ?: return null
        synchronized(memoryLinesCache) {
            memoryLinesCache[memKey] = loaded
        }
        return loaded
    }

    private fun writeLinesCache(contentHash: String, targetLang: String, lines: List<String>) {
        val memKey = "${contentHash}_$targetLang"
        synchronized(memoryLinesCache) {
            memoryLinesCache[memKey] = lines
        }
        val file = File(storagePathResolver.getLrcCacheDir(), "$memKey.json")
        runCatching {
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(json.encodeToString(CachedTranslationPayload(contentHash, targetLang, lines)))
            if (file.exists()) file.delete()
            tmp.renameTo(file)
        }
    }

    private fun readSingleTextCache(text: String, targetLang: String): String? {
        val hash = sha256("txt:$text")
        val memKey = "${hash}_$targetLang"
        synchronized(memoryTextCache) {
            memoryTextCache[memKey]?.let { return it }
        }
        val file = File(storagePathResolver.getLrcCacheDir(), "t_$memKey.json")
        if (!file.exists()) return null
        val loaded = runCatching {
            json.decodeFromString<CachedTranslationPayload>(file.readText()).lines.firstOrNull()
        }.getOrNull() ?: return null
        synchronized(memoryTextCache) {
            memoryTextCache[memKey] = loaded
        }
        return loaded
    }

    private fun writeSingleTextCache(text: String, targetLang: String, translated: String) {
        val hash = sha256("txt:$text")
        val memKey = "${hash}_$targetLang"
        synchronized(memoryTextCache) {
            memoryTextCache[memKey] = translated
        }
        val file = File(storagePathResolver.getLrcCacheDir(), "t_$memKey.json")
        runCatching {
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(json.encodeToString(CachedTranslationPayload(hash, targetLang, listOf(translated))))
            if (file.exists()) file.delete()
            tmp.renameTo(file)
        }
    }

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
