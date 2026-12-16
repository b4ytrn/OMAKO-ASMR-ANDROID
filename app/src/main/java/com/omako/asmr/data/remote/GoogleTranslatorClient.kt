package com.omako.asmr.data.remote

import com.omako.asmr.core.storage.StoragePathResolver
import com.omako.asmr.domain.parser.LrcDocument
import kotlinx.coroutines.Dispatchers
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

    companion object {
        const val MAX_BATCH_LINES = 25
        const val MAX_BATCH_CHARS = 1400
        const val BATCH_DELAY_MS = 250L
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
            val translated = translateBatched(uncached, sourceLang = "auto", targetLang = targetLang)
            uncached.forEachIndexed { idx, original ->
                val trans = translated.getOrNull(idx) ?: original
                result[original] = trans
                writeSingleTextCache(original, targetLang, trans)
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

        val translated = translateBatched(sourceLines, sourceLang = sourceLang, targetLang = targetLang)
        if (translated.size == lines.size) {
            writeLinesCache(contentHash, targetLang, translated)
        }
        translated
    }

    private suspend fun translateBatched(
        lines: List<String>,
        sourceLang: String,
        targetLang: String
    ): List<String> {
        if (lines.isEmpty()) return emptyList()
        val batches = chunkLines(lines, MAX_BATCH_LINES, MAX_BATCH_CHARS)
        val output = ArrayList<String>(lines.size)

        batches.forEachIndexed { index, batch ->
            if (index > 0) delay(BATCH_DELAY_MS)
            val translatedBatch = translateAlignedRecursive(batch, sourceLang, targetLang)
            output.addAll(translatedBatch)
        }
        return output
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
    ): List<String> {
        if (lines.isEmpty()) return emptyList()
        val joined = lines.joinToString("\n")
        val rawTranslated = requestTranslate(joined, sourceLang, targetLang)
        if (rawTranslated != null) {
            val split = rawTranslated.split('\n')
            if (split.size == lines.size) {
                return split
            }
        }

        if (lines.size == 1) {
            return listOf(rawTranslated?.replace("\n", " ") ?: lines.first())
        }

        val mid = lines.size / 2
        val left = translateAlignedRecursive(lines.subList(0, mid), sourceLang, targetLang)
        delay(100L)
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
        val file = File(storagePathResolver.getLrcCacheDir(), "${contentHash}_$targetLang.json")
        if (!file.exists()) return null
        return runCatching {
            val payload = json.decodeFromString<CachedTranslationPayload>(file.readText())
            payload.lines
        }.getOrNull()
    }

    private fun writeLinesCache(contentHash: String, targetLang: String, lines: List<String>) {
        val file = File(storagePathResolver.getLrcCacheDir(), "${contentHash}_$targetLang.json")
        runCatching {
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(json.encodeToString(CachedTranslationPayload(contentHash, targetLang, lines)))
            tmp.renameTo(file)
        }
    }

    private fun readSingleTextCache(text: String, targetLang: String): String? {
        val hash = sha256("txt:$text")
        val file = File(storagePathResolver.getLrcCacheDir(), "t_${hash}_$targetLang.json")
        if (!file.exists()) return null
        return runCatching {
            json.decodeFromString<CachedTranslationPayload>(file.readText()).lines.firstOrNull()
        }.getOrNull()
    }

    private fun writeSingleTextCache(text: String, targetLang: String, translated: String) {
        val hash = sha256("txt:$text")
        val file = File(storagePathResolver.getLrcCacheDir(), "t_${hash}_$targetLang.json")
        runCatching {
            file.writeText(json.encodeToString(CachedTranslationPayload(hash, targetLang, listOf(translated))))
        }
    }

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
