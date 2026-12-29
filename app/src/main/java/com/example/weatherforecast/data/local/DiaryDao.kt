package com.example.weatherforecast.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** 抽屉目录用：某年某月有多少篇日记 */
data class YearMonthCount(
    val year: Int,
    val month: Int,
    val count: Int
)

@Dao
interface DiaryDao {

    @Insert
    suspend fun insert(diary: DiaryEntity): Long

    @Update
    suspend fun update(diary: DiaryEntity)

    @Query("DELETE FROM diary WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT * FROM diary WHERE id = :id")
    fun observeById(id: Long): Flow<DiaryEntity?>

    @Query("SELECT * FROM diary WHERE id = :id")
    suspend fun getById(id: Long): DiaryEntity?

    /** 启动清理孤儿图片时使用：只返回数据库仍在引用的本地图片路径 */
    @Query("SELECT imageUri FROM diary WHERE imageSource = 'LOCAL' AND imageUri IS NOT NULL")
    suspend fun localImageUris(): List<String>

    /** 主排序按日期，次排序按创建时刻，保证顺序绝对确定 */
    @Query("SELECT * FROM diary ORDER BY diaryDate DESC, createdAt DESC")
    fun observeAll(): Flow<List<DiaryEntity>>

    /** pattern 已在 Repository 中完成 % _ \ 的转义，形如 "%关键词%"；只搜正文 */
    @Query(
        "SELECT * FROM diary " +
            "WHERE content LIKE :pattern ESCAPE '\\' " +
            "ORDER BY diaryDate DESC, createdAt DESC"
    )
    fun search(pattern: String): Flow<List<DiaryEntity>>

    /** 只取"有日记的年月"，空年月不会出现在目录里 */
    @Query(
        "SELECT CAST(strftime('%Y', diaryDate * 86400, 'unixepoch') AS INTEGER) AS year, " +
            "CAST(strftime('%m', diaryDate * 86400, 'unixepoch') AS INTEGER) AS month, " +
            "COUNT(*) AS count " +
            "FROM diary GROUP BY year, month ORDER BY year DESC, month DESC"
    )
    fun observeYearMonths(): Flow<List<YearMonthCount>>

    /** 天气补写：只更新天气相关列，避免覆盖用户编辑的内容 */
    @Query(
        "UPDATE diary SET cityName = :cityName, weatherText = :weatherText, " +
            "temperature = :temperature, weatherIcon = :weatherIcon, " +
            "latitude = :latitude, longitude = :longitude WHERE id = :id"
    )
    suspend fun updateWeather(
        id: Long,
        cityName: String?,
        weatherText: String?,
        temperature: String?,
        weatherIcon: String?,
        latitude: Double?,
        longitude: Double?
    )
}
