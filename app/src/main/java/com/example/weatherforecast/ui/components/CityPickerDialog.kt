package com.example.weatherforecast.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * 没有定位权限时的降级入口：先选省，再选市。
 * 只负责"选什么"，查天气由 ViewModel 完成。
 */
@Composable
fun CityPickerDialog(
    state: CityPickerState,
    onProvinceSelected: (String) -> Unit,
    onBackToProvinces: () -> Unit,
    onCitySelected: (String) -> Unit,
    onDismiss: () -> Unit,
    /** 右下角按钮文字：新建页是"不记录天气"，详情补录页是"取消" */
    dismissText: String = "不记录天气"
) {
    val province = state.selectedProvince
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (province != null) {
                    IconButton(onClick = onBackToProvinces) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "返回省份"
                        )
                    }
                }
                Text(text = if (province == null) "选择省份" else province)
            }
        },
        text = {
            Column(modifier = Modifier.heightIn(max = 420.dp)) {
                LazyColumn {
                    if (province == null) {
                        items(items = state.provinces, key = { it }) { name ->
                            Text(
                                text = name,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onProvinceSelected(name) }
                                    .padding(vertical = 12.dp)
                            )
                        }
                    } else {
                        items(items = state.cities, key = { it }) { name ->
                            Text(
                                text = name,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onCitySelected(name) }
                                    .padding(vertical = 12.dp)
                            )
                        }
                        if (state.cities.isEmpty()) {
                            item {
                                Text(
                                    text = "无可选城市",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(dismissText) }
        }
    )
}
