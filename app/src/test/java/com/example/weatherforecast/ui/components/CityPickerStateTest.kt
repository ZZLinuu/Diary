package com.example.weatherforecast.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CityPickerStateTest {

    private val provinces = listOf("广东省", "浙江省")

    @Test
    fun selectProvince_expandsCitiesAndKeepsProvinces() {
        val initial = CityPickerState(provinces = provinces)

        val selected = initial.selectProvince("广东省") { province ->
            if (province == "广东省") listOf("广州市", "深圳市") else emptyList()
        }

        assertEquals("广东省", selected.selectedProvince)
        assertEquals(listOf("广州市", "深圳市"), selected.cities)
        assertEquals(provinces, selected.provinces)
    }

    @Test
    fun backToProvinces_clearsSelectedProvinceAndCities() {
        val selected = CityPickerState(
            provinces = provinces,
            selectedProvince = "浙江省",
            cities = listOf("杭州市")
        )

        val back = selected.backToProvinces()

        assertNull(back.selectedProvince)
        assertEquals(emptyList<String>(), back.cities)
        assertEquals(provinces, back.provinces)
    }
}
