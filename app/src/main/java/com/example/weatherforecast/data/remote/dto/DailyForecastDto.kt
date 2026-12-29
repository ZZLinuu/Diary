package com.example.weatherforecast.data.remote.dto

import com.google.gson.annotations.SerializedName

/**
 * 新版每日天气预报报文（/weather/v1/daily/{lat}/{lon}）。
 *
 * 与已下线的 v7 版本差异：
 * - 入参是经纬度而不是城市 id；
 * - 不再有 "code" 字段，失败直接返回 HTTP 4xx（Retrofit 抛异常）；
 * - 结构从扁平字段变成嵌套对象，温度是 {value, unit}。
 */
data class DailyForecastResponse(
    @SerializedName("days") val days: List<DailyForecastDto>? = null
)

data class DailyForecastDto(
    @SerializedName("temperatureMax") val temperatureMax: ValueUnitDto? = null,
    @SerializedName("temperatureMin") val temperatureMin: ValueUnitDto? = null,
    /** 白天时段，日记只需要白天的天气文字与图标 */
    @SerializedName("daytime") val daytime: DayPartDto? = null
)

data class DayPartDto(
    @SerializedName("condition") val condition: ConditionDto? = null
)

data class ConditionDto(
    @SerializedName("text") val text: String? = null,
    /** 图标码，取值与旧版一致（如 100 晴、102 少云），本地矢量图直接复用 */
    @SerializedName("code") val code: String? = null
)

data class ValueUnitDto(
    @SerializedName("value") val value: Double? = null,
    @SerializedName("unit") val unit: String? = null
)
