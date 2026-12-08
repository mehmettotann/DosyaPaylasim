package com.mehmet.dosyapaylasim.storage

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream

data class SharedItem(
    val name: String,
    val relativePath: String,
    val isDirectory: Boolean,
    val size: Long,
    val lastModified: Long,
    val mimeType: String
)

interface ShareStorageProvider {
    fun displayName(): String
    fun isAccessible(): Boolean
    fun list(relativePath: String): List<SharedItem>?
    fun openInputStream(relativePath: String): Pair<InputStream, SharedItem>?
    fun resolveContentUri(context: Context, relativePath: String): Pair<Uri, String>?
    fun resolveLocalFilePath(relativePath: String): String? = null
    fun createOrReplaceFile(relativeDir: String, fileName: String, mimeType: String?): OutputStream?
    fun createDirectory(relativeDir: String, dirName: String): Boolean
    fun rename(relativePath: String, newName: String): Boolean
    fun move(sourceRelativePath: String, targetDirRelativePath: String): Boolean
    fun delete(relativePath: String): Boolean
}

object PathSanitizer {
    fun normalizeRelativePath(raw: String?): String? {
        if (raw.isNullOrBlank()) return ""
        val cleaned = raw.trim().replace('\\', '/')
        if (cleaned.contains('\u0000')) return null
        val segments = cleaned.split('/').filter { it.isNotEmpty() }
        for (seg in segments) {
            if (seg == "." || seg == ".." || seg.contains('\u0000')) {
                return null
            }
        }
        return segments.joinToString("/")
    }

    fun sanitizeName(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val name = raw.trim()
        if (name == "." || name == "..") return null
        if (name.contains('/') || name.contains('\\') || name.contains('\u0000')) return null
        if (name.any { it.code < 32 }) return null
        return name
    }

    fun guessMimeType(fileName: String): String {
        val dot = fileName.lastIndexOf('.')
        if (dot > 0 && dot < fileName.length - 1) {
            val ext = fileName.substring(dot + 1).lowercase()
            runCatching { MimeTypeMap.getSingleton()?.getMimeTypeFromExtension(ext) }
                .getOrNull()
                ?.let { return it }
            return when (ext) {
                "txt" -> "text/plain"
                "html", "htm" -> "text/html"
                "css" -> "text/css"
                "js" -> "application/javascript"
                "jpg", "jpeg" -> "image/jpeg"
                "png" -> "image/png"
                "gif" -> "image/gif"
                "webp" -> "image/webp"
                "pdf" -> "application/pdf"
                "mp4" -> "video/mp4"
                "mkv" -> "video/x-matroska"
                "mp3" -> "audio/mpeg"
                "wav" -> "audio/wav"
                "apk" -> "application/vnd.android.package-archive"
                "json" -> "application/json"
                "md" -> "text/markdown"
                "csv" -> "text/csv"
                "zip" -> "application/zip"
                "rar" -> "application/vnd.rar"
                "7z" -> "application/x-7z-compressed"
                else -> "application/octet-stream"
            }
        }
        return "application/octet-stream"
    }
}

