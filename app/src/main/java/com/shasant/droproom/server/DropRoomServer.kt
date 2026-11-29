package com.shasant.droproom.server

import com.shasant.droproom.model.ParticipantSummary
import com.shasant.droproom.model.RoomItem
import com.shasant.droproom.model.RoomStats
import io.ktor.http.ContentDisposition
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.call
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.cio.CIOApplicationEngine
import io.ktor.server.engine.embeddedServer
import io.ktor.server.plugins.cors.routing.CORS
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondFile
import io.ktor.server.response.respondOutputStream
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

interface ThumbnailGenerator {
    fun generateThumbnail(source: File, mime: String, destThumb: File): File?
}

object NoOpThumbnailGenerator : ThumbnailGenerator {
    override fun generateThumbnail(source: File, mime: String, destThumb: File): File? = null
}

interface RoomPowerLock {
    fun acquire()
    fun release()
}

object NoOpRoomPowerLock : RoomPowerLock {
    override fun acquire() = Unit
    override fun release() = Unit
}

class DropRoomServer(
    initialRoomName: String = "DropRoom",
    private val hostName: String = "Host",
    private val roomDir: File,
    private val webPortalHtmlProvider: () -> String,
    private val thumbnailGenerator: ThumbnailGenerator = NoOpThumbnailGenerator,
    private val powerLock: RoomPowerLock = NoOpRoomPowerLock,
    val port: Int = DEFAULT_PORT
) {
    companion object {
        const val DEFAULT_PORT = 8780
        private const val IO_BUFFER_BYTES = 512 * 1024 // 512 KB high-speed streaming buffer
    }

    private var engine: CIOApplicationEngine? = null
    private val activeTransfers = AtomicInteger(0)

    private val itemsDir = File(roomDir, "items").apply { mkdirs() }
    private val thumbsDir = File(roomDir, "thumbs").apply { mkdirs() }

    private val _roomName = MutableStateFlow(initialRoomName)
    val roomName: StateFlow<String> = _roomName.asStateFlow()

    private val _items = MutableStateFlow<List<RoomItem>>(emptyList())
    val items: StateFlow<List<RoomItem>> = _items.asStateFlow()

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private fun beginPowerBoost() {
        if (activeTransfers.incrementAndGet() == 1) {
            runCatching { powerLock.acquire() }
        }
    }

    private fun endPowerBoost() {
        if (activeTransfers.decrementAndGet().coerceAtLeast(0) == 0) {
            runCatching { powerLock.release() }
        }
    }

    fun setRoomName(name: String) {
        val cleaned = name.trim().ifBlank { "DropRoom" }
        _roomName.value = cleaned
    }

    fun stats(): RoomStats {
        val list = _items.value
        val byPerson = list.groupBy { it.uploader }
            .map { (name, group) -> ParticipantSummary(name, group.size) }
            .sortedByDescending { it.count }
        return RoomStats(
            roomName = _roomName.value,
            totalItems = list.size,
            totalBytes = list.sumOf { it.size },
            people = byPerson
        )
    }

    fun addLocalStream(
        fileName: String,
        mime: String,
        uploader: String,
        inputStream: InputStream
    ): RoomItem {
        val id = UUID.randomUUID().toString()
        val safeName = sanitizeRoomFileName(fileName)
        val effectiveMime = mime.ifBlank { guessRoomMimeType(safeName) }
        val target = File(itemsDir, "${id}_$safeName")

        var written = 0L
        BufferedInputStream(inputStream, IO_BUFFER_BYTES).use { inp ->
            BufferedOutputStream(FileOutputStream(target), IO_BUFFER_BYTES).use { out ->
                val buf = ByteArray(IO_BUFFER_BYTES)
                while (true) {
                    val r = inp.read(buf)
                    if (r <= 0) break
                    out.write(buf, 0, r)
                    written += r
                }
                out.flush()
            }
        }

        val thumbFile = runCatching {
            thumbnailGenerator.generateThumbnail(target, effectiveMime, File(thumbsDir, "$id.jpg"))
        }.getOrNull()

        val item = RoomItem(
            id = id,
            fileName = safeName,
            uploader = uploader.trim().ifBlank { hostName },
            size = written,
            mime = effectiveMime,
            file = target,
            thumbFile = thumbFile
        )
        synchronized(_items) {
            _items.value = listOf(item) + _items.value
        }
        return item
    }

    fun toggleLike(itemId: String): Int {
        var newLikes = 0
        synchronized(_items) {
            _items.value = _items.value.map { item ->
                if (item.id == itemId) {
                    newLikes = item.likes + 1
                    item.copy(likes = newLikes)
                } else {
                    item
                }
            }
        }
        return newLikes
    }

    fun deleteItem(itemId: String) {
        synchronized(_items) {
            val target = _items.value.firstOrNull { it.id == itemId }
            if (target != null) {
                runCatching { target.file.delete() }
                runCatching { target.thumbFile?.delete() }
                _items.value = _items.value.filterNot { it.id == itemId }
            }
        }
    }

    fun clearRoom() {
        synchronized(_items) {
            _items.value.forEach { item ->
                runCatching { item.file.delete() }
                runCatching { item.thumbFile?.delete() }
            }
            _items.value = emptyList()
        }
    }

    fun start() {
        if (engine != null) return
        engine = embeddedServer(CIO, port = port, host = "0.0.0.0") {
            install(CORS) {
                anyHost()
                allowMethod(HttpMethod.Get)
                allowMethod(HttpMethod.Post)
                allowMethod(HttpMethod.Options)
                allowHeader(HttpHeaders.ContentType)
            }

            routing {
                get("/") {
                    call.respondText(
                        text = webPortalHtmlProvider(),
                        contentType = ContentType.Text.Html
                    )
                }

                get("/api/room") {
                    val currentStats = stats()
                    val peopleArr = JSONArray()
                    currentStats.people.forEach { p ->
                        peopleArr.put(
                            JSONObject().apply {
                                put("name", p.name)
                                put("count", p.count)
                            }
                        )
                    }

                    val itemsArr = JSONArray()
                    _items.value.forEach { item ->
                        itemsArr.put(
                            JSONObject().apply {
                                put("id", item.id)
                                put("name", item.fileName)
                                put("uploader", item.uploader)
                                put("size", item.size)
                                put("mime", item.mime)
                                put("isImage", item.isImage)
                                put("isVideo", item.isVideo)
                                put("hasThumb", item.thumbFile != null && item.thumbFile.exists())
                                put("timestamp", item.timestamp)
                                put("likes", item.likes)
                            }
                        )
                    }

                    val json = JSONObject().apply {
                        put("roomName", currentStats.roomName)
                        put("hostName", hostName)
                        put("totalItems", currentStats.totalItems)
                        put("totalBytes", currentStats.totalBytes)
                        put("people", peopleArr)
                        put("items", itemsArr)
                    }
                    call.respondText(json.toString(), ContentType.Application.Json)
                }

                post("/api/upload") {
                    val rawName = call.request.queryParameters["name"] ?: "photo.jpg"
                    val safeName = sanitizeRoomFileName(rawName)
                    val mime = call.request.queryParameters["mime"]?.ifBlank { null }
                        ?: guessRoomMimeType(safeName)
                    val uploader = call.request.queryParameters["uploader"]?.trim()?.ifBlank { null }
                        ?: "Guest"

                    val id = UUID.randomUUID().toString()
                    val target = File(itemsDir, "${id}_$safeName")

                    beginPowerBoost()
                    val channel = call.receiveChannel()
                    var written = 0L
                    try {
                        withContext(Dispatchers.IO) {
                            BufferedOutputStream(FileOutputStream(target), IO_BUFFER_BYTES).use { out ->
                                val buf = ByteArray(IO_BUFFER_BYTES)
                                while (!channel.isClosedForRead) {
                                    val r = channel.readAvailable(buf, 0, buf.size)
                                    if (r <= 0) break
                                    out.write(buf, 0, r)
                                    written += r
                                }
                                out.flush()
                            }
                        }

                        val thumbFile = withContext(Dispatchers.IO) {
                            runCatching {
                                thumbnailGenerator.generateThumbnail(target, mime, File(thumbsDir, "$id.jpg"))
                            }.getOrNull()
                        }

                        val item = RoomItem(
                            id = id,
                            fileName = safeName,
                            uploader = uploader,
                            size = written,
                            mime = mime,
                            file = target,
                            thumbFile = thumbFile
                        )
                        synchronized(_items) {
                            _items.value = listOf(item) + _items.value
                        }

                        val resp = JSONObject().apply {
                            put("ok", true)
                            put("id", id)
                            put("bytes", written)
                        }
                        call.respondText(resp.toString(), ContentType.Application.Json)
                    } catch (t: Throwable) {
                        runCatching { target.delete() }
                        call.respond(
                            HttpStatusCode.InternalServerError,
                            JSONObject().put("error", t.message ?: "Upload failed").toString()
                        )
                    } finally {
                        endPowerBoost()
                    }
                }

                get("/api/items/{id}/thumb") {
                    val id = call.parameters["id"]
                    val item = _items.value.firstOrNull { it.id == id }
                    if (item == null) {
                        call.respond(HttpStatusCode.NotFound)
                        return@get
                    }
                    val fileToServe = when {
                        item.thumbFile != null && item.thumbFile.exists() -> item.thumbFile
                        item.isImage && item.file.exists() -> item.file
                        else -> null
                    }
                    if (fileToServe == null) {
                        call.respond(HttpStatusCode.NotFound)
                        return@get
                    }
                    call.response.header(HttpHeaders.CacheControl, "public, max-age=3600")
                    call.respondFile(fileToServe)
                }

                get("/api/items/{id}/raw") {
                    val id = call.parameters["id"]
                    val item = _items.value.firstOrNull { it.id == id }
                    if (item == null || !item.file.exists()) {
                        call.respond(HttpStatusCode.NotFound)
                        return@get
                    }
                    val disposition = ContentDisposition.Attachment.withParameter(
                        ContentDisposition.Parameters.FileName,
                        item.fileName
                    )
                    call.response.header(HttpHeaders.ContentDisposition, disposition.toString())
                    call.response.header(HttpHeaders.ContentLength, item.file.length().toString())
                    beginPowerBoost()
                    try {
                        call.respondFile(item.file)
                    } finally {
                        endPowerBoost()
                    }
                }

                post("/api/items/{id}/like") {
                    val id = call.parameters["id"]
                    if (id == null || _items.value.none { it.id == id }) {
                        call.respond(HttpStatusCode.NotFound)
                        return@post
                    }
                    val likes = toggleLike(id)
                    call.respondText(
                        JSONObject().put("id", id).put("likes", likes).toString(),
                        ContentType.Application.Json
                    )
                }

                get("/api/album.zip") {
                    val uploaderFilter = call.request.queryParameters["uploader"]?.trim()?.takeIf { it.isNotBlank() }
                    val selected = _items.value.filter {
                        it.file.exists() && (uploaderFilter == null || it.uploader.equals(uploaderFilter, ignoreCase = true))
                    }
                    if (selected.isEmpty()) {
                        call.respond(HttpStatusCode.NotFound, """{"error":"No items in room"}""")
                        return@get
                    }

                    val zipName = sanitizeRoomFileName(
                        if (uploaderFilter != null) "${_roomName.value}_${uploaderFilter}.zip"
                        else "${_roomName.value}.zip"
                    )
                    val disposition = ContentDisposition.Attachment.withParameter(
                        ContentDisposition.Parameters.FileName,
                        zipName
                    )
                    call.response.header(HttpHeaders.ContentDisposition, disposition.toString())

                    beginPowerBoost()
                    try {
                        call.respondOutputStream(ContentType.Application.Zip) {
                            ZipOutputStream(BufferedOutputStream(this, IO_BUFFER_BYTES)).use { zip ->
                                // Photos/videos are already compressed; level 0 streams at full Wi-Fi wire speed!
                                zip.setLevel(Deflater.NO_COMPRESSION)
                                val usedNames = HashSet<String>()
                                val buf = ByteArray(IO_BUFFER_BYTES)
                                for (item in selected) {
                                    var entryName = item.fileName
                                    var suffix = 1
                                    while (!usedNames.add(entryName)) {
                                        val dot = item.fileName.lastIndexOf('.')
                                        entryName = if (dot > 0) {
                                            "${item.fileName.substring(0, dot)}_$suffix${item.fileName.substring(dot)}"
                                        } else {
                                            "${item.fileName}_$suffix"
                                        }
                                        suffix++
                                    }
                                    zip.putNextEntry(ZipEntry(entryName))
                                    BufferedInputStream(FileInputStream(item.file), IO_BUFFER_BYTES).use { inp ->
                                        while (true) {
                                            val r = inp.read(buf)
                                            if (r <= 0) break
                                            zip.write(buf, 0, r)
                                        }
                                    }
                                    zip.closeEntry()
                                }
                                zip.flush()
                            }
                        }
                    } finally {
                        endPowerBoost()
                    }
                }
            }
        }
        engine?.start(wait = false)
        _isRunning.value = true
    }

    fun stop() {
        engine?.stop(gracePeriodMillis = 250, timeoutMillis = 1000)
        engine = null
        _isRunning.value = false
        runCatching { powerLock.release() }
    }
}

fun sanitizeRoomFileName(raw: String): String {
    val base = raw.substringAfterLast('/').substringAfterLast('\\').trim()
    val cleaned = base.replace(Regex("[^a-zA-Z0-9._()\\- ]"), "_")
    return cleaned.ifBlank { "droproom_${System.currentTimeMillis()}.bin" }
}

fun guessRoomMimeType(name: String): String {
    return when (name.substringAfterLast('.', "").lowercase()) {
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "heic", "heif" -> "image/heic"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "mp4", "m4v" -> "video/mp4"
        "mov" -> "video/quicktime"
        "pdf" -> "application/pdf"
        "zip" -> "application/zip"
        else -> "application/octet-stream"
    }
}
