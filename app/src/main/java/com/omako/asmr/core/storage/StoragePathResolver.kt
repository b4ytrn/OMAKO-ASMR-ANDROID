package com.omako.asmr.core.storage

import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.documentfile.provider.DocumentFile
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject
import javax.inject.Singleton

object FilenameSanitizer {
    private val illegalRegex = Regex("[<>:\"/\\\\|?*\\u0000-\\u001F]")
    private val multiSpaceRegex = Regex("\\s+")

    fun sanitizeName(raw: String, maxLength: Int = 140): String {
        val cleaned = raw
            .replace(illegalRegex, "_")
            .replace(multiSpaceRegex, " ")
            .trim()
            .trim('.')
        val safe = if (cleaned.isEmpty()) "untitled" else cleaned
        return if (safe.length > maxLength) safe.substring(0, maxLength).trim() else safe
    }

    fun formatRjCode(workId: Long, sourceId: String? = null): String {
        val raw = sourceId?.trim().orEmpty()
        if (raw.startsWith("RJ", ignoreCase = true) && raw.length >= 8) {
            return raw.uppercase()
        }
        return if (workId >= 1_000_000L) {
            "RJ%08d".format(workId)
        } else {
            "RJ%06d".format(workId)
        }
    }

    fun workFolderName(rjCode: String, title: String): String {
        val sanitizedTitle = sanitizeName(title, maxLength = 120)
        return sanitizeName("[$rjCode] $sanitizedTitle", maxLength = 140)
    }

    fun sanitizeRelPathSegments(relPath: String): List<String> {
        return relPath
            .replace('\\', '/')
            .split('/')
            .map { it.trim() }
            .filter { it.isNotEmpty() && it != "." && it != ".." }
            .map { sanitizeName(it, maxLength = 120) }
    }
}

sealed interface StorageTarget {
    data class LocalFile(val file: File) : StorageTarget
    data class SafDocument(val document: DocumentFile, val uri: Uri) : StorageTarget
}

@Singleton
class StoragePathResolver @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun getDefaultDownloadsRoot(): File {
        @Suppress("DEPRECATION")
        val publicDownloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val target = File(publicDownloads, "OMAKO-ASMR")
        if (!target.exists() && !target.mkdirs()) {
            val fallback = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "OMAKO-ASMR")
            fallback.mkdirs()
            return fallback
        }
        return if (target.canWrite()) {
            target
        } else {
            val fallback = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "OMAKO-ASMR")
            fallback.mkdirs()
            fallback
        }
    }

    fun getCacheRoot(): File = File(context.cacheDir, "omako_data").apply { mkdirs() }
    fun getLrcCacheDir(): File = File(context.cacheDir, "lrc_cache").apply { mkdirs() }
    fun getCoverCacheDir(): File = File(context.cacheDir, "image_cache").apply { mkdirs() }

    fun getDirectorySizeBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    fun clearDirectory(dir: File) {
        if (!dir.exists()) return
        dir.listFiles()?.forEach { child ->
            if (child.isDirectory) child.deleteRecursively() else child.delete()
        }
    }

    fun resolveWorkFolderSaf(treeUriStr: String, workFolderName: String): DocumentFile? {
        if (treeUriStr.isBlank()) return null
        val treeUri = runCatching { Uri.parse(treeUriStr) }.getOrNull() ?: return null
        val root = DocumentFile.fromTreeUri(context, treeUri) ?: return null
        return root.findFile(workFolderName) ?: root.createDirectory(workFolderName)
    }

    fun resolveSubfolderSaf(workDir: DocumentFile, segments: List<String>): DocumentFile? {
        var current = workDir
        for (segment in segments) {
            current = current.findFile(segment) ?: current.createDirectory(segment) ?: return null
        }
        return current
    }

    fun openOutputStream(
        treeUriStr: String,
        workFolderName: String,
        relDirSegments: List<String>,
        fileName: String,
        mimeType: String = "application/octet-stream",
        append: Boolean = false
    ): OutputStream? {
        if (treeUriStr.isNotBlank()) {
            val workDoc = resolveWorkFolderSaf(treeUriStr, workFolderName) ?: return null
            val targetDir = resolveSubfolderSaf(workDoc, relDirSegments) ?: return null
            val existing = targetDir.findFile(fileName)
            val doc = if (existing != null && !append) {
                existing.delete()
                targetDir.createFile(mimeType, fileName)
            } else {
                existing ?: targetDir.createFile(mimeType, fileName)
            } ?: return null
            return context.contentResolver.openOutputStream(doc.uri, if (append) "wa" else "w")
        }

        var dir = File(getDefaultDownloadsRoot(), workFolderName)
        relDirSegments.forEach { seg -> dir = File(dir, seg) }
        dir.mkdirs()
        val file = File(dir, fileName)
        return file.outputStream().let {
            if (append) java.io.FileOutputStream(file, true) else it
        }
    }

    fun openInputStream(uri: Uri): InputStream? {
        return context.contentResolver.openInputStream(uri)
    }

    fun findLocalFileUri(
        treeUriStr: String,
        workFolderName: String,
        relDirSegments: List<String>,
        fileName: String
    ): Uri? {
        if (treeUriStr.isNotBlank()) {
            val treeUri = runCatching { Uri.parse(treeUriStr) }.getOrNull() ?: return null
            val root = DocumentFile.fromTreeUri(context, treeUri) ?: return null
            var cur = root.findFile(workFolderName) ?: return null
            for (seg in relDirSegments) {
                cur = cur.findFile(seg) ?: return null
            }
            return cur.findFile(fileName)?.uri
        }

        var dir = File(getDefaultDownloadsRoot(), workFolderName)
        relDirSegments.forEach { seg -> dir = File(dir, seg) }
        val file = File(dir, fileName)
        return if (file.exists() && file.isFile) Uri.fromFile(file) else null
    }
}