class DirectFileStorageProvider(
    private val rootDir: File,
    private val label: String = rootDir.name.ifBlank { "İndirilenler" }
) : ShareStorageProvider {

    private val rootCanonical: String by lazy { rootDir.canonicalPath }

    override fun displayName(): String = label

    override fun isAccessible(): Boolean = rootDir.exists() && rootDir.isDirectory && rootDir.canRead()

    private fun resolveSafe(relativePath: String): File? {
        val norm = PathSanitizer.normalizeRelativePath(relativePath) ?: return null
        val target = if (norm.isEmpty()) rootDir else File(rootDir, norm)
        val canonical = runCatching { target.canonicalPath }.getOrNull() ?: return null
        if (canonical != rootCanonical && !canonical.startsWith(rootCanonical + File.separator)) {
            return null
        }
        return target
    }

    override fun list(relativePath: String): List<SharedItem>? {
        val norm = PathSanitizer.normalizeRelativePath(relativePath) ?: return null
        val dir = resolveSafe(norm) ?: return null
        if (!dir.exists() || !dir.isDirectory) return null
        val children = dir.listFiles() ?: emptyArray()
        return children
            .filter { !it.name.startsWith(".trashed-") }
            .map { file ->
                val childRel = if (norm.isEmpty()) file.name else "$norm/${file.name}"
                SharedItem(
                    name = file.name,
                    relativePath = childRel,
                    isDirectory = file.isDirectory,
                    size = if (file.isDirectory) 0L else file.length(),
                    lastModified = file.lastModified(),
                    mimeType = if (file.isDirectory) "inode/directory" else PathSanitizer.guessMimeType(file.name)
                )
            }
            .sortedWith(compareBy<SharedItem> { !it.isDirectory }.thenBy { it.name.lowercase() })
    }

    override fun openInputStream(relativePath: String): Pair<InputStream, SharedItem>? {
        val norm = PathSanitizer.normalizeRelativePath(relativePath) ?: return null
        if (norm.isEmpty()) return null
        val file = resolveSafe(norm) ?: return null
        if (!file.exists() || !file.isFile || !file.canRead()) return null
        val item = SharedItem(
            name = file.name,
            relativePath = norm,
            isDirectory = false,
            size = file.length(),
            lastModified = file.lastModified(),
            mimeType = PathSanitizer.guessMimeType(file.name)
        )
        return FileInputStream(file) to item
    }

    override fun resolveContentUri(context: Context, relativePath: String): Pair<Uri, String>? {
        val norm = PathSanitizer.normalizeRelativePath(relativePath) ?: return null
        if (norm.isEmpty()) return null
        val file = resolveSafe(norm) ?: return null
        if (!file.exists() || !file.isFile) return null
        val uri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull() ?: return null
        return uri to PathSanitizer.guessMimeType(file.name)
    }

    override fun resolveLocalFilePath(relativePath: String): String? {
        val norm = PathSanitizer.normalizeRelativePath(relativePath) ?: return null
        if (norm.isEmpty()) return null
        val file = resolveSafe(norm) ?: return null
        return if (file.exists() && file.isFile) file.absolutePath else null
    }

    override fun createOrReplaceFile(relativeDir: String, fileName: String, mimeType: String?): OutputStream? {
        val safeName = PathSanitizer.sanitizeName(fileName) ?: return null
        val dir = resolveSafe(relativeDir) ?: return null
        if (!dir.exists() || !dir.isDirectory) return null
        val target = File(dir, safeName)
        val canonical = runCatching { target.canonicalPath }.getOrNull() ?: return null
        if (!canonical.startsWith(rootCanonical + File.separator)) return null
        return runCatching { FileOutputStream(target, false) }.getOrNull()
    }

    override fun createDirectory(relativeDir: String, dirName: String): Boolean {
        val safeName = PathSanitizer.sanitizeName(dirName) ?: return false
        val parent = resolveSafe(relativeDir) ?: return false
        if (!parent.exists() || !parent.isDirectory) return false
        val target = File(parent, safeName)
        val canonical = runCatching { target.canonicalPath }.getOrNull() ?: return false
        if (!canonical.startsWith(rootCanonical + File.separator)) return false
        return target.exists() && target.isDirectory || target.mkdir()
    }

    override fun rename(relativePath: String, newName: String): Boolean {
        val norm = PathSanitizer.normalizeRelativePath(relativePath) ?: return false
        if (norm.isEmpty()) return false
        val safeNew = PathSanitizer.sanitizeName(newName) ?: return false
        val source = resolveSafe(norm) ?: return false
        if (!source.exists()) return false
        val parent = source.parentFile ?: return false
        val dest = File(parent, safeNew)
        val destCanonical = runCatching { dest.canonicalPath }.getOrNull() ?: return false
        if (!destCanonical.startsWith(rootCanonical + File.separator)) return false
        if (dest.exists()) return false
        return source.renameTo(dest)
    }

    override fun move(sourceRelativePath: String, targetDirRelativePath: String): Boolean {
        val srcNorm = PathSanitizer.normalizeRelativePath(sourceRelativePath) ?: return false
        val dstDirNorm = PathSanitizer.normalizeRelativePath(targetDirRelativePath) ?: return false
        if (srcNorm.isEmpty()) return false
        // Prevent moving a folder into itself or one of its descendants
        if (dstDirNorm == srcNorm || dstDirNorm.startsWith("$srcNorm/")) return false
        // Prevent no-op move into the exact same parent directory
        val currentParent = srcNorm.substringBeforeLast('/', "")
        if (currentParent == dstDirNorm) return false

        val source = resolveSafe(srcNorm) ?: return false
        val targetDir = resolveSafe(dstDirNorm) ?: return false
        if (!source.exists() || !targetDir.exists() || !targetDir.isDirectory) return false

        val dest = File(targetDir, source.name)
        val destCanonical = runCatching { dest.canonicalPath }.getOrNull() ?: return false
        if (!destCanonical.startsWith(rootCanonical + File.separator)) return false
        if (dest.exists()) return false

        if (source.renameTo(dest)) return true

        // Fallback: recursive copy then delete
        return runCatching {
            copyFileOrDir(source, dest)
            if (source.isDirectory) source.deleteRecursively() else source.delete()
        }.getOrDefault(false)
    }

    private fun copyFileOrDir(src: File, dst: File) {
        if (src.isDirectory) {
            if (!dst.mkdirs() && !dst.isDirectory) throw IllegalStateException("mkdir failed")
            src.listFiles()?.forEach { child ->
                copyFileOrDir(child, File(dst, child.name))
            }
        } else {
            src.inputStream().use { input ->
                dst.outputStream().use { output ->
                    input.copyTo(output, 64 * 1024)
                }
            }
        }
    }

    override fun delete(relativePath: String): Boolean {
        val norm = PathSanitizer.normalizeRelativePath(relativePath) ?: return false
        if (norm.isEmpty()) return false
        val target = resolveSafe(norm) ?: return false
        if (!target.exists()) return false
        return if (target.isDirectory) target.deleteRecursively() else target.delete()
    }
}

