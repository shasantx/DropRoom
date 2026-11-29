package com.shasant.droproom.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shasant.droproom.model.RoomItem
import com.shasant.droproom.ui.theme.DropRoomColors
import com.shasant.droproom.util.LocalEndpoint
import com.shasant.droproom.util.NetworkHelper
import com.shasant.droproom.util.QrGenerator

@Composable
fun DropRoomLogo(size: Dp = 40.dp, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val pad = w * 0.14f
        val arm = w * 0.20f
        val stroke = w * 0.08f

        // 4 crisp viewfinder corner brackets
        val corners = listOf(
            Offset(pad, pad + arm) to Offset(pad, pad),
            Offset(pad, pad) to Offset(pad + arm, pad),
            Offset(w - pad - arm, pad) to Offset(w - pad, pad),
            Offset(w - pad, pad) to Offset(w - pad, pad + arm),
            Offset(pad, h - pad - arm) to Offset(pad, h - pad),
            Offset(pad, h - pad) to Offset(pad + arm, h - pad),
            Offset(w - pad - arm, h - pad) to Offset(w - pad, h - pad),
            Offset(w - pad, h - pad) to Offset(w - pad, h - pad - arm)
        )
        corners.forEach { (start, end) ->
            drawLine(
                color = Color.White,
                start = start,
                end = end,
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
        }

        // Shutter Amber ring + core dot
        val center = Offset(w / 2f, h / 2f)
        drawCircle(
            color = DropRoomColors.ShutterAmber,
            radius = w * 0.21f,
            center = center,
            style = Stroke(width = w * 0.055f)
        )
        drawCircle(
            color = DropRoomColors.ShutterAmber,
            radius = w * 0.115f,
            center = center
        )
    }
}

