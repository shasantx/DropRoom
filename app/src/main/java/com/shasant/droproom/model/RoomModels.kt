package com.shasant.droproom.model

import java.io.File

data class RoomItem(
    val id: String,
    val fileName: String,
    val uploader: String,
    val size: Long,
    val mime: String,
    val file: File,
    val thumbFile: File?,
    val timestamp: Long = System.currentTimeMillis(),
    val likes: Int = 0
) {
    val isVideo: Boolean get() = mime.startsWith("video/")
    val isImage: Boolean get() = mime.startsWith("image/")
}

data class ParticipantSummary(
    val name: String,
    val count: Int
)

data class RoomStats(
    val roomName: String,
    val totalItems: Int,
    val totalBytes: Long,
    val people: List<ParticipantSummary>
)
