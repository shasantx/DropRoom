package com.shasant.droproom

import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.shasant.droproom.server.DropRoomServer
import com.shasant.droproom.server.guessRoomMimeType
import com.shasant.droproom.service.DropRoomService
import com.shasant.droproom.ui.DropRoomScreen
import com.shasant.droproom.ui.theme.DropRoomTheme
import com.shasant.droproom.util.AndroidRoomPowerLock
import com.shasant.droproom.util.AndroidThumbnailGenerator
import com.shasant.droproom.util.LocalEndpoint
import com.shasant.droproom.util.MediaStoreExporter
import com.shasant.droproom.util.NetworkHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : ComponentActivity() {

    private lateinit var server: DropRoomServer
    private var endpoint by mutableStateOf<LocalEndpoint?>(null)
    private lateinit var hostName: String

    private val pickPhotosLauncher = registerForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) {
            importHostUris(uris)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.BLACK),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.BLACK)
        )

        hostName = Build.MODEL.ifBlank { "Host" }
        val roomDir = File(cacheDir, "droproom_active").apply { mkdirs() }
        val portalHtml = assets.open("room_portal.html").bufferedReader().use { it.readText() }

        server = DropRoomServer(
            initialRoomName = "DropRoom",
            hostName = hostName,
            roomDir = roomDir,
            webPortalHtmlProvider = { portalHtml },
            thumbnailGenerator = AndroidThumbnailGenerator(),
            powerLock = AndroidRoomPowerLock(applicationContext)
        )
        server.start()
        runCatching { DropRoomService.start(this) }
        endpoint = NetworkHelper.findLocalEndpoint()

        setContent {
            DropRoomTheme {
                val roomName by server.roomName.collectAsState()
                val items by server.items.collectAsState()

                DropRoomScreen(
                    roomName = roomName,
                    endpoint = endpoint,
                    port = server.port,
                    items = items,
                    onRenameRoom = { server.setRoomName(it) },
                    onRefreshNetwork = { endpoint = NetworkHelper.findLocalEndpoint() },
                    onAddPhotos = {
                        pickPhotosLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                        )
                    },
                    onSaveAllToGallery = {
                        val snapshot = server.items.value
                        val name = server.roomName.value
                        lifecycleScope.launch(Dispatchers.IO) {
                            val count = MediaStoreExporter.saveAllToGallery(applicationContext, name, snapshot)
                            withContext(Dispatchers.Main) {
                                Toast.makeText(
                                    this@MainActivity,
                                    "Saved $count item(s) to Gallery/DropRoom",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    },
                    onClearRoom = {
                        server.clearRoom()
                        Toast.makeText(this, "Room cleared", Toast.LENGTH_SHORT).show()
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        endpoint = NetworkHelper.findLocalEndpoint()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) {
            server.stop()
            runCatching { DropRoomService.stop(this) }
        }
    }

    private fun importHostUris(uris: List<Uri>) {
        lifecycleScope.launch(Dispatchers.IO) {
            var added = 0
            for (uri in uris) {
                var name = "photo_${System.currentTimeMillis()}.jpg"
                runCatching {
                    contentResolver.query(uri, null, null, null, null)?.use { c ->
                        if (c.moveToFirst()) {
                            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (idx >= 0) name = c.getString(idx) ?: name
                        }
                    }
                }
                val mime = contentResolver.getType(uri) ?: guessRoomMimeType(name)
                contentResolver.openInputStream(uri)?.use { stream ->
                    server.addLocalStream(name, mime, hostName, stream)
                    added++
                }
            }
            withContext(Dispatchers.Main) {
                Toast.makeText(this@MainActivity, "Added $added item(s) to room", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