@Composable
fun DropRoomScreen(
    roomName: String,
    endpoint: LocalEndpoint?,
    port: Int,
    items: List<RoomItem>,
    onRenameRoom: (String) -> Unit,
    onRefreshNetwork: () -> Unit,
    onAddPhotos: () -> Unit,
    onSaveAllToGallery: () -> Unit,
    onClearRoom: () -> Unit
) {
    val context = LocalContext.current
    val url = endpoint?.let { "http://${it.ipAddress}:$port" }
    val qrBitmap = remember(url) { url?.let { QrGenerator.generate(it, 600)?.asImageBitmap() } }

    var showRenameDialog by remember { mutableStateOf(false) }
    var renameDraft by remember(roomName) { mutableStateOf(roomName) }

    val peopleCount = remember(items) { items.map { it.uploader }.distinct().size }
    val totalBytes = remember(items) { items.sumOf { it.size } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DropRoomColors.ObsidianBg)
    ) {
        // Subtle single-hue Shutter Amber ambient top glow
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            DropRoomColors.ShutterAmber.copy(alpha = 0.12f),
                            Color.Transparent
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clickable {
                            renameDraft = roomName
                            showRenameDialog = true
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(DropRoomColors.SurfaceCard)
                            .border(1.dp, DropRoomColors.AmberPillBorder, RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        DropRoomLogo(size = 28.dp)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = roomName,
                                color = DropRoomColors.TextPrimary,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.4).sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Rename room",
                                tint = DropRoomColors.TextSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Text(
                            text = "${items.size} items · $peopleCount ${if (peopleCount == 1) "person" else "people"} · ${NetworkHelper.formatBytes(totalBytes)}",
                            color = DropRoomColors.TextSecondary,
                            fontSize = 12.5.sp,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Live status pill
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (endpoint != null) DropRoomColors.Positive.copy(alpha = 0.13f)
                            else DropRoomColors.Warning.copy(alpha = 0.14f)
                        )
                        .border(
                            1.dp,
                            if (endpoint != null) DropRoomColors.Positive.copy(alpha = 0.30f)
                            else DropRoomColors.Warning.copy(alpha = 0.30f),
                            CircleShape
                        )
                        .clickable(onClick = onRefreshNetwork)
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (endpoint != null) DropRoomColors.Positive else DropRoomColors.Warning)
                    )
                    Text(
                        text = when {
                            endpoint == null -> "No Wi-Fi"
                            endpoint.isHotspot -> "Hotspot"
                            else -> "Live"
                        },
                        color = if (endpoint != null) DropRoomColors.Positive else DropRoomColors.Warning,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Room QR Invite Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(DropRoomColors.SurfaceCard)
                    .border(1.dp, DropRoomColors.Hairline, RoundedCornerShape(28.dp))
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Scan to Join Photo Wall",
                    color = DropRoomColors.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp
                )
                Spacer(modifier = Modifier.height(5.dp))
                Text(
                    text = "iPhone & Android guests scan with Camera · Zero app needed",
                    color = DropRoomColors.TextSecondary,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(18.dp))

                if (qrBitmap != null && url != null) {
                    Box(
                        modifier = Modifier
                            .size(204.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color.White)
                            .border(2.dp, DropRoomColors.ShutterAmber, RoundedCornerShape(22.dp))
                            .padding(12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = qrBitmap,
                            contentDescription = "DropRoom QR",
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(DropRoomColors.SurfaceElevated)
                            .border(1.dp, DropRoomColors.Hairline, CircleShape)
                            .clickable {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("DropRoom URL", url))
                                Toast.makeText(context, "Copied room link", Toast.LENGTH_SHORT).show()
                            }
                            .padding(horizontal = 15.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = url,
                            color = DropRoomColors.ShutterAmberSoft,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Copy",
                            tint = DropRoomColors.TextSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(DropRoomColors.SurfaceElevated)
                            .border(1.dp, DropRoomColors.Hairline, RoundedCornerShape(20.dp))
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WifiTethering,
                            contentDescription = null,
                            tint = DropRoomColors.ShutterAmber,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Connect to Wi-Fi or turn on Hotspot",
                            color = DropRoomColors.TextPrimary,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(DropRoomColors.ShutterAmber)
                                    .clickable {
                                        runCatching { context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS)) }
                                    }
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = "Hotspot Settings",
                                    color = Color(0xFF05060A),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(DropRoomColors.GraphitePillBg)
                                    .clickable(onClick = onRefreshNetwork)
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("Retry", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }

            // Host Action Pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(CircleShape)
                        .background(DropRoomColors.ShutterAmber)
                        .clickable(onClick = onAddPhotos),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddPhotoAlternate,
                        contentDescription = null,
                        tint = Color(0xFF05060A),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Add Photos",
                        color = Color(0xFF05060A),
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(CircleShape)
                        .background(DropRoomColors.AmberPillBg)
                        .border(1.dp, DropRoomColors.AmberPillBorder, CircleShape)
                        .clickable(enabled = items.isNotEmpty(), onClick = onSaveAllToGallery),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        tint = DropRoomColors.ShutterAmberSoft,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Save All",
                        color = DropRoomColors.ShutterAmberSoft,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Live Wall Section
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Live Photo Wall",
                    color = DropRoomColors.TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                if (items.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onClearRoom)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Clear room",
                            tint = DropRoomColors.TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Clear", color = DropRoomColors.TextSecondary, fontSize = 13.sp)
                    }
                }
            }

            if (items.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(DropRoomColors.SurfaceCard)
                        .border(1.dp, DropRoomColors.Hairline, RoundedCornerShape(22.dp))
                        .padding(vertical = 32.dp, horizontal = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Photos dropped by guests or added by you will appear live right here.",
                        color = DropRoomColors.TextSecondary,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                // 3-column live grid
                val rows = items.chunked(3)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    rows.forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowItems.forEach { item ->
                                RoomTile(item = item, modifier = Modifier.weight(1f))
                            }
                            repeat(3 - rowItems.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = DropRoomColors.SurfaceElevated,
            title = { Text("Rename Room", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    singleLine = true,
                    placeholder = { Text("e.g. Pokhara Trip") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onRenameRoom(renameDraft)
                    showRenameDialog = false
                }) {
                    Text("Save", color = DropRoomColors.ShutterAmber, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("Cancel", color = DropRoomColors.TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun RoomTile(item: RoomItem, modifier: Modifier = Modifier) {
    val thumbBmp = remember(item.id, item.thumbFile?.absolutePath) {
        val f = item.thumbFile?.takeIf { it.exists() } ?: item.file.takeIf { item.isImage && it.exists() }
        f?.let {
            runCatching {
                val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                BitmapFactory.decodeFile(it.absolutePath, opts)?.asImageBitmap()
            }.getOrNull()
        }
    }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(16.dp))
            .background(DropRoomColors.SurfaceElevated)
            .border(1.dp, DropRoomColors.Hairline, RoundedCornerShape(16.dp))
    ) {
        if (thumbBmp != null) {
            Image(
                bitmap = thumbBmp,
                contentDescription = item.fileName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = DropRoomColors.ShutterAmber,
                    modifier = Modifier.size(30.dp)
                )
            }
        }

        // Uploader badge
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(6.dp)
                .clip(CircleShape)
                .background(Color(0xB8000000))
                .padding(horizontal = 7.dp, vertical = 2.dp)
        ) {
            Text(
                text = item.uploader,
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (item.likes > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(Color(0xB8000000))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "★ ${item.likes}",
                    color = DropRoomColors.ShutterAmberSoft,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            }
        }
    }
}
