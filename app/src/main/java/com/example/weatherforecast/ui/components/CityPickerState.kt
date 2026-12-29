package com.example.weatherforecast.ui.components

/**
 * 省市选择弹窗的两级状态：先省，后市。
 * 列表、详情、编辑三个页面共用，因此归属组件层。
 */
data class CityPickerState(
    val provinces: List<String>,
    val selectedProvince: String? = null,
    val cities: List<String> = emptyList()
) {
    /** 选中省份后展开对应城市列表。 */
    fun selectProvince(
        province: String,
        citiesOf: (String) -> List<String>
    ): CityPickerState = copy(
        selectedProvince = province,
        cities = citiesOf(province)
    )

    /** 从城市列表退回省份列表。 */
    fun backToProvinces(): CityPickerState = copy(
        selectedProvince = null,
        cities = emptyList()
    )
}
