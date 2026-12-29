package com.example.weatherforecast.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.weatherforecast.data.local.DiaryEntity
import com.example.weatherforecast.data.local.ProvinceCitySource
import com.example.weatherforecast.data.repository.DiaryRepository
import com.example.weatherforecast.data.repository.WeatherRepository
import com.example.weatherforecast.ui.components.CityPickerState
import com.example.weatherforecast.util.DateFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 详情页：数据靠 Flow 自动刷新（编辑保存后无需手动重载）；
 * 删除、补天气、导出这三个动作会改动数据或占用时间，统一用 busy 状态约束。
 */
class DetailViewModel(
    private val diaryId: Long,
    private val diaryRepository: DiaryRepository,
    private val weatherRepository: WeatherRepository,
    private val provinceCitySource: ProvinceCitySource,
    private val exporter: DiaryImageExporter
) : ViewModel() {

    private val _uiState = MutableStateFlow(DetailUiState())
    val uiState = _uiState.asStateFlow()

    private val _events = Channel<DetailEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private var observeJob: Job? = null

    init {
        observeDiary()
    }

    private fun observeDiary() {
        observeJob?.cancel()
        _uiState.update { it.copy(loading = true, error = null) }
        observeJob = viewModelScope.launch {
            try {
                diaryRepository.observeById(diaryId).collect { entity ->
                    _uiState.update { it.copy(diary = entity, loading = false, error = null) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(loading = false, error = "日记加载失败") }
            }
        }
    }

    fun retryLoad() = observeDiary()

    fun delete() {
        val diary = _uiState.value.diary ?: return
        if (_uiState.value.busy) return
        _uiState.update { it.copy(busy = true, busyText = "正在删除…") }
        viewModelScope.launch {
            try {
                diaryRepository.delete(diary)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(busy = false, busyText = null) }
                _events.send(DetailEvent.ShowMessage("删除失败，请重试"))
                return@launch
            }
            _uiState.update { it.copy(busy = false, busyText = null) }
            _events.send(DetailEvent.Deleted)
        }
    }

    /**
     * 补录天气：只有"当天 + 天气缺失"才允许（三日接口取不到昨天）。
     * 补录不再申请权限，优先用日记里已有的坐标、其次城市名，再次设备定位；
     * 自动方式全都拿不到（例如保存时选了"不记录天气"、或定位失败）时，
     * 退化为手动选城市，避免"点了重试必然失败"的死路。
     */
    fun retryWeather() {
        val diary = _uiState.value.diary ?: return
        if (_uiState.value.busy) return
        if (diary.usableWeather != null) return
        if (!DateFormatter.isToday(diary.diaryDate)) {
            _events.trySend(DetailEvent.ShowMessage("仅当天可以补录天气"))
            return
        }
        _uiState.update { it.copy(busy = true, busyText = "正在获取天气…") }
        viewModelScope.launch {
            val fetch = weatherRepository.retry(
                cityName = diary.usableWeather?.cityName,
                latitude = diary.latitude,
                longitude = diary.longitude
            )
            if (fetch != null) {
                applyFetch(diary, fetch)
            } else {
                _uiState.update {
                    it.copy(
                        busy = false,
                        busyText = null,
                        cityPicker = CityPickerState(provinces = provinceCitySource.provinces())
                    )
                }
            }
        }
    }

    fun onProvinceSelected(province: String) {
        _uiState.update { current ->
            val picker = current.cityPicker ?: return@update current
            current.copy(
                cityPicker = picker.selectProvince(province) {
                    provinceCitySource.citiesOf(it)
                }
            )
        }
    }

    fun onCityPickerBack() {
        _uiState.update { current ->
            val picker = current.cityPicker ?: return@update current
            current.copy(cityPicker = picker.backToProvinces())
        }
    }

    fun onCityPickerDismissed() = _uiState.update { it.copy(cityPicker = null) }

    /** 手动选城市补录：走城市名查询，成功后就地刷新（Flow 会推送新数据） */
    fun onCitySelected(city: String) {
        val diary = _uiState.value.diary ?: return
        if (_uiState.value.busy) return
        _uiState.update { it.copy(cityPicker = null, busy = true, busyText = "正在获取天气…") }
        viewModelScope.launch {
            applyFetch(diary, weatherRepository.byCityName(city))
        }
    }

    private suspend fun applyFetch(diary: DiaryEntity, fetch: WeatherRepository.WeatherFetch?) {
        if (fetch == null) {
            _uiState.update { it.copy(busy = false, busyText = null) }
            _events.send(DetailEvent.ShowMessage("天气获取失败"))
            return
        }
        val message = try {
            diaryRepository.updateWeather(
                id = diary.id,
                snapshot = fetch.snapshot,
                latitude = fetch.latitude ?: diary.latitude,
                longitude = fetch.longitude ?: diary.longitude
            )
            "天气已更新"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            "天气保存失败，请重试"
        }
        _uiState.update { it.copy(busy = false, busyText = null) }
        _events.send(DetailEvent.ShowMessage(message))
    }

    fun exportImage() {
        val diary = _uiState.value.diary ?: return
        if (_uiState.value.busy) return
        if (diary.content.length > MAX_EXPORT_CONTENT_LENGTH) {
            _events.trySend(DetailEvent.ShowMessage("正文超过 2000 字，不支持导出"))
            return
        }
        _uiState.update { it.copy(busy = true, busyText = "正在导出…") }
        viewModelScope.launch {
            val result = exporter.export(diary)
            _uiState.update { it.copy(busy = false, busyText = null) }
            val message = if (result.isSuccess) {
                "已保存到相册"
            } else {
                result.exceptionOrNull()?.message ?: "导出失败，请重试"
            }
            _events.send(DetailEvent.ShowMessage(message))
        }
    }

    companion object {
        fun factory(
            diaryId: Long,
            diaryRepository: DiaryRepository,
            weatherRepository: WeatherRepository,
            provinceCitySource: ProvinceCitySource,
            exporter: DiaryImageExporter
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                DetailViewModel(
                    diaryId = diaryId,
                    diaryRepository = diaryRepository,
                    weatherRepository = weatherRepository,
                    provinceCitySource = provinceCitySource,
                    exporter = exporter
                )
            }
        }
    }
}
