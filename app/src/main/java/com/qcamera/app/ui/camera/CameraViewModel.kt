package com.qcamera.app.ui.camera

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.qcamera.app.app
import com.qcamera.app.data.MediaItem
import com.qcamera.app.data.WorkGroup
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

data class CameraUiState(
    val group: WorkGroup? = null,
    val groups: List<WorkGroup> = emptyList(),
    val latest: MediaItem? = null,
    val isVideoMode: Boolean = false,
    val isRecording: Boolean = false,
    val recordSeconds: Int = 0,
    val busy: Boolean = false,
    val message: String? = null,
    val savePathLabel: String = "应用目录",
)

class CameraViewModel(application: Application) : AndroidViewModel(application) {
    private val groupsRepo = application.app.groups
    private val shareHelper = application.app.shareHelper

    private val _state = MutableStateFlow(CameraUiState())
    val state: StateFlow<CameraUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val group = groupsRepo.resolveCurrentGroup()
            val all = groupsRepo.listGroups()
            val latest = groupsRepo.listMedia(group.id).firstOrNull()
            val tree = groupsRepo.currentTreeUri()
            _state.value = _state.value.copy(
                group = group,
                groups = all,
                latest = latest,
                savePathLabel = if (tree != null) "已选文件夹" else "应用目录",
                message = null,
            )
        }
    }

    fun consumeMessage() {
        _state.value = _state.value.copy(message = null)
    }

    fun setVideoMode(enabled: Boolean) {
        if (_state.value.isRecording) return
        _state.value = _state.value.copy(isVideoMode = enabled)
    }

    fun setRecording(recording: Boolean, seconds: Int = 0) {
        _state.value = _state.value.copy(isRecording = recording, recordSeconds = seconds)
    }

    fun setRecordSeconds(seconds: Int) {
        _state.value = _state.value.copy(recordSeconds = seconds)
    }

    fun selectGroup(id: String) {
        viewModelScope.launch {
            groupsRepo.selectGroup(id)
            refresh()
        }
    }

    fun createGroup(name: String?) {
        viewModelScope.launch {
            groupsRepo.createWorkGroup(name)
            refresh()
        }
    }

    fun renameCurrent(name: String) {
        val group = _state.value.group ?: return
        viewModelScope.launch {
            groupsRepo.renameGroup(group, name)
            refresh()
        }
    }

    suspend fun saveCapture(temp: File, isVideo: Boolean): MediaItem? {
        val group = _state.value.group ?: groupsRepo.resolveCurrentGroup()
        _state.value = _state.value.copy(busy = true)
        return try {
            val item = groupsRepo.importCapture(temp, group.id, isVideo)
            refresh()
            item
        } finally {
            _state.value = _state.value.copy(busy = false)
        }
    }

    suspend fun shareCurrentGroup(asZip: Boolean): android.content.Intent? {
        val group = _state.value.group ?: return null
        val items = groupsRepo.listMedia(group.id)
        if (items.isEmpty()) {
            _state.value = _state.value.copy(message = "这一组还没有照片")
            return null
        }
        return if (asZip) {
            shareHelper.shareGroupAsZip(group.id)
        } else {
            val images = items.filter { !it.isVideo }
            val videos = items.filter { it.isVideo }
            when {
                images.size > 9 -> {
                    _state.value = _state.value.copy(
                        message = "共 ${images.size} 张图，微信一次约 9 张。将先发送前 9 张，其余请再发或改用压缩包。",
                    )
                    shareHelper.shareMedia(images.take(9) + videos)
                }
                else -> shareHelper.shareMedia(items)
            }
        }
    }

    fun tempCaptureFile(isVideo: Boolean): File {
        val dir = File(getApplication<Application>().cacheDir, "capture").apply { mkdirs() }
        val ext = if (isVideo) "mp4" else "jpg"
        return File(dir, "tmp_${System.currentTimeMillis()}.$ext")
    }
}
