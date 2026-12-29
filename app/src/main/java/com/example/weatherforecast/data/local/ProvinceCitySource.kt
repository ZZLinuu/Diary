package com.example.weatherforecast.data.local

import android.content.Context
import com.example.weatherforecast.R
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/** 一个省级行政区及其地级行政区列表 */
data class ProvinceCities(
    val province: String,
    val cities: List<String>
)

/**
 * 内置的"省 + 地级市"清单，用于没有定位权限时的降级选择。
 * 只读本地 raw 资源，不联网，首次读取后缓存。
 */
class ProvinceCitySource(private val context: Context) {

    private var cache: List<ProvinceCities>? = null

    fun all(): List<ProvinceCities> {
        cache?.let { return it }
        val loaded = load()
        cache = loaded
        return loaded
    }

    fun provinces(): List<String> = all().map { it.province }

    fun citiesOf(province: String): List<String> =
        all().firstOrNull { it.province == province }?.cities.orEmpty()

    private fun load(): List<ProvinceCities> = try {
        val json = context.resources.openRawResource(R.raw.cities)
            .bufferedReader()
            .use { it.readText() }
        Gson().fromJson<List<ProvinceCities>>(
            json,
            object : TypeToken<List<ProvinceCities>>() {}.type
        ) ?: emptyList()
    } catch (e: Exception) {
        emptyList()
    }
}
