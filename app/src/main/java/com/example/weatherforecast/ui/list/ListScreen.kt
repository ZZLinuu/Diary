package com.example.weatherforecast.ui.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.weatherforecast.DiaryApplication
import com.example.weatherforecast.ui.components.CityPickerDialog
import com.example.weatherforecast.ui.components.DiaryCard
import com.example.weatherforecast.ui.components.EmptyPlaceholder
import com.example.weatherforecast.ui.components.YearMonthDrawer
import com.example.weatherforecast.util.DateFormatter
import kotlinx.coroutines.launch

/**
 * 列表主页：深蓝实色顶栏 + 左侧年月抽屉 + 右下角新建。
 * 内容区通过 innerPadding 与顶栏分层，滚动到顶栏下沿即被裁剪（方案 C）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListScreen(
    onCreate: () -> Unit,
    onOpenDiary: (Long) -> Unit,
    onOpenSearch: () -> Unit
) {
    val app = LocalContext.current.applicationContext as DiaryApplication
    val viewModel: ListViewModel = viewModel(
        factory = ListViewModel.factory(
            repository = app.diaryRepository,
            cityMemory = app.cityMemory,
            provinceCitySource = app.provinceCitySource
        )
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    // 无论屏幕多宽，抽屉都至少留出 56dp 让用户看到"这是一层浮层"，而不是整页替换
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val drawerWidth = minOf(360, screenWidthDp - 56).coerceAtLeast(240).dp

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                modifier = Modifier.width(drawerWidth),
                drawerContainerColor = MaterialTheme.colorScheme.primaryContainer,
                windowInsets = WindowInsets(0, 0, 0, 0)
            ) {
                YearMonthDrawer(
                    yearMonths = state.yearMonths,
                    onSelect = { year, month ->
                        val index = state.diaries.indexOfFirst {
                            DateFormatter.yearOf(it.diaryDate) == year &&
                                DateFormatter.monthOf(it.diaryDate) == month
                        }
                        scope.launch {
                            drawerState.close()
                            if (index >= 0) listState.scrollToItem(index)
                        }
                    },
                    currentCity = state.cityName,
                    onChangeCity = viewModel::onCityPickerOpened
                )
            }
        }
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(text = "My·日记") },
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(imageVector = Icons.Filled.Menu, contentDescription = "目录")
                        }
                    },
                    actions = {
                        IconButton(onClick = onOpenSearch) {
                            Icon(imageVector = Icons.Filled.Search, contentDescription = "搜索")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        titleContentColor = MaterialTheme.colorScheme.onPrimary,
                        navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
                        actionIconContentColor = MaterialTheme.colorScheme.onPrimary
                    )
                )
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = onCreate,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    // 比默认 56dp 明显放大，并整体左上内缩 8dp（距边 24dp）
                    modifier = Modifier
                        .padding(end = 8.dp, bottom = 8.dp)
                        .size(88.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = "写日记",
                        modifier = Modifier.size(36.dp)
                    )
                }
            }
        ) { innerPadding ->
            if (!state.loaded) {
                // 首帧不显示"无"，避免闪一下空态
            } else if (state.diaries.isEmpty()) {
                EmptyPlaceholder(
                    modifier = Modifier.padding(innerPadding),
                    text = "请点击右下角图标创建新日记"
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 25.dp),
                    //此处contentPadding是列表左右两侧距边缘16dp
                    //第一个item顶部和最后一个item底部有15dp
                    verticalArrangement = Arrangement.spacedBy(25.dp)
                ) {
                    items(items = state.diaries, key = { it.id }) { diary ->
                        DiaryCard(
                            diary = diary,
                            onClick = { onOpenDiary(diary.id) },
                        )
                    }
                }
            }
        }
    }

    state.cityPicker?.let { picker ->
        CityPickerDialog(
            state = picker,
            onProvinceSelected = viewModel::onProvinceSelected,
            onBackToProvinces = viewModel::onCityPickerBack,
            onCitySelected = viewModel::onCitySelected,
            onDismiss = viewModel::onCityPickerDismissed,
            dismissText = "取消"
        )
    }
}
