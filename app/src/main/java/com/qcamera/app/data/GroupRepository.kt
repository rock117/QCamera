package com.qcamera.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class GroupRepository(
    private val context: Context,
    private val settings: SettingsStore,
) {
    private val appRoot: File
        get() = File(context.getExternalFilesDir(null), "QCamera").also { it.mkdirs() }

    suspend fun currentTreeUri(): Uri? =
        settings.saveTreeUri.first()?.takeIf { it.isNotBlank() }?.let(Uri::parse)

    suspend fun resolveCurrentGroup(): WorkGroup {
        val today = ensureDailyGroup()
        val savedId = settings.currentGroupId.first()
        if (savedId.isNullOrBlank()) {
            settings.setCurrentGroupId(today.id)
            return today
        }
        val groups = listGroups()
        val saved = groups.find { it.id == savedId }
        if (saved == null || (saved.isDaily && saved.id != today.id)) {
            settings.setCurrentGroupId(today.id)
            return today
        }
        return saved
    }

    suspend fun selectGroup(id: String): WorkGroup {
        val group = listGroups().find { it.id == id } ?: ensureDailyGroup()
        settings.setCurrentGroupId(group.id)
        return group
    }

    suspend fun ensureDailyGroup(): WorkGroup = withContext(Dispatchers.IO) {
        val id = dailyId(Date())
        ensureFolder(id)
        listGroups().find { it.id == id } ?: WorkGroup(
            id = id,
            displayName = displayNameOf(id),
            isDaily = true,
            lastModified = System.currentTimeMillis(),
            itemCount = 0,
            coverUri = null,
        )
    }

    suspend fun createWorkGroup(rawName: String?): WorkGroup = withContext(Dispatchers.IO) {
        val id = uniqueFolderName(sanitize(rawName?.ifBlank { null } ?: defaultWorkName()))
        ensureFolder(id)
        settings.setCurrentGroupId(id)
        listGroups().find { it.id == id } ?: WorkGroup(
            id = id,
            displayName = displayNameOf(id),
            isDaily = false,
            lastModified = System.currentTimeMillis(),
            itemCount = 0,
            coverUri = null,
        )
    }

    suspend fun renameGroup(group: WorkGroup, newName: String): WorkGroup = withContext(Dispatchers.IO) {
        val target = uniqueFolderName(sanitize(newName))
        if (target == group.id) return@withContext group
        renameFolder(group.id, target)
        settings.setCurrentGroupId(target)
        listGroups().find { it.id == target } ?: group.copy(
            id = target,
            displayName = displayNameOf(target),
            isDaily = isDailyId(target),
        )
    }

    suspend fun listGroups(): List<WorkGroup> = withContext(Dispatchers.IO) {
        folderNames()
            .map { id -> groupFromFolder(id) }
            .sortedWith(
                compareByDescending<WorkGroup> { it.isDaily && it.id == dailyId(Date()) }
                    .thenByDescending { it.lastModified },
            )
    }

    suspend fun listMedia(groupId: String): List<MediaItem> = withContext(Dispatchers.IO) {
        mediaInFolder(groupId).sortedByDescending { it.lastModified }
    }

    suspend fun importCapture(temp: File, groupId: String, isVideo: Boolean): MediaItem? =
        withContext(Dispatchers.IO) {
            if (!temp.exists() || temp.length() == 0L) {
                temp.delete()
                return@withContext null
            }
            ensureFolder(groupId)
            val name = captureFileName(isVideo)
            val item = writeIntoFolder(groupId, name, temp, isVideo)
            temp.delete()
            item
        }

    fun shareableUris(items: List<MediaItem>): List<Uri> {
        return items.map { item ->
            val file = item.file
            if (file != null && file.exists()) {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            } else {
                item.uri
            }
        }
    }

    suspend fun copyToCacheForShare(items: List<MediaItem>): List<Uri> = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        items.mapIndexed { index, item ->
            val dest = File(dir, "%03d_%s".format(index, item.name))
            if (item.file != null && item.file.exists()) {
                item.file.copyTo(dest, overwrite = true)
            } else {
                context.contentResolver.openInputStream(item.uri)?.use { input ->
                    dest.outputStream().use { input.copyTo(it) }
                }
            }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", dest)
        }
    }

    suspend fun zipGroup(groupId: String): File = withContext(Dispatchers.IO) {
        val items = mediaInFolder(groupId)
        val zipDir = File(context.cacheDir, "zip").apply { mkdirs() }
        val zipFile = File(zipDir, "${sanitize(groupId)}.zip")
        java.util.zip.ZipOutputStream(zipFile.outputStream().buffered()).use { zos ->
            items.forEach { item ->
                zos.putNextEntry(java.util.zip.ZipEntry(item.name))
                if (item.file != null && item.file.exists()) {
                    item.file.inputStream().use { it.copyTo(zos) }
                } else {
                    context.contentResolver.openInputStream(item.uri)?.use { it.copyTo(zos) }
                }
                zos.closeEntry()
            }
        }
        zipFile
    }

    fun zipUri(file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    suspend fun persistTreeUri(uri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try {
            context.contentResolver.takePersistableUriPermission(uri, flags)
        } catch (_: SecurityException) {
        }
        settings.setSaveTreeUri(uri.toString())
        ensureDailyGroup()
    }

    suspend fun clearTreeUri() {
        settings.setSaveTreeUri(null)
        ensureDailyGroup()
    }

    fun displayNameOf(id: String): String {
        val daily = DAILY_REGEX.matchEntire(id) ?: return id
        val date = daily.groupValues[1]
        return "日常 ${date.substring(5).replace("-", "-")}"
    }

    private fun dailyId(date: Date): String =
        "日常_${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(date)}"

    private fun isDailyId(id: String): Boolean = DAILY_REGEX.matches(id)

    private fun defaultWorkName(): String =
        SimpleDateFormat("MMdd_HHmm", Locale.US).format(Date())

    private fun sanitize(name: String): String =
        name.trim().replace(Regex("""[\\/:*?"<>|]"""), "_").ifBlank { defaultWorkName() }

    private fun captureFileName(isVideo: Boolean): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val prefix = if (isVideo) "VID" else "IMG"
        val ext = if (isVideo) "mp4" else "jpg"
        return "${prefix}_${stamp}.$ext"
    }

    private suspend fun uniqueFolderName(base: String): String {
        val existing = folderNames().toSet()
        if (base !in existing) return base
        var i = 2
        while ("${base}_$i" in existing) i++
        return "${base}_$i"
    }

    private suspend fun folderNames(): List<String> {
        val tree = currentTreeOrNull()
        return if (tree != null) {
            tree.listFiles().filter { it.isDirectory }.mapNotNull { it.name }
        } else {
            appRoot.listFiles()?.filter { it.isDirectory }?.map { it.name } ?: emptyList()
        }
    }

    private suspend fun ensureFolder(id: String) {
        val tree = currentTreeOrNull()
        if (tree != null) {
            if (tree.findFile(id) == null) tree.createDirectory(id)
        } else {
            File(appRoot, id).mkdirs()
        }
    }

    private suspend fun renameFolder(from: String, to: String) {
        val tree = currentTreeOrNull()
        if (tree != null) {
            tree.findFile(from)?.renameTo(to)
        } else {
            File(appRoot, from).renameTo(File(appRoot, to))
        }
    }

    private suspend fun currentTreeOrNull(): DocumentFile? {
        val uri = currentTreeUri() ?: return null
        return DocumentFile.fromTreeUri(context, uri)
    }

    private suspend fun groupFromFolder(id: String): WorkGroup {
        val media = mediaInFolder(id)
        val last = media.maxByOrNull { it.lastModified }?.lastModified
            ?: folderModified(id)
            ?: 0L
        return WorkGroup(
            id = id,
            displayName = displayNameOf(id),
            isDaily = isDailyId(id),
            lastModified = last,
            itemCount = media.size,
            coverUri = media.maxByOrNull { it.lastModified }?.uri,
        )
    }

    private suspend fun folderModified(id: String): Long? {
        val tree = currentTreeOrNull()
        return if (tree != null) {
            tree.findFile(id)?.lastModified()
        } else {
            File(appRoot, id).takeIf { it.exists() }?.lastModified()
        }
    }

    private suspend fun mediaInFolder(groupId: String): List<MediaItem> {
        val tree = currentTreeOrNull()
        return if (tree != null) {
            val dir = tree.findFile(groupId) ?: return emptyList()
            dir.listFiles()
                .filter { it.isFile && isMediaName(it.name) }
                .map { doc ->
                    val name = doc.name ?: "file"
                    MediaItem(
                        uri = doc.uri,
                        name = name,
                        isVideo = name.lowercase().endsWith(".mp4"),
                        lastModified = doc.lastModified(),
                        file = null,
                    )
                }
        } else {
            val dir = File(appRoot, groupId)
            dir.listFiles()
                ?.filter { it.isFile && isMediaName(it.name) }
                ?.map { file ->
                    MediaItem(
                        uri = Uri.fromFile(file),
                        name = file.name,
                        isVideo = file.name.lowercase().endsWith(".mp4"),
                        lastModified = file.lastModified(),
                        file = file,
                    )
                } ?: emptyList()
        }
    }

    private suspend fun writeIntoFolder(
        groupId: String,
        name: String,
        temp: File,
        isVideo: Boolean,
    ): MediaItem? {
        val tree = currentTreeOrNull()
        if (tree != null) {
            val dir = tree.findFile(groupId) ?: tree.createDirectory(groupId) ?: return null
            val mime = if (isVideo) "video/mp4" else "image/jpeg"
            val created = dir.createFile(mime, name.removeSuffix(".jpg").removeSuffix(".mp4")) ?: return null
            context.contentResolver.openOutputStream(created.uri)?.use { out ->
                temp.inputStream().use { it.copyTo(out) }
            } ?: return null
            return MediaItem(created.uri, created.name ?: name, isVideo, System.currentTimeMillis(), null)
        }
        val dest = File(File(appRoot, groupId).apply { mkdirs() }, name)
        temp.copyTo(dest, overwrite = true)
        return MediaItem(Uri.fromFile(dest), dest.name, isVideo, dest.lastModified(), dest)
    }

    private fun isMediaName(name: String?): Boolean {
        if (name == null) return false
        val lower = name.lowercase()
        return lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".mp4")
    }

    companion object {
        private val DAILY_REGEX = Regex("""日常_(\d{4}-\d{2}-\d{2})""")
    }
}
