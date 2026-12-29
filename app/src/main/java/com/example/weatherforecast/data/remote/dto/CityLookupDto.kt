package com.example.weatherforecast.data.remote.dto

import com.google.gson.annotations.SerializedName

/**
 * 城市查询报文（geoapi）。
 * 字段全部加 @SerializedName，混淆后仍能正确解析。
 */
data class CityLookupResponse(
    @SerializedName("code") val code: String? = null,
    @SerializedName("location") val location: List<CityDto>? = null
)

data class CityDto(
    @SerializedName("id") val id: String? = null,
    @SerializedName("name") val name: String? = null,
    /** 一级行政区，如"北京市" */
    @SerializedName("adm1") val adm1: String? = null,
    /** 二级行政区，如"北京市"/"海淀区" */
    @SerializedName("adm2") val adm2: String? = null,
    /** 纬度（字符串），新版天气接口要求用经纬度查询 */
    @SerializedName("lat") val lat: String? = null,
    /** 经度（字符串） */
    @SerializedName("lon") val lon: String? = null
)
