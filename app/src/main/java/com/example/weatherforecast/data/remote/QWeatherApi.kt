package com.example.weatherforecast.data.remote

import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

/**
 * Retrofit 装配点。
 *
 * 新版和风控制台给每个项目分配专属 API Host（形如 abc123.re.qweatherapi.com），
 * 旧的 devapi.qweather.com 会被判为 "Invalid Host" 直接 403。
 * 因此域名必须可配置，由 QWEATHER_HOST 注入，而不是写死。
 */
object QWeatherApi {

    /** 未配置时的兜底：仅老版「免费开发版」账号可用 */
    private const val LEGACY_HOST = "devapi.qweather.com"

    /** 城市查询与天气查询共用同一个 Retrofit，避免重复构造客户端。 */
    fun create(host: String): QWeatherService =
        retrofit(host).create(QWeatherService::class.java)

    /** 容忍用户把整条 URL 粘进来：去掉协议头与结尾斜杠 */
    private fun baseUrl(rawHost: String): String {
        val host = rawHost.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .trimEnd('/')
        return "https://${host.ifBlank { LEGACY_HOST }}/"
    }

    private fun retrofit(host: String): Retrofit =
        Retrofit.Builder()
            .baseUrl(baseUrl(host))
            .addConverterFactory(GsonConverterFactory.create())
            .build()
}
