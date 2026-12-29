package com.example.weatherforecast.data.repository

import android.net.Uri
import com.example.weatherforecast.data.local.DiaryDao
import com.example.weatherforecast.data.local.DiaryEntity
import com.example.weatherforecast.data.local.ImageStore
import com.example.weatherforecast.data.local.YearMonthCount
import com.example.weatherforecast.model.ImageSource
import com.example.weatherforecast.model.WeatherSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * 日记的数据门面。ViewModel 只认这里，不认 DAO。
 * 删除时负责"数据库记录 + 本地文件"的一致处理。
 */
class DiaryRepository(
    private val dao: DiaryDao,
    private val imageStore: ImageStore
) {

    fun observeAll(): Flow<List<DiaryEntity>> = dao.observeAll()

    fun observeById(id: Long): Flow<DiaryEntity?> = dao.observeById(id)

    suspend fun getById(id: Long): DiaryEntity? = dao.getById(id)

    fun observeYearMonths(): Flow<List<YearMonthCount>> = dao.observeYearMonths()

    /** 在 SQL 里做模糊匹配；通配符已转义，用户输入 % 或 _ 不会被当成通配符 */
    fun search(keyword: String): Flow<List<DiaryEntity>> =
        dao.search("%${escapeLike(keyword)}%")

    suspend fun create(diary: DiaryEntity): Long = dao.insert(diary)

    suspend fun update(diary: DiaryEntity) = dao.update(diary)

    /**
     * 先删数据库记录，再删图片文件。
     * 顺序不可颠倒：宁可留下孤儿文件，也不要留下"记录还在、图已裂"的错误数据。
     */
    suspend fun delete(diary: DiaryEntity) {
        dao.deleteById(diary.id)
        if (diary.imageSource == ImageSource.LOCAL) {
            imageStore.delete(diary.imageUri)
        }
    }

    /** 换图/取消编辑时清理不再需要的本地文件 */
    suspend fun deleteLocalImage(path: String?) = withContext(Dispatchers.IO) {
        imageStore.delete(path)
    }

    /**
     * 把照片选择器返回的临时 URI 复制进私有目录。
     * 必须复制：content:// 的读权限只在本次进程内有效，重启后可能失效。
     */
    suspend fun importImage(uri: Uri): String? =
        withContext(Dispatchers.IO) { imageStore.importFromUri(uri) }

    fun localImageExists(path: String?): Boolean = imageStore.exists(path)

    /**
     * 启动兜底：删除私有目录中数据库不再引用的旧图片。
     * 保留一段最小存活时间，避免误删刚选入但还没保存的草稿图。
     */
    suspend fun cleanupOrphanImages() = withContext(Dispatchers.IO) {
        val referenced = dao.localImageUris().toSet()
        imageStore.deleteUnreferenced(referenced, ORPHAN_MIN_AGE_MS)
    }

    suspend fun updateWeather(id: Long, snapshot: WeatherSnapshot, latitude: Double?, longitude: Double?) {
        dao.updateWeather(
            id = id,
            cityName = snapshot.cityName,
            weatherText = snapshot.weatherText,
            temperature = snapshot.temperature,
            weatherIcon = snapshot.weatherIcon,
            latitude = latitude,
            longitude = longitude
        )
    }

    private fun escapeLike(input: String): String =
        input.replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")

    private companion object {
        const val ORPHAN_MIN_AGE_MS = 24 * 60 * 60 * 1000L
    }
}
