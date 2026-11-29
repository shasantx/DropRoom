package com.shasant.droproom.util

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.provider.MediaStore
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.shasant.droproom.model.RoomItem
import com.shasant.droproom.server.RoomPowerLock
import com.shasant.droproom.server.ThumbnailGenerator
import com.shasant.droproom.server.sanitizeRoomFileName
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Locale

data class LocalEndpoint(
    val ipAddress: String,
    val interfaceName: String,
    val isHotspot: Boolean
)

object NetworkHelper {
    fun findLocalEndpoint(): LocalEndpoint? {
        val candidates = mutableListOf<LocalEndpoint>()
        val interfaces = runCatching { NetworkInterface.getNetworkInterfaces() }.getOrNull() ?: return null
        while (interfaces.hasMoreElements()) {
            val iface = interfaces.nextElement()
            if (!iface.isUp || iface.isLoopback || iface.isVirtual) continue
            val name = iface.name.lowercase(Locale.US)
            if (name.startsWith("rmnet") || name.startsWith("ccmni") || name.startsWith("tun") || name.startsWith("dummy")) {
                continue
            }
            val addrs = iface.inetAddresses
            while (addrs.hasMoreElements()) {
                val addr = addrs.nextElement()
                if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                    val ip = addr.hostAddress ?: continue
                    val isHotspot = name.startsWith("ap") || name.startsWith("swlan") || ip.startsWith("192.168.43.")
                    candidates.add(LocalEndpoint(ip, name, isHotspot))
                }
            }
        }
        return candidates.sortedByDescending { ep ->
            when {
                ep.interfaceName.startsWith("wlan") -> 100
                ep.isHotspot -> 90
                ep.interfaceName.startsWith("eth") -> 80
                else -> 50
            }
        }.firstOrNull()
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
        return String.format(Locale.US, "%.2f GB", mb / 1024.0)
    }
}

object QrGenerator {
    fun generate(content: String, sizePx: Int = 600): Bitmap? {
        if (content.isBlank()) return null
        return runCatching {
            val hints = mapOf(
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN to 1
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val dark = android.graphics.Color.parseColor("#05060A")
            val light = android.graphics.Color.WHITE
            for (y in 0 until sizePx) {
                for (x in 0 until sizePx) {
                    bitmap.setPixel(x, y, if (matrix.get(x, y)) dark else light)
                }
            }
            bitmap
        }.getOrNull()
    }
}

class AndroidThumbnailGenerator : ThumbnailGenerator {
    override fun generateThumbnail(source: File, mime: String, destThumb: File): File? {
        if (!mime.startsWith("image/")) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(source.absolutePath, bounds)
            val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
            if (maxDim <= 0) return null
            var sample = 1
            while (maxDim / sample > 420) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = BitmapFactory.decodeFile(source.absolutePath, opts) ?: return null
            FileOutputStream(destThumb).use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 78, out)
            }
            bmp.recycle()
            destThumb
        }.getOrNull()
    }
}

class AndroidRoomPowerLock(context: Context) : RoomPowerLock {
    private val appContext = context.applicationContext
    private var wifiLock: WifiManager.WifiLock? = null
    private var wakeLock: PowerManager.WakeLock? = null

    @Synchronized
    override fun acquire() {
        runCatching {
            val wm = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            if (wifiLock == null && wm != null) {
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    @Suppress("DEPRECATION")
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wifiLock = wm.createWifiLock(mode, "DropRoom::WifiLock").apply {
                    setReferenceCounted(false)
                }
            }
            if (wifiLock?.isHeld == false) wifiLock?.acquire()
        }
        runCatching {
            val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (wakeLock == null && pm != null) {
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "DropRoom::WakeLock").apply {
                    setReferenceCounted(false)
                }
            }
            if (wakeLock?.isHeld == false) wakeLock?.acquire(30 * 60 * 1000L)
        }
    }

    @Synchronized
    override fun release() {
        runCatching { if (wifiLock?.isHeld == true) wifiLock?.release() }
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
    }
}

object MediaStoreExporter {
    fun saveAllToGallery(context: Context, roomName: String, items: List<RoomItem>): Int {
        val folder = sanitizeRoomFileName(roomName).ifBlank { "DropRoom" }
        var saved = 0
        for (item in items) {
            if (!item.file.exists()) continue
            val ok = runCatching { saveSingle(context, folder, item) }.getOrDefault(false)
            if (ok) saved++
        }
        return saved
    }

    private fun saveSingle(context: Context, folder: String, item: RoomItem): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val base = when {
                item.isImage -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                item.isVideo -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
                else -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            }
            val dir = File(File(base, "DropRoom"), folder).apply { mkdirs() }
            val dest = File(dir, item.fileName)
            item.file.copyTo(dest, overwrite = true)
            return true
        }

        val resolver = context.contentResolver
        val (collection, relPath) = when {
            item.isImage -> MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to
                "${Environment.DIRECTORY_PICTURES}/DropRoom/$folder"
            item.isVideo -> MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to
                "${Environment.DIRECTORY_MOVIES}/DropRoom/$folder"
            else -> MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to
                "${Environment.DIRECTORY_DOWNLOADS}/DropRoom/$folder"
        }

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, item.fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, item.mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values) ?: return false
        val outStream = resolver.openOutputStream(uri) ?: return false
        BufferedInputStream(FileInputStream(item.file), 256 * 1024).use { inp ->
            BufferedOutputStream(outStream, 256 * 1024).use { out ->
                val buf = ByteArray(256 * 1024)
                while (true) {
                    val r = inp.read(buf)
                    if (r <= 0) break
                    out.write(buf, 0, r)
                }
                out.flush()
            }
        }
        resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        return true
    }
}
