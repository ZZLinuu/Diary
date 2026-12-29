package com.example.weatherforecast.data.remote

import com.example.weatherforecast.data.remote.dto.CityLookupResponse
import com.example.weatherforecast.data.remote.dto.DailyForecastResponse
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * 和风的城市查询与天气查询。
 *
 * 两者共用同一项目专属 Host 和同一个 Retrofit 实例：
 * 城市搜索路径为 /geo/v2/city/lookup；
 * 旧 /v7/weather/3d 已下线（403 Deprecated），
 * 新版天气路径为 /weather/v1/daily/{纬度}/{经度}，只接受坐标。
 */
interface QWeatherService {

    /**
     * @param location 支持"地名"（如 北京）或"经度,纬度"（如 116.41,39.92）
     */
    @GET("geo/v2/city/lookup")
    suspend fun lookupCity(
        @Query("location") location: String,
        @Query("key") key: String,
        @Query("number") number: Int = 1
    ): CityLookupResponse

    /**
     * @param lat 纬度，最多两位小数
     * @param lon 经度，最多两位小数
     */
    @GET("weather/v1/daily/{lat}/{lon}")
    suspend fun dailyForecast(
        @Path("lat") lat: String,
        @Path("lon") lon: String,
        @Query("key") key: String,
        @Query("days") days: Int = 3
    ): DailyForecastResponse
}