class SafStorageProvider(
    private val context: Context,
    private val treeUri: Uri
) : ShareStorageProvider {

    private fun rootDoc(): DocumentFile? = DocumentFile.fromTreeUri(context, treeUri)

    override fun displayName(): String {
        val docName = rootDoc()?.name
        if (!docName.isNullOrBlank()) return docName
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
        return docId?.substringAfter(':', docId)?.ifBlank { "Seçilen Klasör" } ?: "Seçilen Klasör"
    }

    override fun isAccessible(): Boolean {
        val root = rootDoc() ?: return false
        return root.exists() && root.isDirectory && root.canRead()
    }

    private fun resolveDocument(relativePath: String): DocumentFile? {
        val norm = PathSanitizer.normalizeRelativePath(relativePath) ?: return null
        var current = rootDoc() ?: return null
        if (norm.isEmpty()) return current
        for (segment in norm.split('/')) {
            current = current.findFile(segment) ?: return null
        }
        return current
    }

    override fun list(relativePath: String): List<SharedItem>? {
        val norm = PathSanitizer.normalizeRelativePath(relativePath) ?: return null
        val dir = resolveDocument(norm) ?: return null
        if (!dir.exists() || !dir.isDirectory) return null
        return dir.listFiles()
            .mapNotNull { doc ->
                val name = doc.name ?: return@mapNotNull null
                if (name.startsWith(".trashed-")) return@mapNotNull null
                val childRel = if (norm.isEmpty()) name else "$norm/$name"
                SharedItem(
                    name = name,
                    relativePath = childRel,
                    isDirectory = doc.isDirectory,
                    size = if (doc.isDirectory) 0L else doc.length(),
                    lastModified = doc.lastModified(),
                    mimeType = if (doc.isDirectory) "inode/directory"
                    else doc.type ?: PathSanitizer.guessMimeType(name)
                )
            }
            .sortedWith(compareBy<SharedItem> { !it.isDirectory }.thenBy { it.name.lowercase() })
    }

    override fun openInputStream(relativePath: String): Pair<InputStream, SharedItem>? {
        val norm = PathSanitizer.normalizeRelativePath(relativePath) ?: return null
        if (norm.isEmpty()) return null
        val doc = resolveDocument(norm) ?: return null
        if (!doc.exists() || !doc.isFile) return null
        val stream = context.contentResolver.openInputStream(doc.uri) ?: return null
        val name = doc.name ?: norm.substringAfterLast('/')
        val item = SharedItem(
            name = name,
            relativePath = norm,
            isDirectory = false,
            size = doc.length(),
            lastModified = doc.lastModified(),
            mimeType = doc.type ?: PathSanitizer.guessMimeType(name)
        )
        return stream to item
    }

    override fun resolveContentUri(context: Context, relativePath: String): Pair<Uri, String>? {
        val norm = PathSanitizer.normalizeRelativePath(relativePath) ?: return null
        if (norm.isEmpty()) return null
        val doc = resolveDocument(norm) ?: return null
        if (!doc.exists() || !doc.isFile) return null
        val name = doc.name ?: norm.substringAfterLast('/')
        val guessed = PathSanitizer.guessMimeType(name)
        val mime = if (name.lowercase().endsWith(".apk")) {
            "application/vnd.android.package-archive"
        } else {
            doc.type?.takeIf { it.isNotBlank() && it != "application/octet-stream" } ?: guessed
        }
        return doc.uri to mime
    }

    override fun createOrReplaceFile(relativeDir: String, fileName: String, mimeType: String?): OutputStream? {
        val safeName = PathSanitizer.sanitizeName(fileName) ?: return null
        val parent = resolveDocument(relativeDir) ?: return null
        if (!parent.exists() || !parent.isDirectory) return null

        val existing = parent.findFile(safeName)
        if (existing != null && existing.isFile) {
            // Overwrite in place if possible, otherwise recreate
            val out = runCatching {
                context.contentResolver.openOutputStream(existing.uri, "wt")
            }.getOrNull()
            if (out != null) return out
            existing.delete()
        }

        val resolvedMime = mimeType?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
            ?: PathSanitizer.guessMimeType(safeName)
        val created = parent.createFile(resolvedMime, safeName) ?: return null
        return runCatching {
            context.contentResolver.openOutputStream(created.uri, "wt")
        }.getOrNull()
    }

    override fun createDirectory(relativeDir: String, dirName: String): Boolean {
        val safeName = PathSanitizer.sanitizeName(dirName) ?: return false
        val parent = resolveDocument(relativeDir) ?: return false
        if (!parent.exists() || !parent.isDirectory) return false
        val existing = parent.findFile(safeName)
        if (existing != null && existing.isDirectory) return true
        return parent.createDirectory(safeName) != null
    }

    override fun rename(relativePath: String, newName: String): Boolean {
        val norm = PathSanitizer.normalizeRelativePath(relativePath) ?: return false
        if (norm.isEmpty()) return false
        val safeNew = PathSanitizer.sanitizeName(newName) ?: return false
        val doc = resolveDocument(norm) ?: return false
        if (!doc.exists()) return false
        return runCatching { doc.renameTo(safeNew) }.getOrDefault(false)
    }

    override fun move(sourceRelativePath: String, targetDirRelativePath: String): Boolean {
        val srcNorm = PathSanitizer.normalizeRelativePath(sourceRelativePath) ?: return false
        val dstDirNorm = PathSanitizer.normalizeRelativePath(targetDirRelativePath) ?: return false
        if (srcNorm.isEmpty()) return false
        if (dstDirNorm == srcNorm || dstDirNorm.startsWith("$srcNorm/")) return false
        val currentParent = srcNorm.substringBeforeLast('/', "")
        if (currentParent == dstDirNorm) return false

        val sourceDoc = resolveDocument(srcNorm) ?: return false
        val sourceParentDoc = resolveDocument(currentParent) ?: return false
        val targetDirDoc = resolveDocument(dstDirNorm) ?: return false
        if (!sourceDoc.exists() || !targetDirDoc.exists() || !targetDirDoc.isDirectory) return false

        val srcName = sourceDoc.name ?: srcNorm.substringAfterLast('/')
        if (targetDirDoc.findFile(srcName) != null) return false

        // Fast path: native DocumentsContract.moveDocument (API 24+)
        val movedNatively = runCatching {
            DocumentsContract.moveDocument(
                context.contentResolver,
                sourceDoc.uri,
                sourceParentDoc.uri,
                targetDirDoc.uri
            ) != null
        }.getOrDefault(false)
        if (movedNatively) return true

        // Fallback: recursive copy + delete
        return runCatching {
            if (!copyDocumentRecursive(sourceDoc, targetDirDoc)) return@runCatching false
            sourceDoc.delete()
        }.getOrDefault(false)
    }

    private fun copyDocumentRecursive(src: DocumentFile, dstParent: DocumentFile): Boolean {
        val name = src.name ?: return false
        if (src.isDirectory) {
            val newDir = dstParent.createDirectory(name) ?: return false
            for (child in src.listFiles()) {
                if (!copyDocumentRecursive(child, newDir)) return false
            }
            return true
        } else {
            val mime = src.type?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
                ?: PathSanitizer.guessMimeType(name)
            val newFile = dstParent.createFile(mime, name) ?: return false
            val input = context.contentResolver.openInputStream(src.uri) ?: return false
            val output = context.contentResolver.openOutputStream(newFile.uri, "wt") ?: run {
                input.close()
                return false
            }
            input.use { i ->
                output.use { o ->
                    i.copyTo(o, 64 * 1024)
                }
            }
            return true
        }
    }

    override fun delete(relativePath: String): Boolean {
        val norm = PathSanitizer.normalizeRelativePath(relativePath) ?: return false
        if (norm.isEmpty()) return false
        val doc = resolveDocument(norm) ?: return false
        return doc.delete()
    }
}
