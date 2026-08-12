package com.qcamera.app.ui.album

import android.content.Intent
import android.net.Uri
import android.widget.ImageView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.qcamera.app.camera.showToast
import com.qcamera.app.data.MediaItem
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumScreen(
    onBack: () -> Unit,
    onOpenGroup: (String) -> Unit,
    vm: AlbumViewModel = viewModel(),
) {
    val groups by vm.groups.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.refresh() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("相册") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        if (groups.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("还没有分组")
            }
        } else {
            LazyColumn(Modifier.padding(padding)) {
                items(groups, key = { it.id }) { group ->
                    ListItem(
                        headlineContent = { Text(group.displayName) },
                        supportingContent = {
                            Text(
                                buildString {
                                    append(if (group.isDaily) "日常  " else "工作  ")
                                    append("${group.itemCount} 个文件")
                                },
                            )
                        },
                        leadingContent = { CoverThumb(group.coverUri, group.itemCount) },
                        modifier = Modifier.clickable { onOpenGroup(group.id) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupDetailScreen(
    groupId: String,
    onBack: () -> Unit,
    onOpenItem: (MediaItem) -> Unit,
    vm: AlbumViewModel = viewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val groups by vm.groups.collectAsStateWithLifecycle()
    val media by vm.media.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }
    val group = groups.find { it.id == groupId }

    LaunchedEffect(groupId) {
        vm.refresh()
        vm.loadGroup(groupId)
    }

    fun share(asZip: Boolean) {
        scope.launch {
            val intent = vm.share(groupId, asZip)
            if (intent == null) {
                showToast(context, "这一组还没有文件")
            } else {
                context.startActivity(Intent.createChooser(intent, "发送本组"))
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(group?.displayName ?: "分组") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(onClick = { share(false) }) {
                        Icon(Icons.Default.Share, contentDescription = "发送本组")
                    }
                    Box {
                        IconButton(onClick = { menu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "更多")
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text("发送本组") },
                                onClick = { menu = false; share(false) },
                            )
                            DropdownMenuItem(
                                text = { Text("压缩后发送") },
                                onClick = { menu = false; share(true) },
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (media.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("这一组还是空的")
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.padding(padding),
                contentPadding = PaddingValues(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(media, key = { it.uri.toString() + it.name }) { item ->
                    Box(
                        Modifier
                            .aspectRatio(1f)
                            .background(Color.DarkGray)
                            .clickable { onOpenItem(item) },
                    ) {
                        MediaThumb(item)
                        if (item.isVideo) {
                            Text(
                                "视频",
                                color = Color.White,
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(6.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CoverThumb(uri: Uri?, count: Int) {
    Box(
        Modifier
            .padding(4.dp)
            .fillMaxWidth(0.2f),
    ) {
        if (uri != null) {
            AndroidView(
                factory = { ctx ->
                    ImageView(ctx).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        setImageURI(uri)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
            )
        }
    }
}

@Composable
private fun MediaThumb(item: MediaItem) {
    AndroidView(
        factory = { ctx ->
            ImageView(ctx).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                setImageURI(item.file?.let { Uri.fromFile(it) } ?: item.uri)
            }
        },
        modifier = Modifier.fillMaxSize(),
    )
}
