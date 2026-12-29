package com.example.weatherforecast.model

import androidx.room.Embedded

/**
 * 一次天气查询的结果快照：写日记那一刻的现场记录，之后不再变化。
 * 整体可空——null 表示"没有取到天气"。
 * 字段本身允许为空，是为了兼容旧库中可能存在的半空行，读取后统一用 usable 判断。
 */
data class WeatherSnapshot(
    /** 城市名，如"北京" */
    val cityName: String? = null,
    /** 天气文字，如"晴" */
    val weatherText: String? = null,
    /** 温度文本，如"3℃" */
    val temperature: String? = null,
    /** 和风图标码，用于映射本地矢量图标（离线也能显示） */
    val weatherIcon: String? = null
) {
    val usable: Boolean
        get() = !cityName.isNullOrBlank() &&
            (!weatherText.isNullOrBlank() || !temperature.isNullOrBlank())
}
