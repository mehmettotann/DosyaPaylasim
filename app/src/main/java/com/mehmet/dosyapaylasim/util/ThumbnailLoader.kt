package com.mehmet.dosyapaylasim.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.pdf.PdfRenderer
import android.media.MediaMetadataRetriever
import android.util.LruCache
import com.mehmet.dosyapaylasim.storage.ShareStorageProvider
import com.mehmet.dosyapaylasim.storage.SharedItem
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

object ThumbnailLoader {

    // ~12 MB in-memory LRU cache for smooth grid scrolling & fast web thumbnails
    private val bitmapCache = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    fun supportsThumbnail(item: SharedItem): Boolean {
        if (item.isDirectory) return false
        val mime = item.mimeType.lowercase()
        val name = item.name.lowercase()
        return mime.startsWith("image/") ||
            mime.startsWith("video/") ||
            mime == "application/pdf" ||
            name.endsWith(".pdf") ||
            name.endsWith(".apk")
    }

    fun getBitmap(
        context: Context,
        provider: ShareStorageProvider,
        item: SharedItem,
        maxSizePx: Int = 256
    ): Bitmap? {
        if (!supportsThumbnail(item)) return null
        val key = "${provider.displayName()}|${item.relativePath}|${item.lastModified}|${item.size}|$maxSizePx"
        bitmapCache.get(key)?.let { return it }

        val bmp = decodeThumbnail(context, provider, item, maxSizePx) ?: return null
        bitmapCache.put(key, bmp)
        return bmp
    }

    fun getJpegBytes(
        context: Context,
        provider: ShareStorageProvider,
        item: SharedItem,
        maxSizePx: Int = 240
    ): ByteArray? {
        val bmp = getBitmap(context, provider, item, maxSizePx) ?: return null
        return runCatching {
            val out = ByteArrayOutputStream(8192)
            bmp.compress(Bitmap.CompressFormat.JPEG, 78, out)
            out.toByteArray()
        }.getOrNull()
    }

    private fun decodeThumbnail(
        context: Context,
        provider: ShareStorageProvider,
        item: SharedItem,
        maxSizePx: Int
    ): Bitmap? {
        val mime = item.mimeType.lowercase()
        val name = item.name.lowercase()
        return when {
            mime.startsWith("image/") -> decodeImage(provider, item.relativePath, maxSizePx)
            mime.startsWith("video/") -> decodeVideoFrame(context, provider, item.relativePath, maxSizePx)
            mime == "application/pdf" || name.endsWith(".pdf") ->
                decodePdfFirstPage(context, provider, item.relativePath, maxSizePx)
            name.endsWith(".apk") -> decodeApkIcon(context, provider, item.relativePath, maxSizePx)
            else -> null
        }
    }

    private fun decodeImage(
        provider: ShareStorageProvider,
        relativePath: String,
        maxSizePx: Int
    ): Bitmap? {
        return runCatching {
            // Pass 1: bounds only
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            provider.openInputStream(relativePath)?.first?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return null

            if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
            var sample = 1
            while (opts.outWidth / (sample * 2) >= maxSizePx && opts.outHeight / (sample * 2) >= maxSizePx) {
                sample *= 2
            }

            // Pass 2: sampled decode
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val raw = provider.openInputStream(relativePath)?.first?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return null

            scaleDown(raw, maxSizePx)
        }.getOrNull()
    }

    private fun decodeVideoFrame(
        context: Context,
        provider: ShareStorageProvider,
        relativePath: String,
        maxSizePx: Int
    ): Bitmap? {
        val uri = provider.resolveContentUri(context, relativePath)?.first ?: return null
        val retriever = MediaMetadataRetriever()
        return runCatching {
            retriever.setDataSource(context, uri)
            val frame = retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.frameAtTime
                ?: return@runCatching null
            scaleDown(frame, maxSizePx)
        }.also {
            runCatching { retriever.release() }
        }.getOrNull()
    }

    private fun decodePdfFirstPage(
        context: Context,
        provider: ShareStorageProvider,
        relativePath: String,
        maxSizePx: Int
    ): Bitmap? {
        val uri = provider.resolveContentUri(context, relativePath)?.first ?: return null
        return runCatching {
            val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return null
            pfd.use { fd ->
                PdfRenderer(fd).use { renderer ->
                    if (renderer.pageCount <= 0) return null
                    renderer.openPage(0).use { page ->
                        val ratio = maxSizePx.toFloat() / max(page.width, page.height).coerceAtLeast(1)
                        val w = (page.width * ratio).roundToInt().coerceAtLeast(1)
                        val h = (page.height * ratio).roundToInt().coerceAtLeast(1)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        val canvas = Canvas(bmp)
                        canvas.drawColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bmp
                    }
                }
            }
        }.getOrNull()
    }

    private fun decodeApkIcon(
        context: Context,
        provider: ShareStorageProvider,
        relativePath: String,
        maxSizePx: Int
    ): Bitmap? {
        return runCatching {
            val path = provider.resolveLocalFilePath(relativePath) ?: return null
            val pm = context.packageManager
            @Suppress("DEPRECATION")
            val pkgInfo = pm.getPackageArchiveInfo(path, 0) ?: return null
            val appInfo = pkgInfo.applicationInfo ?: return null
            appInfo.sourceDir = path
            appInfo.publicSourceDir = path
            val drawable = appInfo.loadIcon(pm) ?: return null
            if (drawable is BitmapDrawable && drawable.bitmap != null) {
                scaleDown(drawable.bitmap, maxSizePx)
            } else {
                val size = maxSizePx.coerceAtMost(192)
                val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                drawable.setBounds(0, 0, size, size)
                drawable.draw(canvas)
                bmp
            }
        }.getOrNull()
    }

    private fun scaleDown(src: Bitmap, maxSizePx: Int): Bitmap {
        val largest = max(src.width, src.height)
        if (largest <= maxSizePx) return src
        val ratio = maxSizePx.toFloat() / largest.toFloat()
        val w = (src.width * ratio).roundToInt().coerceAtLeast(1)
        val h = (src.height * ratio).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(src, w, h, true)
        if (scaled !== src) src.recycle()
        return scaled
    }
}
