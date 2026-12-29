package com.example.weatherforecast.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.weatherforecast.model.ImageSource
import com.example.weatherforecast.model.WeatherSnapshot
import java.time.LocalDate

/**
 * 日记表。天气以 @Embedded 平铺成列，读取时仍是一个对象。
 */
@Entity(
    tableName = "diary",
    indices = [Index(value = ["diaryDate"])]
)
data class DiaryEntity(
    /** 主键即身份，编辑时永不改变 */
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,

    /** 保存时校验：trim 后非空（纯空白视为空）；存储保留用户原始输入 */
    val content: String,

    /** 日记所属日期：当地时区当天 0 点；仅新建时可指定，保存后不可改 */
    val diaryDate: LocalDate,

    /** 实际创建时刻，用于同一天内的先后排序 */
    val createdAt: Long,

    /** 本地：私有目录文件路径；网络：URL */
    val imageUri: String? = null,

    val imageSource: ImageSource? = null,

    @Embedded
    val weather: WeatherSnapshot? = null,

    /** 取天气时的坐标（加分项展示） */
    val latitude: Double? = null,
    val longitude: Double? = null
) {
    /** 历史脏数据可能只有部分天气列为空；界面与导出一律按"无天气"降级。 */
    val usableWeather: WeatherSnapshot? get() = weather?.takeIf { it.usable }
}
