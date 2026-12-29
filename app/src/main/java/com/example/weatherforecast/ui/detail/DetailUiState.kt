package com.example.weatherforecast.ui.detail

import com.example.weatherforecast.data.local.DiaryEntity
import com.example.weatherforecast.ui.components.CityPickerState

/**
 * 详情页状态。busy 覆盖"补录天气"和"导出图片"两种阻塞型操作，
 * busyText 让用户知道在等什么。
 */
data class DetailUiState(
    val diary: DiaryEntity? = null,
    val loading: Boolean = true,
    val error: String? = null,
    val busy: Boolean = false,
    val busyText: String? = null,
    /** 补录天气时若日记里没有任何可用位置信息，退化为手动选城市 */
    val cityPicker: CityPickerState? = null
)

/** 一次性事件 */
sealed interface DetailEvent {
    /** 删除成功：必须回到列表，不能停留在已删除数据的详情页 */
    data object Deleted : DetailEvent

    /** 一次性提示，避免状态恢复/重组时重复弹 Snackbar */
    data class ShowMessage(val text: String) : DetailEvent
}

/** 正文超过这个字数就不支持导出 */
const val MAX_EXPORT_CONTENT_LENGTH = 2000
