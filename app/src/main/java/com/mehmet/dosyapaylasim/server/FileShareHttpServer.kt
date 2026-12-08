package com.mehmet.dosyapaylasim.server

import com.mehmet.dosyapaylasim.storage.PathSanitizer
import com.mehmet.dosyapaylasim.storage.ShareStorageProvider
import com.mehmet.dosyapaylasim.storage.SharedItem
import com.mehmet.dosyapaylasim.util.NetworkUtils
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class FileShareHttpServer(
    private val port: Int,
    private val storage: ShareStorageProvider,
    val authManager: AuthManager,
    private val thumbnailProvider: ((SharedItem, Int) -> ByteArray?)? = null,
    private val onEvent: (String) -> Unit
) {
    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private var workerPool: ExecutorService? = null

    companion object {
        private const val SESSION_COOKIE = "dp_session"
        private const val MAX_HEADER_BYTES = 32 * 1024
        private const val IO_BUFFER_SIZE = 64 * 1024
    }

    fun start() {
        if (!running.compareAndSet(false, true)) return
        val socket = ServerSocket().apply {
            reuseAddress = true
            bind(InetSocketAddress("0.0.0.0", port))
        }
        serverSocket = socket
        workerPool = Executors.newCachedThreadPool()

        acceptThread = Thread({
            while (running.get()) {
                try {
                    val client = socket.accept()
                    workerPool?.execute { handleClient(client) }
                } catch (_: SocketException) {
                    if (!running.get()) break
                } catch (_: IOException) {
                    if (!running.get()) break
                }
            }
        }, "FileShareAccept-$port").apply {
            isDaemon = true
            start()
        }
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) return
        runCatching { serverSocket?.close() }
        serverSocket = null
        workerPool?.shutdownNow()
        workerPool = null
        acceptThread = null
    }

    private fun handleClient(socket: Socket) {
        socket.use { client ->
            client.soTimeout = 30_000
            val clientIp = client.inetAddress?.hostAddress ?: "bilinmeyen"
            val input = BufferedInputStream(client.getInputStream(), IO_BUFFER_SIZE)
            val output = client.getOutputStream()

            try {
                val request = readRequestHeader(input) ?: return
                routeRequest(request, input, output, clientIp)
            } catch (_: IOException) {
                // Client disconnected mid-transfer
            } catch (e: Exception) {
                runCatching {
                    sendJson(output, 500, "Internal Server Error", """{"error":"Sunucu hatası"}""")
                }
            }
        }
    }

    private data class HttpRequest(
        val method: String,
        val path: String,
        val query: Map<String, String>,
        val headers: Map<String, String>,
        val cookies: Map<String, String>
    ) {
        val contentLength: Long
            get() = headers["content-length"]?.toLongOrNull() ?: 0L
        val sessionToken: String?
            get() = cookies[SESSION_COOKIE]
    }

    private fun readRequestHeader(input: BufferedInputStream): HttpRequest? {
        val headerBuf = ByteArrayOutputStream(1024)
        var prev3 = 0
        var prev2 = 0
        var prev1 = 0
        while (true) {
            val b = input.read()
            if (b == -1) return null
            headerBuf.write(b)
            if (headerBuf.size() > MAX_HEADER_BYTES) return null
            if (prev3 == '\r'.code && prev2 == '\n'.code && prev1 == '\r'.code && b == '\n'.code) {
                break
            }
            prev3 = prev2
            prev2 = prev1
            prev1 = b
        }

        val raw = headerBuf.toString(Charsets.ISO_8859_1.name())
        val lines = raw.split("\r\n")
        if (lines.isEmpty()) return null
        val requestLine = lines[0].split(" ")
        if (requestLine.size < 2) return null

        val method = requestLine[0].uppercase(Locale.US)
        val rawTarget = requestLine[1]
        val qIdx = rawTarget.indexOf('?')
        val path = if (qIdx >= 0) rawTarget.substring(0, qIdx) else rawTarget
        val queryStr = if (qIdx >= 0) rawTarget.substring(qIdx + 1) else ""
        val query = parseQuery(queryStr)

        val headers = LinkedHashMap<String, String>()
        for (i in 1 until lines.size) {
            val line = lines[i]
            if (line.isEmpty()) break
            val colon = line.indexOf(':')
            if (colon > 0) {
                val key = line.substring(0, colon).trim().lowercase(Locale.US)
                val value = line.substring(colon + 1).trim()
                headers[key] = value
            }
        }

        val cookies = parseCookies(headers["cookie"])
        return HttpRequest(method, path, query, headers, cookies)
    }

    private fun parseQuery(query: String): Map<String, String> {
        if (query.isEmpty()) return emptyMap()
        val map = LinkedHashMap<String, String>()
        for (pair in query.split('&')) {
            if (pair.isEmpty()) continue
            val eq = pair.indexOf('=')
            val key = decodeUrl(if (eq >= 0) pair.substring(0, eq) else pair)
            val value = if (eq >= 0) decodeUrl(pair.substring(eq + 1)) else ""
            map[key] = value
        }
        return map
    }

    private fun parseCookies(cookieHeader: String?): Map<String, String> {
        if (cookieHeader.isNullOrBlank()) return emptyMap()
        val map = LinkedHashMap<String, String>()
        for (part in cookieHeader.split(';')) {
            val eq = part.indexOf('=')
            if (eq > 0) {
                val k = part.substring(0, eq).trim()
                val v = part.substring(eq + 1).trim()
                map[k] = v
            }
        }
        return map
    }

    private fun decodeUrl(s: String): String {
        return runCatching { URLDecoder.decode(s, "UTF-8") }.getOrDefault(s)
    }

    private fun routeRequest(
        req: HttpRequest,
        input: BufferedInputStream,
        output: OutputStream,
        clientIp: String
    ) {
        // 1) Root page & QR auto-login (?pin=XXXXXX)
        if (req.method == "GET" && (req.path == "/" || req.path == "/index.html")) {
            val qrPin = req.query["pin"]
            if (authManager.pinEnabled && !qrPin.isNullOrBlank()) {
                when (val result = authManager.verifyAndConsumePin(qrPin, clientIp)) {
                    is PinVerifyResult.Success -> {
                        onEvent("QR ile bağlandı ($clientIp) • Yeni PIN üretildi")
                        sendRedirectWithCookie(output, "/", result.sessionToken)
                        return
                    }
                    is PinVerifyResult.Invalid -> {
                        sendHtml(
                            output, 401, "Unauthorized",
                            WebAssets.loginHtml("Bu tek seferlik PIN geçersiz veya daha önce kullanılmış. Telefon ekranındaki güncel PIN'i girin veya yeni QR kodu okutun.")
                        )
                        return
                    }
                    is PinVerifyResult.LockedOut -> {
                        sendHtml(
                            output, 429, "Too Many Requests",
                            WebAssets.loginHtml("Çok fazla hatalı deneme. Lütfen ${result.retryAfterSeconds} saniye bekleyin.")
                        )
                        return
                    }
                }
            }

            if (authManager.isAuthorized(req.sessionToken)) {
                sendHtml(output, 200, "OK", WebAssets.mainHtml(authManager.pinEnabled))
            } else {
                sendHtml(output, 200, "OK", WebAssets.loginHtml())
            }
            return
        }

        // 2) PIN login endpoint
        if (req.method == "POST" && req.path == "/api/login") {
            val body = readSmallBody(input, req.contentLength, 4096)
            val pin = extractJsonStringField(body, "pin")
            if (!authManager.pinEnabled) {
                sendJson(output, 200, "OK", """{"ok":true}""")
                return
            }
            when (val result = authManager.verifyAndConsumePin(pin, clientIp)) {
                is PinVerifyResult.Success -> {
                    onEvent("PIN ile bağlandı ($clientIp) • Yeni PIN üretildi")
                    sendJson(
                        output, 200, "OK", """{"ok":true}""",
                        extraHeaders = listOf("Set-Cookie: $SESSION_COOKIE=${result.sessionToken}; HttpOnly; SameSite=Strict; Path=/")
                    )
                }
                is PinVerifyResult.Invalid -> {
                    onEvent("Hatalı PIN denemesi ($clientIp)")
                    sendJson(
                        output, 401, "Unauthorized",
                        """{"ok":false,"error":"PIN hatalı. Kalan deneme hakkı: ${result.remainingAttempts}"}"""
                    )
                }
                is PinVerifyResult.LockedOut -> {
                    sendJson(
                        output, 429, "Too Many Requests",
                        """{"ok":false,"error":"Çok fazla hatalı deneme. ${result.retryAfterSeconds} saniye sonra tekrar deneyin."}"""
                    )
                }
            }
            return
        }

        // 3) Logout endpoint
        if (req.method == "POST" && req.path == "/api/logout") {
            authManager.revokeSession(req.sessionToken)
            onEvent("Cihaz çıkış yaptı ($clientIp)")
            sendJson(
                output, 200, "OK", """{"ok":true}""",
                extraHeaders = listOf("Set-Cookie: $SESSION_COOKIE=; Max-Age=0; HttpOnly; SameSite=Strict; Path=/")
            )
            return
        }

        // All /api/* endpoints below require authentication
        if (!authManager.isAuthorized(req.sessionToken)) {
            sendJson(output, 401, "Unauthorized", """{"error":"Oturum gerekli"}""")
            return
        }

        when {
            req.method == "GET" && req.path == "/api/list" -> handleList(req, output)
            req.method == "GET" && req.path == "/api/download" -> handleDownload(req, output, clientIp)
            req.method == "GET" && req.path == "/api/thumb" -> handleThumb(req, output)
            (req.method == "PUT" || req.method == "POST") && req.path == "/api/upload" ->
                handleUpload(req, input, output, clientIp)
            req.method == "POST" && req.path == "/api/mkdir" -> handleMkdir(req, output, clientIp)
            req.method == "POST" && req.path == "/api/rename" -> handleRename(req, output, clientIp)
            req.method == "POST" && req.path == "/api/move" -> handleMove(req, output, clientIp)
            req.method == "DELETE" && req.path == "/api/delete" -> handleDelete(req, output, clientIp)
            else -> sendJson(output, 404, "Not Found", """{"error":"Sayfa bulunamadı"}""")
        }
    }

    private fun handleList(req: HttpRequest, output: OutputStream) {
        val relPath = PathSanitizer.normalizeRelativePath(req.query["path"])
        if (relPath == null) {
            sendJson(output, 400, "Bad Request", """{"error":"Geçersiz yol"}""")
            return
        }
        val items = storage.list(relPath)
        if (items == null) {
            sendJson(output, 404, "Not Found", """{"error":"Klasör bulunamadı"}""")
            return
        }

        val sb = StringBuilder(2048)
        sb.append("{\"rootName\":").append(jsonStr(storage.displayName()))
        sb.append(",\"path\":").append(jsonStr(relPath))
        sb.append(",\"items\":[")
        items.forEachIndexed { idx, item ->
            if (idx > 0) sb.append(',')
            appendItemJson(sb, item)
        }
        sb.append("]}")
        sendJson(output, 200, "OK", sb.toString())
    }

    private fun handleDownload(req: HttpRequest, output: OutputStream, clientIp: String) {
        val relPath = PathSanitizer.normalizeRelativePath(req.query["path"])
        if (relPath.isNullOrEmpty()) {
            sendJson(output, 400, "Bad Request", """{"error":"Geçersiz dosya yolu"}""")
            return
        }
        val pair = storage.openInputStream(relPath)
        if (pair == null) {
            sendJson(output, 404, "Not Found", """{"error":"Dosya bulunamadı"}""")
            return
        }

        val (stream, item) = pair
        val inline = req.query["inline"] == "1"
        val dispositionType = if (inline) "inline" else "attachment"
        val asciiFallback = item.name.replace(Regex("[^\\x20-\\x7E]"), "_").replace("\"", "_")
        val encodedUtf8 = URLEncoder.encode(item.name, "UTF-8").replace("+", "%20")

        stream.use { input ->
            val headers = buildString {
                append("HTTP/1.1 200 OK\r\n")
                append("Content-Type: ${item.mimeType}\r\n")
                if (item.size >= 0) {
                    append("Content-Length: ${item.size}\r\n")
                }
                append("Content-Disposition: $dispositionType; filename=\"$asciiFallback\"; filename*=UTF-8''$encodedUtf8\r\n")
                append("Cache-Control: no-store\r\n")
                append("Connection: close\r\n\r\n")
            }
            output.write(headers.toByteArray(Charsets.ISO_8859_1))

            val buffer = ByteArray(IO_BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                output.write(buffer, 0, read)
            }
            output.flush()
        }

        if (!inline) {
            onEvent("İndirildi: ${item.name} (${NetworkUtils.formatBytes(item.size)}) • $clientIp")
        }
    }

    private fun handleUpload(
        req: HttpRequest,
        input: BufferedInputStream,
        output: OutputStream,
        clientIp: String
    ) {
        val relDir = PathSanitizer.normalizeRelativePath(req.query["path"])
        val safeName = PathSanitizer.sanitizeName(req.query["name"])
        if (relDir == null || safeName == null) {
            sendJson(output, 400, "Bad Request", """{"error":"Geçersiz dosya veya klasör adı"}""")
            return
        }

        val contentLength = req.contentLength
        if (contentLength < 0) {
            sendJson(output, 411, "Length Required", """{"error":"Content-Length eksik"}""")
            return
        }

        // Honor Expect: 100-continue if client sent it
        if (req.headers["expect"]?.equals("100-continue", ignoreCase = true) == true) {
            output.write("HTTP/1.1 100 Continue\r\n\r\n".toByteArray(Charsets.ISO_8859_1))
            output.flush()
        }

        val mime = req.headers["content-type"]
        val fileOut = storage.createOrReplaceFile(relDir, safeName, mime)
        if (fileOut == null) {
            sendJson(output, 500, "Internal Server Error", """{"error":"Dosya oluşturulamadı (yazma iznini kontrol edin)"}""")
            return
        }

        var written = 0L
        fileOut.use { dest ->
            val buffer = ByteArray(IO_BUFFER_SIZE)
            var remaining = contentLength
            while (remaining > 0) {
                val toRead = minOf(buffer.size.toLong(), remaining).toInt()
                val read = input.read(buffer, 0, toRead)
                if (read == -1) break
                dest.write(buffer, 0, read)
                remaining -= read
                written += read
            }
            dest.flush()
        }

        onEvent("Yüklendi: $safeName (${NetworkUtils.formatBytes(written)}) • $clientIp")
        sendJson(output, 200, "OK", """{"ok":true,"name":${jsonStr(safeName)},"size":$written}""")
    }

    private fun handleMkdir(req: HttpRequest, output: OutputStream, clientIp: String) {
        val relDir = PathSanitizer.normalizeRelativePath(req.query["path"])
        val safeName = PathSanitizer.sanitizeName(req.query["name"])
        if (relDir == null || safeName == null) {
            sendJson(output, 400, "Bad Request", """{"error":"Geçersiz klasör adı"}""")
            return
        }
        val ok = storage.createDirectory(relDir, safeName)
        if (ok) {
            onEvent("Yeni klasör: $safeName • $clientIp")
            sendJson(output, 200, "OK", """{"ok":true}""")
        } else {
            sendJson(output, 500, "Internal Server Error", """{"error":"Klasör oluşturulamadı"}""")
        }
    }

    private fun handleRename(req: HttpRequest, output: OutputStream, clientIp: String) {
        val relPath = PathSanitizer.normalizeRelativePath(req.query["path"])
        val safeNew = PathSanitizer.sanitizeName(req.query["newName"])
        if (relPath.isNullOrEmpty() || safeNew == null) {
            sendJson(output, 400, "Bad Request", """{"error":"Geçersiz dosya adı"}""")
            return
        }
        val ok = storage.rename(relPath, safeNew)
        if (ok) {
            onEvent("Yeniden adlandırıldı: ${relPath.substringAfterLast('/')} -> $safeNew • $clientIp")
            sendJson(output, 200, "OK", """{"ok":true}""")
        } else {
            sendJson(output, 409, "Conflict", """{"error":"Ad değiştirilemedi (aynı isimde dosya olabilir)"}""")
        }
    }

    private fun handleMove(req: HttpRequest, output: OutputStream, clientIp: String) {
        val relPath = PathSanitizer.normalizeRelativePath(req.query["path"])
        val targetDir = PathSanitizer.normalizeRelativePath(req.query["targetDir"])
        if (relPath.isNullOrEmpty() || targetDir == null) {
            sendJson(output, 400, "Bad Request", """{"error":"Geçersiz taşıma yolu"}""")
            return
        }
        val ok = storage.move(relPath, targetDir)
        if (ok) {
            val destLabel = targetDir.ifEmpty { "Ana Klasör" }
            onEvent("Taşındı: ${relPath.substringAfterLast('/')} -> $destLabel • $clientIp")
            sendJson(output, 200, "OK", """{"ok":true}""")
        } else {
            sendJson(output, 409, "Conflict", """{"error":"Taşınamadı (hedefte aynı isimli öğe olabilir veya geçersiz hedef)"}""")
        }
    }

    private fun handleThumb(req: HttpRequest, output: OutputStream) {
        val relPath = PathSanitizer.normalizeRelativePath(req.query["path"])
        if (relPath.isNullOrEmpty()) {
            sendJson(output, 400, "Bad Request", """{"error":"Geçersiz yol"}""")
            return
        }
        val size = (req.query["size"]?.toIntOrNull() ?: 240).coerceIn(64, 512)
        val parentDir = relPath.substringBeforeLast('/', "")
        val itemName = relPath.substringAfterLast('/')
        val item = storage.list(parentDir)?.firstOrNull { it.name == itemName && !it.isDirectory }
        if (item == null) {
            sendJson(output, 404, "Not Found", """{"error":"Dosya bulunamadı"}""")
            return
        }

        val jpeg = thumbnailProvider?.invoke(item, size)
        if (jpeg != null && jpeg.isNotEmpty()) {
            val headers = buildString {
                append("HTTP/1.1 200 OK\r\n")
                append("Content-Type: image/jpeg\r\n")
                append("Content-Length: ${jpeg.size}\r\n")
                append("Cache-Control: private, max-age=300\r\n")
                append("Connection: close\r\n\r\n")
            }
            output.write(headers.toByteArray(Charsets.ISO_8859_1))
            output.write(jpeg)
            output.flush()
            return
        }

        // Fallback: if thumbnail generator wasn't provided and it's a small image, stream original image
        if (item.mimeType.lowercase().startsWith("image/") && item.size in 1..(2 * 1024 * 1024)) {
            val pair = storage.openInputStream(relPath)
            if (pair != null) {
                pair.first.use { input ->
                    val headers = buildString {
                        append("HTTP/1.1 200 OK\r\n")
                        append("Content-Type: ${item.mimeType}\r\n")
                        append("Content-Length: ${item.size}\r\n")
                        append("Cache-Control: private, max-age=300\r\n")
                        append("Connection: close\r\n\r\n")
                    }
                    output.write(headers.toByteArray(Charsets.ISO_8859_1))
                    input.copyTo(output, IO_BUFFER_SIZE)
                    output.flush()
                }
                return
            }
        }

        sendJson(output, 404, "Not Found", """{"error":"Önizleme desteklenmiyor"}""")
    }

    private fun handleDelete(req: HttpRequest, output: OutputStream, clientIp: String) {
        val relPath = PathSanitizer.normalizeRelativePath(req.query["path"])
        if (relPath.isNullOrEmpty()) {
            sendJson(output, 400, "Bad Request", """{"error":"Geçersiz yol"}""")
            return
        }
        val ok = storage.delete(relPath)
        if (ok) {
            onEvent("Silindi: ${relPath.substringAfterLast('/')} • $clientIp")
            sendJson(output, 200, "OK", """{"ok":true}""")
        } else {
            sendJson(output, 500, "Internal Server Error", """{"error":"Silinemedi"}""")
        }
    }

    private fun readSmallBody(input: BufferedInputStream, contentLength: Long, maxBytes: Int): String {
        val toRead = contentLength.coerceIn(0L, maxBytes.toLong()).toInt()
        if (toRead == 0) return ""
        val buf = ByteArray(toRead)
        var offset = 0
        while (offset < toRead) {
            val n = input.read(buf, offset, toRead - offset)
            if (n <= 0) break
            offset += n
        }
        return String(buf, 0, offset, Charsets.UTF_8)
    }

    private fun extractJsonStringField(json: String, field: String): String? {
        val regex = Regex(""""$field"\s*:\s*"([^"]*)"""")
        return regex.find(json)?.groupValues?.getOrNull(1)
    }

    private fun appendItemJson(sb: StringBuilder, item: SharedItem) {
        val m = item.mimeType.lowercase()
        val n = item.name.lowercase()
        val hasThumb = !item.isDirectory && (
            m.startsWith("image/") ||
                m.startsWith("video/") ||
                m == "application/pdf" ||
                n.endsWith(".pdf") ||
                n.endsWith(".apk")
            )
        sb.append("{\"name\":").append(jsonStr(item.name))
        sb.append(",\"relativePath\":").append(jsonStr(item.relativePath))
        sb.append(",\"isDirectory\":").append(item.isDirectory)
        sb.append(",\"size\":").append(item.size)
        sb.append(",\"lastModified\":").append(item.lastModified)
        sb.append(",\"mimeType\":").append(jsonStr(item.mimeType))
        sb.append(",\"hasThumb\":").append(hasThumb)
        sb.append('}')
    }

    private fun jsonStr(value: String): String {
        val sb = StringBuilder(value.length + 2)
        sb.append('"')
        for (c in value) {
            when (c) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (c.code < 0x20) {
                    sb.append(String.format("\\u%04x", c.code))
                } else {
                    sb.append(c)
                }
            }
        }
        sb.append('"')
        return sb.toString()
    }

    private fun sendHtml(output: OutputStream, status: Int, reason: String, html: String) {
        val body = html.toByteArray(Charsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 $status $reason\r\n")
            append("Content-Type: text/html; charset=UTF-8\r\n")
            append("Content-Length: ${body.size}\r\n")
            append("Cache-Control: no-store\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(headers.toByteArray(Charsets.ISO_8859_1))
        output.write(body)
        output.flush()
    }

    private fun sendJson(
        output: OutputStream,
        status: Int,
        reason: String,
        json: String,
        extraHeaders: List<String> = emptyList()
    ) {
        val body = json.toByteArray(Charsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 $status $reason\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n")
            append("Content-Length: ${body.size}\r\n")
            append("Cache-Control: no-store\r\n")
            for (h in extraHeaders) {
                append(h).append("\r\n")
            }
            append("Connection: close\r\n\r\n")
        }
        output.write(headers.toByteArray(Charsets.ISO_8859_1))
        output.write(body)
        output.flush()
    }

    private fun sendRedirectWithCookie(output: OutputStream, location: String, token: String) {
        val headers = buildString {
            append("HTTP/1.1 302 Found\r\n")
            append("Location: $location\r\n")
            append("Set-Cookie: $SESSION_COOKIE=$token; HttpOnly; SameSite=Strict; Path=/\r\n")
            append("Content-Length: 0\r\n")
            append("Cache-Control: no-store\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(headers.toByteArray(Charsets.ISO_8859_1))
        output.flush()
    }
}
