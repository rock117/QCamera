package com.qcamera.app.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.qcamera.app.app
import com.qcamera.app.camera.showToast
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pathLabel by remember { mutableStateOf("应用目录") }

    fun reload() {
        scope.launch {
            val uri = context.app.groups.currentTreeUri()
            pathLabel = uri?.toString() ?: "应用专属目录（默认）"
        }
    }

    LaunchedEffect(Unit) { reload() }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try {
            context.contentResolver.takePersistableUriPermission(uri, flags)
        } catch (_: SecurityException) {
        }
        scope.launch {
            context.app.groups.persistTreeUri(uri)
            showToast(context, "保存路径已更新")
            reload()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("设置") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).padding(16.dp)) {
            ListItem(
                headlineContent = { Text("保存根目录") },
                supportingContent = { Text(pathLabel) },
            )
            Button(onClick = { picker.launch(null) }) {
                Text("选择文件夹")
            }
            OutlinedButton(
                onClick = {
                    scope.launch {
                        context.app.groups.clearTreeUri()
                        showToast(context, "已恢复为应用目录")
                        reload()
                    }
                },
                modifier = Modifier.padding(top = 8.dp),
            ) {
                Text("恢复默认")
            }
            Text(
                "之后新拍的照片和视频会写到该目录下的分组文件夹。日常拍摄进入「日常_日期」，工作分组可自行命名。",
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}
