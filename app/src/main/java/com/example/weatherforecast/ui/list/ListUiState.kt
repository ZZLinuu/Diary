package com.example.weatherforecast.ui.list

import com.example.weatherforecast.data.local.DiaryEntity
import com.example.weatherforecast.data.local.YearMonthCount
import com.example.weatherforecast.ui.components.CityPickerState

/**
 * 列表页状态。loaded 用于区分"还没读到"/"确实为空"，
 * 否则首帧会闪一下空态。
 */
data class ListUiState(
    val diaries: List<DiaryEntity> = emptyList(),
    val yearMonths: List<YearMonthCount> = emptyList(),
    /** 抽屉左下角"当前城市"，来自城市记忆 */
    val cityName: String? = null,
    /** 抽屉里主动更换城市时的省市选择状态 */
    val cityPicker: CityPickerState? = null,
    val loaded: Boolean = false
)
