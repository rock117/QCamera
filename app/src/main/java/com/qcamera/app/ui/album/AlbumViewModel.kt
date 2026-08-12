package com.qcamera.app.ui.album

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.qcamera.app.app
import com.qcamera.app.data.MediaItem
import com.qcamera.app.data.WorkGroup
import com.qcamera.app.share.ShareHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AlbumViewModel(application: Application) : AndroidViewModel(application) {
    private val groupsRepo = application.app.groups
    private val shareHelper = application.app.shareHelper

    private val _groups = MutableStateFlow<List<WorkGroup>>(emptyList())
    val groups: StateFlow<List<WorkGroup>> = _groups.asStateFlow()

    private val _media = MutableStateFlow<List<MediaItem>>(emptyList())
    val media: StateFlow<List<MediaItem>> = _media.asStateFlow()

    fun refresh() {
        viewModelScope.launch {
            _groups.value = groupsRepo.listGroups()
        }
    }

    fun loadGroup(id: String) {
        viewModelScope.launch {
            _media.value = groupsRepo.listMedia(id)
        }
    }

    suspend fun share(groupId: String, asZip: Boolean): Intent? {
        val items = groupsRepo.listMedia(groupId)
        if (items.isEmpty()) return null
        return if (asZip) {
            shareHelper.shareGroupAsZip(groupId)
        } else {
            val images = items.filter { !it.isVideo }
            if (images.size > ShareHelper.WECHAT_IMAGE_LIMIT) {
                shareHelper.shareMedia(images.take(ShareHelper.WECHAT_IMAGE_LIMIT))
            } else {
                shareHelper.shareMedia(items)
            }
        }
    }
}
