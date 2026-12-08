package com.mehmet.dosyapaylasim.server

import com.mehmet.dosyapaylasim.storage.DirectFileStorageProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URL
import java.net.URLEncoder
import java.nio.file.Files

class FileShareServerTest {

    private fun findFreePort(): Int = ServerSocket(0).use { it.localPort }

    @Test
    fun endToEndPinQrUploadDownloadDeleteAndTraversalProtection() {
        val tempDir: File = Files.createTempDirectory("dosya_paylasim_test").toFile()
        val port = findFreePort()
        val storage = DirectFileStorageProvider(tempDir, "TestKlasör")
        val auth = AuthManager(initialPinEnabled = true)
        val events = mutableListOf<String>()
        val fakeThumb = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte())
        val server = FileShareHttpServer(
            port = port,
            storage = storage,
            authManager = auth,
            thumbnailProvider = { item, _ -> if (item.name.endsWith(".jpg")) fakeThumb else null },
            onEvent = { events.add(it) }
        )

        server.start()
        try {
            val base = "http://127.0.0.1:$port"

            // 1. Unauthenticated /api/list should be rejected with 401
            val unauthConn = (URL("$base/api/list").openConnection() as HttpURLConnection)
            assertEquals(401, unauthConn.responseCode)

            // 2. QR auto-login with current one-time PIN should return 302 + session cookie & rotate PIN
            val firstPin = auth.getCurrentPin()
            val qrConn = (URL("$base/?pin=$firstPin").openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
            }
            assertEquals(302, qrConn.responseCode)
            val setCookie = qrConn.getHeaderField("Set-Cookie") ?: ""
            assertTrue("Expected dp_session cookie", setCookie.contains("dp_session="))
            val sessionCookie = setCookie.substringBefore(";")

            // PIN must have rotated immediately (true one-time PIN)
            val secondPin = auth.getCurrentPin()
            assertNotEquals(firstPin, secondPin)
            assertEquals(1, auth.getActiveSessionCount())

            // Reusing the consumed first PIN must fail with 401
            val reuseConn = (URL("$base/?pin=$firstPin").openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
            }
            assertEquals(401, reuseConn.responseCode)

            // 3. Upload a file with Turkish characters
            val fileName = "örnek dosya şğü.txt"
            val payload = "Merhaba Dosya Paylaşım 12345!".toByteArray(Charsets.UTF_8)
            val uploadUrl = "$base/api/upload?path=&name=${URLEncoder.encode(fileName, "UTF-8")}"
            val uploadConn = (URL(uploadUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "PUT"
                doOutput = true
                setRequestProperty("Cookie", sessionCookie)
                setRequestProperty("Content-Type", "text/plain")
                setFixedLengthStreamingMode(payload.size)
            }
            uploadConn.outputStream.use { it.write(payload) }
            assertEquals(200, uploadConn.responseCode)

            // 4. List files
            val listConn = (URL("$base/api/list?path=").openConnection() as HttpURLConnection).apply {
                setRequestProperty("Cookie", sessionCookie)
            }
            assertEquals(200, listConn.responseCode)
            val listJson = listConn.inputStream.bufferedReader().readText()
            assertTrue(listJson.contains(fileName))

            // 5. Download file and verify exact bytes
            val dlUrl = "$base/api/download?path=${URLEncoder.encode(fileName, "UTF-8")}"
            val dlConn = (URL(dlUrl).openConnection() as HttpURLConnection).apply {
                setRequestProperty("Cookie", sessionCookie)
            }
            assertEquals(200, dlConn.responseCode)
            val downloaded = dlConn.inputStream.readBytes()
            assertEquals(String(payload, Charsets.UTF_8), String(downloaded, Charsets.UTF_8))

            // 6. Path traversal must be rejected
            val badConn = (URL("$base/api/download?path=../etc/passwd").openConnection() as HttpURLConnection).apply {
                setRequestProperty("Cookie", sessionCookie)
            }
            assertEquals(400, badConn.responseCode)

            // 7. Create subfolder, rename file, and delete renamed file
            val mkdirConn = (URL("$base/api/mkdir?path=&name=AltKlasor").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Cookie", sessionCookie)
            }
            assertEquals(200, mkdirConn.responseCode)
            assertTrue(File(tempDir, "AltKlasor").isDirectory)

            val renamedName = "yeni_ad_şğü.txt"
            val renameUrl = "$base/api/rename?path=${URLEncoder.encode(fileName, "UTF-8")}&newName=${URLEncoder.encode(renamedName, "UTF-8")}"
            val renameConn = (URL(renameUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Cookie", sessionCookie)
            }
            assertEquals(200, renameConn.responseCode)
            assertTrue(!File(tempDir, fileName).exists())
            assertTrue(File(tempDir, renamedName).exists())

            // 8. Move file into AltKlasor and reject moving AltKlasor into itself
            val moveUrl = "$base/api/move?path=${URLEncoder.encode(renamedName, "UTF-8")}&targetDir=AltKlasor"
            val moveConn = (URL(moveUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Cookie", sessionCookie)
            }
            assertEquals(200, moveConn.responseCode)
            assertTrue(!File(tempDir, renamedName).exists())
            assertTrue(File(tempDir, "AltKlasor/$renamedName").exists())

            val badMoveConn = (URL("$base/api/move?path=AltKlasor&targetDir=AltKlasor").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Cookie", sessionCookie)
            }
            assertEquals(409, badMoveConn.responseCode)

            // 9. Thumbnail endpoint check
            val imgFile = File(tempDir, "foto.jpg").apply { writeBytes(fakeThumb) }
            assertTrue(imgFile.exists())
            val thumbConn = (URL("$base/api/thumb?path=foto.jpg&size=200").openConnection() as HttpURLConnection).apply {
                setRequestProperty("Cookie", sessionCookie)
            }
            assertEquals(200, thumbConn.responseCode)
            assertEquals("image/jpeg", thumbConn.contentType)
            assertEquals(fakeThumb.size, thumbConn.inputStream.readBytes().size)

            // 10. Delete moved file
            val delUrl = "$base/api/delete?path=${URLEncoder.encode("AltKlasor/$renamedName", "UTF-8")}"
            val delConn = (URL(delUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "DELETE"
                setRequestProperty("Cookie", sessionCookie)
            }
            assertEquals(200, delConn.responseCode)
            assertTrue(!File(tempDir, "AltKlasor/$renamedName").exists())
        } finally {
            server.stop()
            tempDir.deleteRecursively()
        }
    }
}
