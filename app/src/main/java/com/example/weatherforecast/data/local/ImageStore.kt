package com.example.weatherforecast.data.local

import android.content.Context
import android.net.Uri
import com.example.weatherforecast.util.ImageReader
import java.io.File
import java.util.UUID

/**
 * 用户图片的落盘与清理。
 * 只存路径，不把二进制塞进数据库；文件名用 UUID 防止同名覆盖。
 */
class ImageStore(private val context: Context) {

    private val imageDir: File
        get() = File(context.filesDir, DIR_NAME).apply { if (!exists()) mkdirs() }

    /** 把选中的图片复制到私有目录；超过大小/像素上限或无法解码时返回 null。 */
    fun importFromUri(uri: Uri): String? {
        val target = File(imageDir, "${UUID.randomUUID()}.jpg")
        return try {
            val input = context.contentResolver.openInputStream(uri) ?: return null
            input.use { source ->
                target.outputStream().use { dest ->
                    if (!ImageReader.copyLimited(source, dest)) {
                        target.delete()
                        return null
                    }
                }
            }
            if (!ImageReader.isDecodableWithinLimits(target)) {
                target.delete()
                return null
            }
            target.absolutePath
        } catch (e: Exception) {
            target.delete()
            null
        }
    }

    fun exists(path: String?): Boolean = !path.isNullOrBlank() && File(path).exists()

    fun delete(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching { File(path).delete() }
    }

    /** 应用启动时兜底清理数据库不再引用、且放置超过 minAgeMillis 的私有图片。 */
    fun deleteUnreferenced(
        referencedPaths: Set<String>,
        minAgeMillis: Long,
        now: Long = System.currentTimeMillis()
    ): Int {
        val keep = referencedPaths.mapNotNull(::canonicalPath).toSet()
        val files = imageDir.listFiles() ?: return 0
        var deleted = 0
        files.forEach { file ->
            if (!file.isFile) return@forEach
            val path = canonicalPath(file.absolutePath) ?: return@forEach
            if (path in keep) return@forEach
            if (now - file.lastModified() < minAgeMillis) return@forEach
            if (runCatching { file.delete() }.getOrDefault(false)) deleted++
        }
        return deleted
    }

    private fun canonicalPath(path: String): String? =
        runCatching { File(path).canonicalPath }.getOrNull()

    private companion object {
        const val DIR_NAME = "diary_images"
    }
}
