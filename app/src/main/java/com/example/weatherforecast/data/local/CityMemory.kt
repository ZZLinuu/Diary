package com.example.weatherforecast.data.local

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 城市记忆：一次定位成功或一次手动选城后保存，直到用户主动更换 */
data class RememberedCity(
    /** 展示用城市名，已去掉"市"后缀 */
    val name: String,
    val latitude: Double? = null,
    val longitude: Double? = null
)

/**
 * 用 SharedPreferences 记住"上次取天气的城市"，避免每次新建日记都重新选城市。
 *
 * 为什么不进数据库：它不属于任何一篇日记，而是"本机偏好"；
 * 也不引 DataStore：只有一个三元组，SharedPreferences 足够且零依赖。
 */
class CityMemory(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val _city = MutableStateFlow(read())

    /** 抽屉里的"当前城市"直接订阅它；任何一次保存都会自动推新值 */
    val city: StateFlow<RememberedCity?> = _city.asStateFlow()

    fun current(): RememberedCity? = _city.value

    fun save(name: String, latitude: Double?, longitude: Double?) {
        val clean = name.trim().removeSuffix("市")
        if (clean.isBlank()) return
        prefs.edit()
            .putString(KEY_NAME, clean)
            .putString(KEY_LAT, latitude?.toString())
            .putString(KEY_LON, longitude?.toString())
            .apply()
        _city.value = RememberedCity(clean, latitude, longitude)
    }

    private fun read(): RememberedCity? {
        val name = prefs.getString(KEY_NAME, null) ?: return null
        return RememberedCity(
            name = name,
            latitude = prefs.getString(KEY_LAT, null)?.toDoubleOrNull(),
            longitude = prefs.getString(KEY_LON, null)?.toDoubleOrNull()
        )
    }

    private companion object {
        const val PREFS = "city_memory"
        const val KEY_NAME = "name"
        const val KEY_LAT = "lat"
        const val KEY_LON = "lon"
    }
}
