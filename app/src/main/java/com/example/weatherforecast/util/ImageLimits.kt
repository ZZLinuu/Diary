package com.example.weatherforecast.util

/** 图片进入私有目录、网络校验与导出时共用同一组安全边界。 */
object ImageLimits {
    const val MAX_BYTES = 20 * 1024 * 1024
    const val MAX_PIXELS = 50_000_000L
}
