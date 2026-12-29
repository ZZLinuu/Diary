package com.example.weatherforecast.util

import com.example.weatherforecast.model.ImageSource
import java.io.File

/**
 * Coil 的模型选择：本地图给 File，网络图给 URL 字符串。
 * 直接把私有目录的绝对路径当 URL 传会解析失败。
 */
object ImageModels {

    fun of(uri: String?, source: ImageSource?): Any? = when {
        uri.isNullOrBlank() -> null
        source == ImageSource.LOCAL -> File(uri)
        source == ImageSource.REMOTE &&
            (uri.startsWith("http://", ignoreCase = true) ||
                uri.startsWith("https://", ignoreCase = true)) -> uri

        // 来源未知/为空时绝不猜测：本地绝对路径若被当 URL 交给 Coil，只会静默裂图
        else -> null
    }
}
