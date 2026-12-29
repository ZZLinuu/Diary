package com.example.weatherforecast.ui.detail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.example.weatherforecast.DiaryApplication
import com.example.weatherforecast.R
import com.example.weatherforecast.data.local.DiaryEntity
import com.example.weatherforecast.model.WeatherSnapshot
import com.example.weatherforecast.ui.components.CityPickerDialog
import com.example.weatherforecast.ui.components.EmptyPlaceholder
import com.example.weatherforecast.ui.theme.MenuSurface
import com.example.weatherforecast.util.DateFormatter
import com.example.weatherforecast.util.ImageModels
import com.example.weatherforecast.util.WeatherIcons
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * 详情页：只读展示 + 右上角菜单（编辑 / 导出 / 删除）+ 当天天气补录。
 * 删除与导出都要二次确认。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(
    diaryId: Long,
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onDeleted: () -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as DiaryApplication
    val exporter = remember { DiaryImageExporter(app) }
    val viewModel: DetailViewModel = viewModel(
        factory = DetailViewModel.factory(
            diaryId = diaryId,
            diaryRepository = app.diaryRepository,
            weatherRepository = app.weatherRepository,
            provinceCitySource = app.provinceCitySource,
            exporter = exporter
        )
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var menuExpanded by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                DetailEvent.Deleted -> onDeleted()
                is DetailEvent.ShowMessage -> launch {
                    snackbarHostState.showSnackbar(event.text)
                }
            }
        }
    }

    val diary = state.diary
    val canExport = diary != null && diary.content.length <= MAX_EXPORT_CONTENT_LENGTH

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("日记") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(onClick = { menuExpanded = true }, enabled = diary != null) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "更多")
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        DropdownMenuItem(
                            text = { Text("编辑") },
                            onClick = {
                                menuExpanded = false
                                diary?.let { onEdit(it.id) }
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("导出图片") },
                            enabled = canExport,
                            onClick = {
                                menuExpanded = false
                                showExportDialog = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("删除") },
                            onClick = {
                                menuExpanded = false
                                showDeleteDialog = true
                            }
                        )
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
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        when {
            state.loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }

            state.error != null -> {
                EmptyPlaceholder(
                    modifier = Modifier.padding(innerPadding),
                    text = "日记加载失败",
                    actionText = "重试",
                    onAction = viewModel::retryLoad
                )
            }

            diary == null -> {
                EmptyPlaceholder(
                    modifier = Modifier.padding(innerPadding),
                    text = "日记不存在"
                )
            }

            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 20.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = DateFormatter.formatFull(diary.diaryDate),
                            style = MaterialTheme.typography.headlineSmall,
                            fontStyle = FontStyle.Italic,
                            fontWeight = FontWeight.Medium ,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        diary.usableWeather?.let { weather ->
                            Spacer(modifier = Modifier.width(16.dp))
                            WeatherBlock(
                                weather = weather,
                                latitude = diary.latitude,
                                longitude = diary.longitude
                            )
                        }
                    }

                    if (diary.usableWeather == null) {
                        Spacer(modifier = Modifier.height(12.dp))
                        WeatherMissingAction(
                            diary = diary,
                            enabled = !state.busy,
                            onRetry = viewModel::retryWeather
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    if (diary.content.length > MAX_EXPORT_CONTENT_LENGTH) {
                        Text(
                            text = "超过 2000 字，不支持导出",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    if (diary.content.isNotBlank()) {
                        Text(
                            text = diary.content,
                            style = MaterialTheme.typography.bodyLarge,
                            lineHeight = 26.sp
                        )
                    }

                    if (diary.imageUri != null) {
                        Spacer(modifier = Modifier.height(24.dp))
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(24.dp))
                        AsyncImage(
                            model = ImageModels.of(diary.imageUri, diary.imageSource),
                            contentDescription = "日记图片",
                            contentScale = ContentScale.Fit,
                            placeholder = painterResource(R.drawable.ic_image_placeholder),
                            error = painterResource(R.drawable.ic_image_placeholder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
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

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("删除这篇日记？") },
            text = { Text("删除后无法恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteDialog = false
                    viewModel.delete()
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("取消") }
            }
        )
    }

    if (showExportDialog) {
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("导出为图片？") },
            text = { Text("将生成一张 PNG 并保存到相册。") },
            confirmButton = {
                TextButton(onClick = {
                    showExportDialog = false
                    viewModel.exportImage()
                }) { Text("导出") }
            },
            dismissButton = {
                TextButton(onClick = { showExportDialog = false }) { Text("取消") }
            }
        )
    }

    if (state.busy) {
        AlertDialog(
            onDismissRequest = { },
            confirmButton = { },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(text = state.busyText ?: "处理中…")
                }
            }
        )
    }
}

/** 天气块：上为城市与图标，下为天气与温度（外加坐标，加分项），整体右对齐 */
@Composable
private fun WeatherBlock(
    weather: WeatherSnapshot,
    latitude: Double?,
    longitude: Double?
) {
    Column(horizontalAlignment = Alignment.End) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(id = WeatherIcons.iconRes(weather.weatherIcon)),
                contentDescription = weather.weatherText,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = weather.cityName.orEmpty(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = listOf(weather.weatherText, weather.temperature)
                .filter { !it.isNullOrBlank() }
                .joinToString(" "),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (latitude != null && longitude != null) {
            Text(
                text = String.format(Locale.US, "%.3f, %.3f", latitude, longitude),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
                maxLines = 1
            )
        }
    }
}

/** 天气缺失：当天可点重试；非当天只能提示（三日接口取不到昨天） */
@Composable
private fun WeatherMissingAction(
    diary: DiaryEntity,
    enabled: Boolean,
    onRetry: () -> Unit
) {
    if (DateFormatter.isToday(diary.diaryDate)) {
        TextButton(onClick = onRetry, enabled = enabled) {
            Text("天气未获取，点击重试")
        }
    } else {
        Text(
            text = "天气未记录（仅当日可补）",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.outline
        )
    }
}
