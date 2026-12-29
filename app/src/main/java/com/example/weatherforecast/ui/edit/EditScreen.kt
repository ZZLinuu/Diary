package com.example.weatherforecast.ui.edit

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Color.Companion.White
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.example.weatherforecast.DiaryApplication
import com.example.weatherforecast.ui.components.CityPickerDialog
import com.example.weatherforecast.ui.theme.Cloud
import com.example.weatherforecast.ui.theme.DeepBlueContainer
import com.example.weatherforecast.util.DateFormatter
import com.example.weatherforecast.util.ImageModels
import kotlinx.coroutines.launch

/**
 * 新建 / 编辑共用页：id 为空即新建。
 * 只有新建时才显示日期选择；返回时若有未保存修改，弹二次确认。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditScreen(
    diaryId: Long?,
    onDone: () -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as DiaryApplication
    val viewModel: EditViewModel = viewModel(
        factory = EditViewModel.factory(
            diaryId = diaryId,
            diaryRepository = app.diaryRepository,
            weatherRepository = app.weatherRepository,
            provinceCitySource = app.provinceCitySource
        )
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var showImageSourceDialog by rememberSaveable { mutableStateOf(false) }
    var showUrlDialog by rememberSaveable { mutableStateOf(false) }
    var urlInput by rememberSaveable { mutableStateOf("") }

    val snackbarHostState = remember { SnackbarHostState() }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted -> viewModel.onPermissionResult(granted) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) viewModel.onImagePicked(uri) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                EditEvent.Finished -> onDone()
                EditEvent.RequestLocationPermission ->
                    permissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)

                is EditEvent.ShowMessage -> launch {
                    snackbarHostState.showSnackbar(event.text)
                }
            }
        }
    }

    // 保存/取天气期间锁定返回；其余情况由 ViewModel 统一清理草稿后再退出
    val backLocked = state.isExitLocked
    BackHandler(enabled = true) {
        when {
            backLocked -> Unit
            state.dirty -> showDiscardDialog = true
            else -> viewModel.onDiscard()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (state.isNew) "新建日记" else "编辑日记") },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (state.dirty) showDiscardDialog = true else viewModel.onDiscard()
                        },
                        enabled = !state.isExitLocked
                    ) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    TextButton(
                        onClick = viewModel::onSaveClicked,
                        enabled = state.canSave,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            disabledContentColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.5f)
                        )
                    ) {
                        Text(
                            when {
                                state.saving -> "保存中…"
                                state.fetchingWeather -> "获取天气…"
                                else -> "保存"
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
        if (state.loading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                if (state.isNew) {
                    Button(
                        onClick = { showDatePicker = true },
                        enabled = !state.isInputLocked,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier
                            .width(200.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DateRange,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = DateFormatter.formatFull(state.diaryDate))
                    }
                }

                HorizontalDivider(
                    modifier = Modifier
                        .width(100.dp)
                        .padding(vertical = 10.dp)
                )

                TextField(
                    value = state.content,
                    onValueChange = viewModel::onContentChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 280.dp),
                    colors = TextFieldDefaults.colors(
                        unfocusedContainerColor = Cloud,
                        focusedContainerColor = Cloud,
                    ),
                    placeholder = { Text("请输入正文") },
                    textStyle = MaterialTheme.typography.bodyLarge,
                    enabled = !state.isInputLocked
                )
                Spacer(modifier = Modifier.height(16.dp))
                ImageSection(
                    state = state,
                    enabled = state.canSave,
                    onAddClick = { showImageSourceDialog = true },
                    onRemoveClick = viewModel::onRemoveImage
                )
            }
        }
    }

    // ---------------- 各种确认与输入弹窗 ----------------

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = DateFormatter.toDatePickerUtcMillis(state.diaryDate)
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let(viewModel::onDateChange)
                    showDatePicker = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("取消") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showImageSourceDialog) {
        AlertDialog(
            onDismissRequest = { showImageSourceDialog = false },
            title = { Text("添加图片") },
            confirmButton = {
                TextButton(onClick = {
                    showImageSourceDialog = false
                    imagePicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }) { Text("本地图片") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showImageSourceDialog = false
                    urlInput = ""
                    showUrlDialog = true
                }) { Text("网络图片") }
            }
        )
    }

    if (showUrlDialog) {
        AlertDialog(
            onDismissRequest = { showUrlDialog = false },
            title = { Text("网络图片地址") },
            text = {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("https://…") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val url = urlInput.trim()
                        showUrlDialog = false
                        if (url.isNotEmpty()) viewModel.onRemoteImageSubmitted(url)
                    }
                ) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showUrlDialog = false }) { Text("取消") }
            }
        )
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("尚未保存") },
            text = { Text("尚未保存的修改将丢失。") },
            confirmButton = {
                TextButton(onClick = {
                    showDiscardDialog = false
                    viewModel.onDiscard()
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) { Text("取消") }
            }
        )
    }

    state.imageError?.let { error ->
        AlertDialog(
            onDismissRequest = viewModel::consumeImageError,
            title = { Text("提示") },
            text = { Text(error) },
            confirmButton = {
                TextButton(onClick = viewModel::consumeImageError) { Text("知道了") }
            }
        )
    }

    state.cityPicker?.let { picker ->
        CityPickerDialog(
            state = picker,
            onProvinceSelected = viewModel::onProvinceSelected,
            onBackToProvinces = viewModel::onCityPickerBack,
            onCitySelected = viewModel::onCitySelected,
            onDismiss = viewModel::onCityPickerDismissed
        )
    }

    if (state.fetchingWeather) {
        AlertDialog(
            onDismissRequest = { },
            confirmButton = { },
            title = null,
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text("正在获取天气…")
                }
            }
        )
    }
}

/**
 * 图片区：无图时是"添加图片"按钮；有图时展示并可用右上角 × 删除。
 * 图片只支持单张，这一点写在小字里，避免用户反复尝试。
 */
@Composable
private fun ImageSection(
    state: EditUiState,
    enabled: Boolean,
    onAddClick: () -> Unit,
    onRemoveClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        when {
            state.isImageBusy -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(strokeWidth = 2.dp)
                }
            }

            state.imageUri == null -> {
                Button(
                    onClick = onAddClick,
                    enabled = enabled,
                    modifier = Modifier
                        .width(240.dp)
                        .height(64.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("添加图片")
                }
            }

            else -> {
                Box(modifier = Modifier.fillMaxWidth()) {
                    AsyncImage(
                        model = ImageModels.of(state.imageUri, state.imageSource),
                        contentDescription = "日记图片",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                            .clip(RoundedCornerShape(12.dp)),
                        placeholder = ColorPainter(Color(0xFFE7EBF0)),
                        error = ColorPainter(Color(0xFFF3E8E8))
                    )

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.Black.copy(alpha = 0.55f),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                    ) {
                        IconButton(onClick = onRemoveClick, enabled = enabled) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "删除图片",
                                tint = Color.White
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = "仅支持单张图片",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
