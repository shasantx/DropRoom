package com.shasant.droproom.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCode2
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
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Precision 6-blade optical aperture emblem with Shutter Amber iris.
 */
@Composable
fun DropRoomLogo(size: Dp = 36.dp, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val center = Offset(w / 2f, w / 2f)
        val outerR = w * 0.43f
        val innerR = w * 0.19f
        val bladeStroke = w * 0.055f

        drawCircle(
            color = Color.White.copy(alpha = 0.16f),
            radius = outerR,
            center = center,
            style = Stroke(width = w * 0.025f)
        )

        for (i in 0 until 6) {
            val a1 = (i * 60.0 - 90.0) * PI / 180.0
            val a2 = ((i * 60.0) + 28.0 - 90.0) * PI / 180.0
            val start = Offset(
                center.x + (outerR * 0.92f * cos(a1)).toFloat(),
                center.y + (outerR * 0.92f * sin(a1)).toFloat()
            )
            val end = Offset(
                center.x + (innerR * 1.15f * cos(a2)).toFloat(),
                center.y + (innerR * 1.15f * sin(a2)).toFloat()
            )
            drawLine(
                color = Color.White.copy(alpha = 0.9f),
                start = start,
                end = end,
                strokeWidth = bladeStroke,
                cap = StrokeCap.Round
            )
        }

        drawCircle(
            color = Color(0xFF07080B),
            radius = innerR,
            center = center
        )
        drawCircle(
            color = DropRoomColors.ShutterAmber,
            radius = innerR,
            center = center,
            style = Stroke(width = w * 0.06f)
        )
        drawCircle(
            color = DropRoomColors.ShutterAmber,
            radius = w * 0.075f,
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

    var showQrCard by remember { mutableStateOf(true) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameDraft by remember(roomName) { mutableStateOf(roomName) }

    val peopleCount = remember(items) { items.map { it.uploader }.distinct().size }
    val totalBytes = remember(items) { items.sumOf { it.size } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DropRoomColors.ObsidianBg)
    ) {
        // Restrained single-hue optical top glow
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            DropRoomColors.ShutterAmber.copy(alpha = 0.09f),
                            Color.Transparent
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 112.dp)
        ) {
            // Minimal Editorial Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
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
                    DropRoomLogo(size = 34.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = roomName,
                            color = DropRoomColors.TextPrimary,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.6).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${items.size} items · $peopleCount ${if (peopleCount == 1) "person" else "people"} · ${NetworkHelper.formatBytes(totalBytes)}",
                            color = DropRoomColors.TextSecondary,
                            fontSize = 12.5.sp,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }
                }

                // Quiet Live / Network Status Pill
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(DropRoomColors.SurfaceCard)
                        .border(1.dp, DropRoomColors.Hairline, CircleShape)
                        .clickable(onClick = onRefreshNetwork)
                        .padding(horizontal = 11.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (endpoint != null) DropRoomColors.Positive else DropRoomColors.Warning)
                    )
                    Text(
                        text = when {
                            endpoint == null -> "Offline"
                            endpoint.isHotspot -> "Hotspot"
                            else -> "Live"
                        },
                        color = if (endpoint != null) DropRoomColors.TextPrimary else DropRoomColors.Warning,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Collapsible Dynamic-Island Style QR Invite Capsule
            AnimatedVisibility(
                visible = showQrCard,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    if (qrBitmap != null && url != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(28.dp))
                                .background(Color(0xFF0A0B0F))
                                .border(1.dp, DropRoomColors.HairlineStrong, RoundedCornerShape(28.dp))
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            // Crisp white QR — no loud colored border
                            Box(
                                modifier = Modifier
                                    .size(132.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Color.White)
                                    .padding(9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    bitmap = qrBitmap,
                                    contentDescription = "DropRoom QR Code",
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Scan to join",
                                    color = DropRoomColors.TextPrimary,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = (-0.3).sp
                                )
                                Text(
                                    text = "Guests scan with iPhone or Android Camera. Zero app needed.",
                                    color = DropRoomColors.TextSecondary,
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(DropRoomColors.SurfaceElevated)
                                        .border(1.dp, DropRoomColors.Hairline, CircleShape)
                                        .clickable {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText("DropRoom URL", url))
                                            Toast.makeText(context, "Copied link", Toast.LENGTH_SHORT).show()
                                        }
                                        .padding(horizontal = 11.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = url.removePrefix("http://"),
                                        color = DropRoomColors.ShutterAmberSoft,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = TextStyle(fontFeatureSettings = "tnum")
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = "Copy",
                                        tint = DropRoomColors.TextSecondary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(28.dp))
                                .background(Color(0xFF0A0B0F))
                                .border(1.dp, DropRoomColors.HairlineStrong, RoundedCornerShape(28.dp))
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WifiTethering,
                                contentDescription = null,
                                tint = DropRoomColors.ShutterAmberSoft,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Connect to Wi-Fi or turn on Hotspot",
                                color = DropRoomColors.TextPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(DropRoomColors.AmberPillBg)
                                        .border(1.dp, DropRoomColors.AmberPillBorder, CircleShape)
                                        .clickable {
                                            runCatching { context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS)) }
                                        }
                                        .padding(horizontal = 16.dp, vertical = 9.dp)
                                ) {
                                    Text("Hotspot", color = DropRoomColors.ShutterAmberSoft, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(DropRoomColors.GraphitePillBg)
                                        .clickable(onClick = onRefreshNetwork)
                                        .padding(horizontal = 14.dp, vertical = 9.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Refresh, null, tint = Color.White, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text("Retry", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Quiet Section Header above Photos Grid
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 14.dp, top = 16.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Shared Wall",
                    color = DropRoomColors.TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.2.sp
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
                            contentDescription = "Clear",
                            tint = DropRoomColors.TextSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Clear", color = DropRoomColors.TextSecondary, fontSize = 12.5.sp)
                    }
                }
            }

            // Edge-to-Edge iOS Photos Style 3-Column Grid
            if (items.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(DropRoomColors.SurfaceCard)
                        .border(1.dp, DropRoomColors.Hairline, RoundedCornerShape(22.dp))
                        .padding(vertical = 44.dp, horizontal = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Photos dropped by friends or added by you will appear here live in original quality.",
                        color = DropRoomColors.TextSecondary,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 20.sp
                    )
                }
            } else {
                val rows = items.chunked(3)
                Column(
                    modifier = Modifier.padding(horizontal = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    rows.forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            rowItems.forEach { item ->
                                PhotoWallTile(item = item, modifier = Modifier.weight(1f))
                            }
                            repeat(3 - rowItems.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        // Floating Bottom Glass Pill Dock (iOS 26 Photos style)
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 14.dp)
                .clip(CircleShape)
                .background(Color(0xE60B0C10))
                .border(1.dp, DropRoomColors.HairlineStrong, CircleShape)
                .padding(horizontal = 8.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // QR Toggle Icon Pill
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(if (showQrCard) DropRoomColors.SurfaceElevated else Color.Transparent)
                    .border(
                        1.dp,
                        if (showQrCard) DropRoomColors.HairlineStrong else Color.Transparent,
                        CircleShape
                    )
                    .clickable { showQrCard = !showQrCard },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.QrCode2,
                    contentDescription = "Toggle QR",
                    tint = if (showQrCard) DropRoomColors.TextPrimary else DropRoomColors.TextSecondary,
                    modifier = Modifier.size(21.dp)
                )
            }

            // Save All Graphite Pill
            Row(
                modifier = Modifier
                    .height(44.dp)
                    .clip(CircleShape)
                    .background(DropRoomColors.GraphitePillBg)
                    .clickable(enabled = items.isNotEmpty(), onClick = onSaveAllToGallery)
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = null,
                    tint = if (items.isNotEmpty()) Color.White else DropRoomColors.TextSecondary,
                    modifier = Modifier.size(17.dp)
                )
                Text(
                    text = "Save All",
                    color = if (items.isNotEmpty()) Color.White else DropRoomColors.TextSecondary,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            // Add Photos Shutter Amber Tint Pill (exact optical restraint as Androp's Accept pill)
            Row(
                modifier = Modifier
                    .height(44.dp)
                    .clip(CircleShape)
                    .background(DropRoomColors.AmberPillBg)
                    .border(1.dp, DropRoomColors.AmberPillBorder, CircleShape)
                    .clickable(onClick = onAddPhotos)
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    tint = DropRoomColors.ShutterAmberSoft,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Add",
                    color = DropRoomColors.ShutterAmberSoft,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = DropRoomColors.SurfaceElevated,
            title = { Text("Rename Room", color = Color.White, fontWeight = FontWeight.SemiBold) },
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
                    Text("Save", color = DropRoomColors.ShutterAmberSoft, fontWeight = FontWeight.SemiBold)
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
private fun PhotoWallTile(item: RoomItem, modifier: Modifier = Modifier) {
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
            .clip(RoundedCornerShape(8.dp))
            .background(DropRoomColors.SurfaceElevated)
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
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        // Subtle bottom-left uploader pill
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(5.dp)
                .clip(CircleShape)
                .background(Color(0x99000000))
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Text(
                text = item.uploader,
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (item.likes > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(5.dp)
                    .clip(CircleShape)
                    .background(Color(0x99000000))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "★ ${item.likes}",
                    color = DropRoomColors.ShutterAmberSoft,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            }
        }
    }
}
