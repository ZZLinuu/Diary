package com.example.weatherforecast.ui.edit

import com.example.weatherforecast.model.ImageSource
import com.example.weatherforecast.ui.components.CityPickerState
import com.example.weatherforecast.util.DateFormatter
import java.time.LocalDate

/**
 * 编辑页（新建 / 编辑共用）状态。
 * dirty 由 ViewModel 与"进入时快照"比较得出，用于返回拦截。
 */
data class EditUiState(
    val id: Long? = null,
    val content: String = "",
    val diaryDate: LocalDate = DateFormatter.today(),
    val imageUri: String? = null,
    val imageSource: ImageSource? = null,
    val dirty: Boolean = false,
    val loading: Boolean = false,
    val saving: Boolean = false,
    /** 本地图片正在复制/校验 */
    val importingImage: Boolean = false,
    /** 正在验证网络图片地址是否可用 */
    val verifyingImage: Boolean = false,
    val fetchingWeather: Boolean = false,
    val cityPicker: CityPickerState? = null,
    val imageError: String? = null
) {
    val isNew: Boolean get() = id == null
    val isImageBusy: Boolean get() = importingImage || verifyingImage
    /** 保存/取天气期间连返回也要锁住，避免页面退出后任务继续改状态。 */
    val isExitLocked: Boolean get() = saving || fetchingWeather

    /** 编辑模式加载完成前，不允许任何输入、选图或保存，避免用空状态覆盖原日记。 */
    val isInputLocked: Boolean get() = loading || isExitLocked
    val canSave: Boolean get() = !isInputLocked && !isImageBusy
}

/** 一次性事件：不放进 UiState，避免重组时重复触发 */
sealed interface EditEvent {
    /** 申请定位权限（由 UI 发起系统弹窗） */
    data object RequestLocationPermission : EditEvent

    /** 一次性提示，避免状态恢复/重组时重复弹 Snackbar */
    data class ShowMessage(val text: String) : EditEvent

    /** 全部结束：该关闭页面了 */
    data object Finished : EditEvent
}
