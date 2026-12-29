package com.example.weatherforecast.model

/**
 * 图片的来源。决定"怎么加载""要不要删除本地文件""导出时是否需要先下载"。
 * 存库时只允许存枚举名（LOCAL / REMOTE），禁止存 ordinal。
 */
enum class ImageSource {
    /** 已复制到应用私有目录的本地文件 */
    LOCAL,

    /** 网络图片，数据库里存的是 URL */
    REMOTE
}
