package com.example.weatherforecast.data.local

import android.util.Log
import androidx.room.TypeConverter
import com.example.weatherforecast.model.ImageSource
import java.time.LocalDate

/**
 * 枚举与数据库之间的转换：**存枚举名而不是序号**，
 * 否则枚举顺序一变，历史数据就会错位。
 */
class Converters {

    @TypeConverter
    fun fromImageSource(source: ImageSource?): String? = source?.name

    @TypeConverter
    fun toImageSource(value: String?): ImageSource? {
        if (value == null) return null
        val source = ImageSource.entries.firstOrNull { it.name == value }
        if (source == null) Log.w(TAG, "Unknown ImageSource in database: $value")
        return source
    }

    /** 日期只存 epochDay，跟随时区变化仍是同一个日历日。 */
    @TypeConverter
    fun fromLocalDate(value: LocalDate?): Long? = value?.toEpochDay()

    @TypeConverter
    fun toLocalDate(value: Long?): LocalDate? = value?.let(LocalDate::ofEpochDay)

    private companion object {
        const val TAG = "Converters"
    }
}
