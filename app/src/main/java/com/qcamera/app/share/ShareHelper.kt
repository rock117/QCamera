package com.qcamera.app.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.qcamera.app.data.GroupRepository
import com.qcamera.app.data.MediaItem

class ShareHelper(
    private val context: Context,
    private val groups: GroupRepository,
) {
    suspend fun shareMedia(items: List<MediaItem>): Intent? {
        if (items.isEmpty()) return null
        val uris = groups.copyToCacheForShare(items)
        return buildSendIntent(uris, mimeOf(items))
    }

    suspend fun shareGroupAsZip(groupId: String): Intent? {
        val zip = groups.zipGroup(groupId)
        if (!zip.exists() || zip.length() == 0L) return null
        val uri = groups.zipUri(zip)
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newRawUri(zip.name, uri)
        }
    }

    fun chunkImages(items: List<MediaItem>, size: Int = WECHAT_IMAGE_LIMIT): List<List<MediaItem>> {
        val images = items.filter { !it.isVideo }
        if (images.isEmpty()) return emptyList()
        return images.chunked(size)
    }

    private fun buildSendIntent(uris: List<Uri>, mime: String): Intent {
        return if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uris.first())
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                clipData = ClipData.newRawUri("", uris.first())
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = mime
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                clipData = ClipData.newRawUri("", uris.first()).also { data ->
                    uris.drop(1).forEach { data.addItem(ClipData.Item(it)) }
                }
            }
        }
    }

    private fun mimeOf(items: List<MediaItem>): String {
        val hasImage = items.any { !it.isVideo }
        val hasVideo = items.any { it.isVideo }
        return when {
            hasImage && hasVideo -> "*/*"
            hasVideo -> "video/mp4"
            else -> "image/jpeg"
        }
    }

    companion object {
        const val WECHAT_IMAGE_LIMIT = 9
    }
}
