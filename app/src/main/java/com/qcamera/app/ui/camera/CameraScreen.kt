package com.qcamera.app.ui.camera

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.widget.ImageView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.qcamera.app.camera.CameraController
import com.qcamera.app.camera.showToast
import com.qcamera.app.data.MediaItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun CameraScreen(
    onOpenAlbum: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenReview: (MediaItem) -> Unit,
    vm: CameraViewModel = viewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val camera = remember { CameraController(context.applicationContext) }

    var hasCamera by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var hasAudio by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var menuOpen by remember { mutableStateOf(false) }
    var nameDialog by remember { mutableStateOf<NameDialog?>(null) }
    var recordFile by remember { mutableStateOf<File?>(null) }
    var recordStartedAt by remember { mutableStateOf(0L) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        hasCamera = result[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        hasAudio = result[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
    }

    LaunchedEffect(Unit) {
        if (!hasCamera) {
            permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
        }
    }

    DisposableEffect(hasCamera, lifecycleOwner) {
        if (hasCamera) {
            runCatching { camera.bind(lifecycleOwner) }
                .onFailure { error ->
                    if (error !is kotlinx.coroutines.CancellationException) {
                        showToast(context, "无法打开相机：${error.message}")
                    }
                }
        }
        onDispose {
            camera.unbind()
        }
    }

    LaunchedEffect(state.isRecording) {
        if (!state.isRecording) return@LaunchedEffect
        while (state.isRecording) {
            val elapsed = ((SystemClock.elapsedRealtime() - recordStartedAt) / 1000L).toInt()
            vm.setRecordSeconds(elapsed)
            delay(200)
        }
    }

    LaunchedEffect(state.message) {
        val msg = state.message ?: return@LaunchedEffect
        showToast(context, msg)
        vm.consumeMessage()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.refresh()
            if (event == Lifecycle.Event.ON_STOP && camera.isRecording) {
                camera.stopRecording()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    fun stopIfRecording() {
        if (camera.isRecording) camera.stopRecording()
    }

    fun capturePhoto() {
        if (state.busy || state.isRecording) return
        val file = vm.tempCaptureFile(false)
        camera.takePicture(file) { result ->
            result.fold(
                onSuccess = {
                    scope.launch {
                        val item = vm.saveCapture(it, false)
                        if (item == null) showToast(context, "保存失败")
                    }
                },
                onFailure = { showToast(context, "拍照失败：${it.message}") },
            )
        }
    }

    fun toggleRecord() {
        if (state.isRecording) {
            camera.stopRecording()
            return
        }
        if (!hasAudio) {
            permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
        }
        val file = vm.tempCaptureFile(true)
        recordFile = file
        recordStartedAt = SystemClock.elapsedRealtime()
        vm.setRecording(true, 0)
        camera.startRecording(file, hasAudio) { event ->
            when (event) {
                is VideoRecordEvent.Finalize -> {
                    vm.setRecording(false)
                    val duration = (SystemClock.elapsedRealtime() - recordStartedAt) / 1000L
                    if (event.hasError() || duration < 1) {
                        file.delete()
                        showToast(context, if (duration < 1) "录制太短" else "录像失败")
                    } else {
                        scope.launch {
                            val item = vm.saveCapture(file, true)
                            if (item == null) showToast(context, "保存失败")
                        }
                    }
                }
            }
        }
    }

    fun share(asZip: Boolean) {
        scope.launch {
            val intent = vm.shareCurrentGroup(asZip) ?: return@launch
            context.startActivity(Intent.createChooser(intent, "发送本组"))
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (hasCamera) {
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        controller = camera.previewController
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            PermissionDenied(
                onRequest = {
                    permissionLauncher.launch(
                        arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO),
                    )
                },
            )
        }

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            TopBar(
                groupName = state.group?.displayName ?: "日常",
                recording = state.isRecording,
                seconds = state.recordSeconds,
                menuOpen = menuOpen,
                groups = state.groups,
                currentId = state.group?.id,
                onToggleMenu = { if (!state.isRecording) menuOpen = !menuOpen },
                onDismissMenu = { menuOpen = false },
                onSelectGroup = {
                    vm.selectGroup(it)
                    menuOpen = false
                },
                onNewGroup = {
                    menuOpen = false
                    nameDialog = NameDialog.Create
                },
                onRename = {
                    menuOpen = false
                    nameDialog = NameDialog.Rename(state.group?.displayName.orEmpty())
                },
                onShare = {
                    menuOpen = false
                    share(false)
                },
                onZip = {
                    menuOpen = false
                    share(true)
                },
                onAlbum = {
                    menuOpen = false
                    onOpenAlbum()
                },
                onSettings = {
                    menuOpen = false
                    onOpenSettings()
                },
                onSwitchCamera = {
                    if (!state.isRecording) {
                        stopIfRecording()
                        camera.toggleLens()
                    }
                },
            )
            Spacer(Modifier.weight(1f))
            BottomBar(
                isVideoMode = state.isVideoMode,
                isRecording = state.isRecording,
                latest = state.latest,
                onMode = { if (!state.isRecording) vm.setVideoMode(it) },
                onShutter = {
                    if (state.isVideoMode) toggleRecord() else capturePhoto()
                },
                onThumb = { state.latest?.let(onOpenReview) },
            )
        }
    }

    when (val dialog = nameDialog) {
        NameDialog.Create -> NameInputDialog(
            title = "新建一组",
            initial = "",
            placeholder = "例如：3号楼裂缝",
            onDismiss = { nameDialog = null },
            onConfirm = {
                vm.createGroup(it.ifBlank { null })
                nameDialog = null
            },
        )
        is NameDialog.Rename -> NameInputDialog(
            title = "重命名当前组",
            initial = dialog.current,
            placeholder = "组名",
            onDismiss = { nameDialog = null },
            onConfirm = {
                if (it.isNotBlank()) vm.renameCurrent(it)
                nameDialog = null
            },
        )
        null -> Unit
    }
}

private sealed class NameDialog {
    data object Create : NameDialog()
    data class Rename(val current: String) : NameDialog()
}

@Composable
private fun TopBar(
    groupName: String,
    recording: Boolean,
    seconds: Int,
    menuOpen: Boolean,
    groups: List<com.qcamera.app.data.WorkGroup>,
    currentId: String?,
    onToggleMenu: () -> Unit,
    onDismissMenu: () -> Unit,
    onSelectGroup: (String) -> Unit,
    onNewGroup: () -> Unit,
    onRename: () -> Unit,
    onShare: () -> Unit,
    onZip: () -> Unit,
    onAlbum: () -> Unit,
    onSettings: () -> Unit,
    onSwitchCamera: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onSwitchCamera, enabled = !recording) {
            Icon(Icons.Default.Cameraswitch, contentDescription = "切换镜头", tint = Color.White)
        }
        Spacer(Modifier.weight(1f))
        if (recording) {
            Text(
                text = "录制中 %02d:%02d".format(seconds / 60, seconds % 60),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .background(Color(0xAAE53935), RoundedCornerShape(16.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
            Spacer(Modifier.weight(1f))
        } else {
            Box {
                Text(
                    text = "$groupName ▾",
                    color = Color.White,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0x66000000))
                        .clickable(onClick = onToggleMenu)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
                DropdownMenu(expanded = menuOpen, onDismissRequest = onDismissMenu) {
                    groups.take(12).forEach { group ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    buildString {
                                        append(group.displayName)
                                        if (group.itemCount > 0) append("  (${group.itemCount})")
                                    },
                                )
                            },
                            onClick = { onSelectGroup(group.id) },
                            leadingIcon = {
                                Icon(
                                    if (group.isDaily) Icons.Default.Folder else Icons.Default.PhotoLibrary,
                                    contentDescription = null,
                                )
                            },
                        )
                    }
                    HorizontalDivider()
                    DropdownMenuItem(text = { Text("新建一组") }, onClick = onNewGroup)
                    DropdownMenuItem(text = { Text("重命名当前组") }, onClick = onRename)
                    DropdownMenuItem(text = { Text("发送当前组") }, onClick = onShare)
                    DropdownMenuItem(text = { Text("压缩后发送") }, onClick = onZip)
                    DropdownMenuItem(text = { Text("相册") }, onClick = onAlbum)
                    DropdownMenuItem(
                        text = { Text("设置保存路径") },
                        onClick = onSettings,
                        leadingIcon = { Icon(Icons.Default.Settings, null) },
                    )
                }
            }
        }
        if (recording) {
            Spacer(Modifier.width(48.dp))
        }
    }
}

