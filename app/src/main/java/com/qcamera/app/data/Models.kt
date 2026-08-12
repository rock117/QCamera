package com.qcamera.app.data

import android.net.Uri

data class WorkGroup(
    val id: String,
    val displayName: String,
    val isDaily: Boolean,
    val lastModified: Long,
    val itemCount: Int,
    val coverUri: Uri?,
)

data class MediaItem(
    val uri: Uri,
    val name: String,
    val isVideo: Boolean,
    val lastModified: Long,
    val file: java.io.File?,
)
