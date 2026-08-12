package com.qcamera.app

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.qcamera.app.data.MediaItem
import com.qcamera.app.ui.album.AlbumScreen
import com.qcamera.app.ui.album.GroupDetailScreen
import com.qcamera.app.ui.camera.CameraScreen
import com.qcamera.app.ui.review.ReviewScreen
import com.qcamera.app.ui.settings.SettingsScreen
import com.qcamera.app.ui.theme.QCameraTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            QCameraTheme {
                Surface(Modifier.fillMaxSize()) {
                    QCameraNav()
                }
            }
        }
    }
}

@Composable
private fun QCameraNav() {
    val nav = rememberNavController()
    NavHost(navController = nav, startDestination = "camera") {
        composable("camera") {
            CameraScreen(
                onOpenAlbum = { nav.navigate("album") },
                onOpenSettings = { nav.navigate("settings") },
                onOpenReview = { item -> nav.navigate(reviewRoute(item)) },
            )
        }
        composable("album") {
            AlbumScreen(
                onBack = { nav.popBackStack() },
                onOpenGroup = { id -> nav.navigate("group/${enc(id)}") },
            )
        }
        composable(
            route = "group/{id}",
            arguments = listOf(navArgument("id") { type = NavType.StringType }),
        ) { entry ->
            val id = dec(entry.arguments?.getString("id").orEmpty())
            GroupDetailScreen(
                groupId = id,
                onBack = { nav.popBackStack() },
                onOpenItem = { item -> nav.navigate(reviewRoute(item)) },
            )
        }
        composable("settings") {
            SettingsScreen(onBack = { nav.popBackStack() })
        }
        composable(
            route = "review/{uri}?video={video}&title={title}",
            arguments = listOf(
                navArgument("uri") { type = NavType.StringType },
                navArgument("video") { type = NavType.BoolType; defaultValue = false },
                navArgument("title") { type = NavType.StringType; defaultValue = "回看" },
            ),
        ) { entry ->
            val uri = Uri.parse(dec(entry.arguments?.getString("uri").orEmpty()))
            val video = entry.arguments?.getBoolean("video") == true
            val title = dec(entry.arguments?.getString("title") ?: "回看")
            ReviewScreen(uri = uri, isVideo = video, title = title, onBack = { nav.popBackStack() })
        }
    }
}

private fun reviewRoute(item: MediaItem): String {
    val uri = item.file?.let { Uri.fromFile(it).toString() } ?: item.uri.toString()
    return "review/${enc(uri)}?video=${item.isVideo}&title=${enc(item.name)}"
}

private fun enc(value: String): String = Uri.encode(value)

private fun dec(value: String): String = Uri.decode(value)
