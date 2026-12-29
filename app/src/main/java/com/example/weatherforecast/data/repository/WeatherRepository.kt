package com.example.weatherforecast.data.repository

import com.example.weatherforecast.data.local.CityMemory
import com.example.weatherforecast.data.location.LocationProvider
import com.example.weatherforecast.data.remote.QWeatherService
import com.example.weatherforecast.data.remote.dto.CityDto
import com.example.weatherforecast.model.WeatherSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 天气的唯一出口：把"定位 / 城市名 → 城市 id → 三日天气"这条链收在一处，
 * 并对整条链做 5 秒超时——天气是附加功能，不允许拖住保存。
 */
class WeatherRepository(
    private val weatherService: QWeatherService,
    private val locationProvider: LocationProvider,
    private val cityMemory: CityMemory,
    private val apiKey: String
) {

    /** 查询结果：快照 + 取快照时的坐标（坐标可空，城市名查询时没有坐标） */
    data class WeatherFetch(
        val snapshot: WeatherSnapshot,
        val latitude: Double?,
        val longitude: Double?
    )

    fun hasPermission(): Boolean = locationProvider.hasPermission()

    fun shouldAskPermission(): Boolean = locationProvider.shouldAskPermission()

    fun markPermissionAsked() = locationProvider.markPermissionAsked()

    /** 有定位权限时走这条：粗定位 → 反查城市 → 取天气 */
    suspend fun byDeviceLocation(): WeatherFetch? = runFetchChain {
        val location = locationProvider.currentLocation() ?: return@runFetchChain null
        fetchByCoordinates(location.latitude, location.longitude)
    }

    /** 降级/用户选择城市时走这条 */
    suspend fun byCityName(cityName: String): WeatherFetch? =
        runFetchChain { fetchByCityName(cityName) }

    /**
     * 补录用：优先用日记里已有的坐标，其次城市名，最后才试设备定位。
     * 补录不再申请权限，没权限就走城市名。
     */
    suspend fun retry(cityName: String?, latitude: Double?, longitude: Double?): WeatherFetch? =
        runFetchChain {
            when {
                latitude != null && longitude != null ->
                    fetchByCoordinates(latitude, longitude)

                !cityName.isNullOrBlank() -> fetchByCityName(cityName)

                else -> {
                    val location = locationProvider.currentLocation() ?: return@runFetchChain null
                    fetchByCoordinates(location.latitude, location.longitude)
                }
            }
        }

    private suspend fun fetchByCoordinates(latitude: Double, longitude: Double): WeatherFetch? {
        val key = apiKeyOrNull() ?: return null
        // 和风的坐标查询要求"经度,纬度"
        val city = lookupCity("$longitude,$latitude", key) ?: return null
        val name = (city.name ?: "").removeSuffix("市").trim()
        if (name.isEmpty()) return null
        val lat = city.lat?.toDoubleOrNull()?.takeIf { it.isFinite() } ?: latitude
        val lon = city.lon?.toDoubleOrNull()?.takeIf { it.isFinite() } ?: longitude
        // 定位成功 = 记住这次的城市，下次新建日记不再打扰用户
        cityMemory.save(name, lat, lon)
        return snapshotFetch(name, lat, lon, key)
    }

    private suspend fun fetchByCityName(cityName: String): WeatherFetch? {
        val key = apiKeyOrNull() ?: return null
        var city = lookupCity(cityName, key)
        if (city == null) {
            // 内置清单带"市/省/自治区"后缀，接口更喜欢裸名，去后缀再试一次
            val stripped = stripSuffix(cityName)
            if (stripped != cityName && stripped.isNotBlank()) {
                city = lookupCity(stripped, key)
            }
        }
        val resolved = city ?: return null
        val name = (resolved.name ?: "").removeSuffix("市").trim()
        if (name.isEmpty()) return null
        val lat = resolved.lat?.toDoubleOrNull()?.takeIf { it.isFinite() } ?: return null
        val lon = resolved.lon?.toDoubleOrNull()?.takeIf { it.isFinite() } ?: return null
        cityMemory.save(name, lat, lon)
        return snapshotFetch(name, lat, lon, key)
    }

    /**
     * 城市记忆兜底：日记创建时定位与选城都没走通，就用上次记住的城市，
     * 从而不再弹"选择省份"。记住的城市若被清掉（返回 null）则交给上层决定。
     */
    suspend fun byRememberedCity(): WeatherFetch? = runFetchChain {
        val saved = cityMemory.current() ?: return@runFetchChain null
        val name = saved.name.trim()
        if (name.isEmpty()) return@runFetchChain null
        val key = apiKeyOrNull() ?: return@runFetchChain null
        val lat = saved.latitude
        val lon = saved.longitude
        if (lat != null && lon != null) {
            snapshotFetch(name, lat, lon, key)
        } else {
            fetchByCityName(name)
        }
    }

    /** 只取天气快照：城市名与坐标已知时不再做城市查询，省一次请求 */
    private suspend fun snapshotFetch(
        cityName: String,
        latitude: Double,
        longitude: Double,
        key: String
    ): WeatherFetch? {
        val response = weatherService.dailyForecast(
            lat = formatCoord(latitude),
            lon = formatCoord(longitude),
            key = key
        )
        val today = response.days?.firstOrNull() ?: return null
        val condition = today.daytime?.condition
        val city = cityName.trim()
        val text = condition?.text?.trim().orEmpty()
        val icon = condition?.code?.trim().orEmpty()
        val temperature = temperatureText(
            today.temperatureMin?.value,
            today.temperatureMax?.value
        )
        // 不把"有城市名但其余全空"的半成品写入快照；四项完整才算取到天气
        if (city.isEmpty() || text.isEmpty() || icon.isEmpty() || temperature.isEmpty()) return null
        return WeatherFetch(
            snapshot = WeatherSnapshot(
                cityName = city,
                weatherText = text,
                temperature = temperature,
                weatherIcon = icon
            ),
            latitude = latitude,
            longitude = longitude
        )
    }

    private suspend fun lookupCity(location: String, key: String): CityDto? {
        val response = weatherService.lookupCity(location, key)
        if (response.code != "200") return null
        return response.location?.firstOrNull()
    }

    private fun apiKeyOrNull(): String? = apiKey.takeIf { it.isNotBlank() }

    /** 整条取天气链共用 5 秒超时和异常降级策略。 */
    private suspend fun <T> runFetchChain(block: suspend () -> T?): T? =
        withTimeoutOrNull(CHAIN_TIMEOUT_MS) { attempt(block) }

    /** 只把普通网络/解析失败降级为 null；协程取消必须原样抛出，不能被 runCatching 吞掉。 */
    private suspend fun <T> attempt(block: suspend () -> T?): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    /** 接口要求最多两位小数，且必须用点号做小数点（不受系统区域设置影响） */
    private fun formatCoord(value: Double): String = String.format(Locale.US, "%.2f", value)

    private fun temperatureText(min: Double?, max: Double?): String = when {
        min != null && max != null -> "${min.roundToInt()}~${max.roundToInt()}℃"
        max != null -> "${max.roundToInt()}℃"
        min != null -> "${min.roundToInt()}℃"
        else -> ""
    }

    private fun stripSuffix(name: String): String {
        val suffixes = listOf(
            "维吾尔自治区", "壮族自治区", "回族自治区", "特别行政区", "自治区",
            "自治州", "地区", "林区", "省", "市", "盟"
        )
        suffixes.forEach { suffix ->
            if (name.endsWith(suffix) && name.length > suffix.length) {
                return name.removeSuffix(suffix)
            }
        }
        return name
    }

    private companion object {
        const val CHAIN_TIMEOUT_MS = 5_000L
    }
}
