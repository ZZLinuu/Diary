package com.example.weatherforecast.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.weatherforecast.data.local.YearMonthCount
import com.example.weatherforecast.util.DateFormatter

/** 横栏在状态栏高度之外再多出的部分：让状态栏文字上下两侧的蓝色等高 */
private val STATUS_BAR_EXTRA = 8.dp

/**
 * 抽屉目录：年 → 月 两级，只列出"有日记"的年月（由 SQL 聚合同样保证）。
 * 点击某月，由调用方负责滚动到该月首条。
 * 顶部深蓝横栏盖住状态栏区域（抽屉是浅色底，否则白色状态栏图标看不见）；
 * 左下角固定显示"当前城市"，整行可点，点击可主动更换。
 */
@Composable
fun YearMonthDrawer(
    yearMonths: List<YearMonthCount>,
    onSelect: (year: Int, month: Int) -> Unit,
    currentCity: String?,
    onChangeCity: () -> Unit,
    modifier: Modifier = Modifier
) {
    //对yearMonths分组返回以各个年份为Key，对应月份为value的map
    val grouped = yearMonths.groupBy { it.year }
    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    Column(
        modifier = modifier
            .fillMaxSize()
            // 底部导航栏安全区：抽屉不再由 ModalDrawerSheet 统一处理 inset
            .navigationBarsPadding()
    ) {
        // 与顶栏同色的横栏：状态栏高度 + 8dp，使白色状态文字上下留白相等
        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .height(statusBarHeight + STATUS_BAR_EXTRA)
                .background(MaterialTheme.colorScheme.primary)
        )
        Text(
            text = "目录",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
            fontStyle = FontStyle.Italic,

            modifier = Modifier.padding(
                start = 24.dp,
                top = 24.dp - STATUS_BAR_EXTRA,
                bottom = 8.dp
            )
        )
        if (grouped.isEmpty()) {
            EmptyPlaceholder(modifier = Modifier.fillMaxHeight())
        } else {
            LazyColumn(modifier = Modifier.weight(1f)) {
                grouped.forEach { (year, months) ->
                    item(key = "year_$year") {
                        //key给该项添加身份标识，方便数据增删，排序变化时保持稳定
                        //加year_防止与其他key撞名
                        Text(
                            text = "${year}年",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 24.dp, top = 16.dp, bottom = 4.dp)
                        )
                    }
                    items(months.size) { index ->
                        val month = months[index]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(month.year, month.month) }
                                .padding(start = 24.dp, end = 24.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = DateFormatter.formatYearMonth(month.year, month.month),
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            Text(
                                text = "${month.count} 篇",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onChangeCity() }
                .padding(start = 24.dp, end = 24.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "当前城市：${currentCity ?: "未设置"}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
