package com.shasant.droproom

import com.shasant.droproom.server.DropRoomServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URL
import java.nio.file.Files
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream
import kotlin.random.Random

class DropRoomServerTest {

    private lateinit var tempDir: File
    private lateinit var server: DropRoomServer
    private var port: Int = 0

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("droproom-test-").toFile()
        port = ServerSocket(0).use { it.localPort }
        server = DropRoomServer(
            initialRoomName = "Pokhara Trip",
            hostName = "Shasant",
            roomDir = tempDir,
            webPortalHtmlProvider = { "<html><body>DropRoom Wall</body></html>" },
            port = port
        )
        server.start()
        Thread.sleep(300)
    }

    @After
    fun tearDown() {
        server.stop()
        tempDir.deleteRecursively()
    }

    @Test
    fun portalAndRoomMetadataRespondCorrectly() {
        val html = httpGet("http://127.0.0.1:$port/")
        assertEquals(200, html.first)
        assertTrue(html.second.contains("DropRoom Wall"))

        val room = JSONObject(httpGet("http://127.0.0.1:$port/api/room").second)
        assertEquals("Pokhara Trip", room.getString("roomName"))
        assertEquals(0, room.getInt("totalItems"))
    }

    @Test
    fun multiGuestParallelUploadsRawDownloadLikesAndZipAlbumWorkEndToEnd() {
        val uploads = listOf(
            Triple("IMG_01.HEIC", "Maya", Random.nextBytes(180 * 1024)),
            Triple("IMG_02.HEIC", "Maya", Random.nextBytes(220 * 1024)),
            Triple("IMG_03.JPG", "Aarav", Random.nextBytes(150 * 1024)),
            Triple("CLIP_01.MP4", "Aarav", Random.nextBytes(300 * 1024))
        )

        // Upload all 4 concurrently across 3 workers (simulating multiple friends at once)
        val pool = Executors.newFixedThreadPool(3)
        val ids = uploads.map { (name, uploader, bytes) ->
            pool.submit<String> {
                val resp = httpPostBinary(
                    "http://127.0.0.1:$port/api/upload?name=$name&uploader=$uploader",
                    bytes
                )
                assertEquals(200, resp.first)
                JSONObject(resp.second).getString("id")
            }
        }
        pool.shutdown()
        assertTrue(pool.awaitTermination(20, TimeUnit.SECONDS))
        val uploadedIds = ids.map { it.get() }

        // Verify room metadata reflects 4 items and 2 people
        val room = JSONObject(httpGet("http://127.0.0.1:$port/api/room").second)
        assertEquals(4, room.getInt("totalItems"))
        assertEquals(2, room.getJSONArray("people").length())

        // Verify original-quality raw download matches exact bytes
        val firstRaw = httpGetBytes("http://127.0.0.1:$port/api/items/${uploadedIds[0]}/raw")
        assertEquals(200, firstRaw.first)
        assertArrayEquals(uploads[0].third, firstRaw.second)

        // Verify Star/Like reaction increments cleanly
        val likeResp = httpPostEmpty("http://127.0.0.1:$port/api/items/${uploadedIds[0]}/like")
        assertEquals(200, likeResp.first)
        assertEquals(1, JSONObject(likeResp.second).getInt("likes"))

        // Verify streaming Download All (.zip) contains every file with exact bytes
        val zipResp = httpGetBytes("http://127.0.0.1:$port/api/album.zip")
        assertEquals(200, zipResp.first)

        val extracted = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(zipResp.second)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                extracted[entry.name] = zis.readBytes()
                zis.closeEntry()
            }
        }
        assertEquals(4, extracted.size)
        uploads.forEach { (name, _, expectedBytes) ->
            assertArrayEquals("ZIP entry $name mismatch", expectedBytes, extracted[name])
        }
    }

    private fun httpGet(url: String): Pair<Int, String> {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        return code to (stream?.bufferedReader()?.use { it.readText() } ?: "")
    }

    private fun httpGetBytes(url: String): Pair<Int, ByteArray> {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        val code = conn.responseCode
        val bytes = if (code in 200..299) conn.inputStream.use { it.readBytes() } else ByteArray(0)
        return code to bytes
    }

    private fun httpPostBinary(url: String, bytes: ByteArray): Pair<Int, String> {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/octet-stream")
        conn.setFixedLengthStreamingMode(bytes.size)
        conn.outputStream.use { it.write(bytes) }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        return code to (stream?.bufferedReader()?.use { it.readText() } ?: "")
    }

    private fun httpPostEmpty(url: String): Pair<Int, String> {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.outputStream.close()
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        return code to (stream?.bufferedReader()?.use { it.readText() } ?: "")
    }
}
