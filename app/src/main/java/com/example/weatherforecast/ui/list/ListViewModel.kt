package com.example.weatherforecast.ui.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.weatherforecast.data.local.CityMemory
import com.example.weatherforecast.data.local.ProvinceCitySource
import com.example.weatherforecast.data.repository.DiaryRepository
import com.example.weatherforecast.ui.components.CityPickerState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/**
 * 列表页只做两件事：把列表、目录和"当前城市"三条数据流合起来，
 * 数据变化由数据库/城市记忆自动推送，页面不写刷新逻辑。
 */
class ListViewModel(
    repository: DiaryRepository,
    private val cityMemory: CityMemory,
    private val provinceCitySource: ProvinceCitySource
) : ViewModel() {

    private val _cityPicker = MutableStateFlow<CityPickerState?>(null)

    val uiState: StateFlow<ListUiState> =
        combine(
            repository.observeAll(),
            repository.observeYearMonths(),
            cityMemory.city,
            _cityPicker
        ) { diaries, yearMonths, city, cityPicker ->
            ListUiState(
                diaries = diaries,
                yearMonths = yearMonths,
                cityName = city?.name,
                cityPicker = cityPicker,
                loaded = true
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ListUiState()
        )

    fun onCityPickerOpened() {
        _cityPicker.value = CityPickerState(provinces = provinceCitySource.provinces())
    }

    /**
     * 用户主动更换城市：只记城市名，坐标留空（下次取天气由城市名反查）。
     * 这里不改数据库里的历史日记——天气是写那天的快照。
     */
    fun onCitySelected(cityName: String) {
        cityMemory.save(cityName, null, null)
        _cityPicker.value = null
    }

    fun onProvinceSelected(province: String) {
        _cityPicker.update { current ->
            current?.selectProvince(province) { provinceCitySource.citiesOf(it) }
        }
    }

    fun onCityPickerBack() {
        _cityPicker.update { current -> current?.backToProvinces() }
    }

    fun onCityPickerDismissed() {
        _cityPicker.value = null
    }

    companion object {
        fun factory(
            repository: DiaryRepository,
            cityMemory: CityMemory,
            provinceCitySource: ProvinceCitySource
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { ListViewModel(repository, cityMemory, provinceCitySource) }
        }
    }
}