@Composable
private fun BottomBar(
    isVideoMode: Boolean,
    isRecording: Boolean,
    latest: MediaItem?,
    onMode: (Boolean) -> Unit,
    onShutter: () -> Unit,
    onThumb: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            ModeLabel("照片", selected = !isVideoMode && !isRecording) { onMode(false) }
            ModeLabel("视频", selected = isVideoMode || isRecording) { onMode(true) }
        }
        Spacer(Modifier.height(16.dp))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 28.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Spacer(Modifier.size(56.dp))
            ShutterButton(isVideoMode = isVideoMode, isRecording = isRecording, onClick = onShutter)
            ThumbButton(latest, onThumb)
        }
    }
}

@Composable
private fun ModeLabel(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text = text,
        color = if (selected) Color.Yellow else Color.White.copy(alpha = 0.7f),
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        fontSize = 16.sp,
        modifier = Modifier.clickable(onClick = onClick).padding(8.dp),
    )
}

@Composable
private fun ShutterButton(isVideoMode: Boolean, isRecording: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(78.dp)
            .border(4.dp, Color.White, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val inner = when {
            isRecording -> Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color(0xFFE53935))
            isVideoMode -> Modifier
                .size(58.dp)
                .clip(CircleShape)
                .background(Color(0xFFE53935))
            else -> Modifier
                .size(62.dp)
                .clip(CircleShape)
                .background(Color.White)
        }
        Box(inner)
    }
}

@Composable
private fun ThumbButton(latest: MediaItem?, onClick: () -> Unit) {
    Box(
        Modifier
            .size(56.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0x33FFFFFF))
            .clickable(enabled = latest != null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (latest != null) {
            AndroidView(
                factory = { ctx ->
                    ImageView(ctx).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        setImageURI(latest.uri.takeIf { it.scheme != "file" } ?: Uri.fromFile(latest.file))
                    }
                },
                update = { view ->
                    view.setImageURI(latest.file?.let { Uri.fromFile(it) } ?: latest.uri)
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun PermissionDenied(onRequest: () -> Unit) {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("需要相机权限才能拍照", color = Color.White)
        Spacer(Modifier.height(12.dp))
        TextButton(onClick = onRequest) { Text("授予权限") }
    }
}

@Composable
private fun NameInputDialog(
    title: String,
    initial: String,
    placeholder: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text(placeholder) },
                singleLine = true,
            )
        },
        confirmButton = { TextButton(onClick = { onConfirm(text.trim()) }) { Text("确定") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
