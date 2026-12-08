package com.mehmet.dosyapaylasim.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import com.mehmet.dosyapaylasim.storage.ShareStorageProvider
import com.mehmet.dosyapaylasim.storage.SharedItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object FileOpenHelper {

    private val TEXT_EXTENSIONS = setOf(
        "txt", "md", "json", "xml", "csv", "log", "ini", "conf", "cfg",
        "sh", "py", "html", "htm", "css", "js", "ts", "kt", "java",
        "yaml", "yml", "properties", "sql", "env", "gradle"
    )

    fun isTextEditable(item: SharedItem): Boolean {
        if (item.isDirectory) return false
        if (item.size > 2 * 1024 * 1024) return false
        val ext = item.name.substringAfterLast('.', "").lowercase()
        if (ext in TEXT_EXTENSIONS) return true
        val mime = item.mimeType.lowercase()
        return mime.startsWith("text/") || mime == "application/json" || mime == "application/xml"
    }

    suspend fun openFile(context: Context, provider: ShareStorageProvider, item: SharedItem) {
        if (item.isDirectory) return
        val resolved = withContext(Dispatchers.IO) {
            provider.resolveContentUri(context, item.relativePath)
        }
        if (resolved == null) {
            Toast.makeText(context, "Dosya açılamadı", Toast.LENGTH_SHORT).show()
            return
        }

        val (uri, mimeType) = resolved
        val isApk = item.name.lowercase().endsWith(".apk") ||
            mimeType == "application/vnd.android.package-archive"

        if (isApk) {
            openApk(context, provider, item, uri)
            return
        }

        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }

        try {
            context.startActivity(Intent.createChooser(viewIntent, item.name))
        } catch (_: ActivityNotFoundException) {
            val fallback = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "*/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
            try {
                context.startActivity(Intent.createChooser(fallback, item.name))
            } catch (_: Exception) {
                Toast.makeText(
                    context,
                    "Bu dosya türünü açabilecek bir uygulama bulunamadı",
                    Toast.LENGTH_LONG
                ).show()
            }
        } catch (e: Exception) {
            Toast.makeText(
                context,
                "Dosya açılırken hata oluştu: ${e.message ?: "Bilinmeyen hata"}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    suspend fun editExternally(context: Context, provider: ShareStorageProvider, item: SharedItem) {
        if (item.isDirectory) return
        val resolved = withContext(Dispatchers.IO) {
            provider.resolveContentUri(context, item.relativePath)
        }
        if (resolved == null) {
            Toast.makeText(context, "Dosya açılamadı", Toast.LENGTH_SHORT).show()
            return
        }
        val (uri, mimeType) = resolved
        val editIntent = Intent(Intent.ACTION_EDIT).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
        try {
            context.startActivity(Intent.createChooser(editIntent, "Düzenle: ${item.name}"))
        } catch (_: ActivityNotFoundException) {
            // Fall back to ACTION_VIEW with write permission if no explicit editor app exists
            openFile(context, provider, item)
        } catch (e: Exception) {
            Toast.makeText(
                context,
                "Düzenleyici açılamadı: ${e.message ?: "Hata"}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private suspend fun openApk(
        context: Context,
        provider: ShareStorageProvider,
        item: SharedItem,
        originalUri: Uri
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            Toast.makeText(
                context,
                "APK kurmak için \"Bilinmeyen uygulamaları yükle\" iznini açın",
                Toast.LENGTH_LONG
            ).show()
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            )
            runCatching { context.startActivity(settingsIntent) }
            return
        }

        val installUri = if (originalUri.authority == "${context.packageName}.fileprovider") {
            originalUri
        } else {
            Toast.makeText(context, "APK hazırlanıyor...", Toast.LENGTH_SHORT).show()
            withContext(Dispatchers.IO) {
                copyApkToCacheUri(context, provider, item)
            } ?: originalUri
        }

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(installUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(
                context,
                "APK yükleyici açılamadı: ${e.message ?: "Hata"}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun copyApkToCacheUri(
        context: Context,
        provider: ShareStorageProvider,
        item: SharedItem
    ): Uri? {
        return runCatching {
            val dir = File(context.externalCacheDir ?: context.cacheDir, "apk_install")
            if (!dir.exists()) dir.mkdirs()
            dir.listFiles()?.forEach { it.delete() }
            val dest = File(dir, item.name)
            val pair = provider.openInputStream(item.relativePath) ?: return null
            pair.first.use { input ->
                dest.outputStream().use { out ->
                    input.copyTo(out, 64 * 1024)
                }
            }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", dest)
        }.getOrNull()
    }

    suspend fun shareFile(context: Context, provider: ShareStorageProvider, item: SharedItem) {
        if (item.isDirectory) return
        val resolved = withContext(Dispatchers.IO) {
            provider.resolveContentUri(context, item.relativePath)
        } ?: return
        val (uri, mimeType) = resolved
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Paylaş: ${item.name}"))
        }.onFailure {
            Toast.makeText(context, "Paylaşılamadı", Toast.LENGTH_SHORT).show()
        }
    }
}
