package com.example.weatherforecast.ui.search

import com.example.weatherforecast.data.local.DiaryEntity

/**
 * 搜索页状态。searched 用于区分"还没搜过"和"搜了但没结果"，
 * 两者都为空列表，但一个不该显示空态。
 */
data class SearchUiState(
    val query: String = "",
    val results: List<DiaryEntity> = emptyList(),
    val searched: Boolean = false,
    val searching: Boolean = false,
    val error: String? = null
)
