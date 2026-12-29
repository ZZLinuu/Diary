package com.example.weatherforecast.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.weatherforecast.data.repository.DiaryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 搜索：只有"提交"才查询，输入过程不查库（避免每个字符一次 LIKE 全表扫描）。
 * 查询结果是 Flow，库里有改动会自动刷新。
 */
class SearchViewModel(private val repository: DiaryRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState = _uiState.asStateFlow()

    private var searchJob: Job? = null

    /** 输入框一变，旧结果就不再属于当前查询词，立即撤下，避免把旧结果当新结果 */
    fun onQueryChange(value: String) {
        searchJob?.cancel()
        searchJob = null
        _uiState.update {
            it.copy(query = value, results = emptyList(), searched = false, searching = false, error = null)
        }
    }

    fun onSearch() {
        val keyword = _uiState.value.query.trim()
        searchJob?.cancel()
        searchJob = null
        // 空查询既不查询，也不保留上一次的结果
        if (keyword.isEmpty()) {
            _uiState.update {
                it.copy(results = emptyList(), searched = false, searching = false, error = null)
            }
            return
        }
        _uiState.update {
            it.copy(searched = true, searching = true, results = emptyList(), error = null)
        }
        searchJob = viewModelScope.launch {
            try {
                repository.search(keyword).collect { results ->
                    _uiState.update { it.copy(results = results, searching = false) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(searching = false, error = "搜索失败，请重试") }
            }
        }
    }

    fun retry() = onSearch()

    companion object {
        fun factory(repository: DiaryRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { SearchViewModel(repository) }
        }
    }
}
