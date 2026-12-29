package com.example.weatherforecast.util

import androidx.annotation.DrawableRes
import com.example.weatherforecast.R

/**
 * 和风图标码 → 本地矢量图标。
 * 存的是图标码而不是图标本身，所以断网也能画出图标。
 */
object WeatherIcons {

    @DrawableRes
    fun iconRes(code: String?): Int {
        val value = code?.toIntOrNull() ?: return R.drawable.ic_weather_cloudy
        return when {
            value == 100 || value == 150 -> R.drawable.ic_weather_sunny
            value in 101..103 || value in 151..153 -> R.drawable.ic_weather_cloudy
            value == 104 -> R.drawable.ic_weather_cloudy
            value == 302 || value == 303 || value == 304 -> R.drawable.ic_weather_thunder
            value in 300..399 -> R.drawable.ic_weather_rain
            value in 400..499 -> R.drawable.ic_weather_snow
            value in 500..515 -> R.drawable.ic_weather_fog
            value == 900 || value == 901 -> R.drawable.ic_weather_sunny
            else -> R.drawable.ic_weather_cloudy
        }
    }
}
